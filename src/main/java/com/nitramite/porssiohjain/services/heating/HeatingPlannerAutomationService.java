/*
 * Pörssiohjain - Energy usage optimization platform
 * Copyright (C) 2026  Martin Kankaanranta / Nitramite Tmi
 */
package com.nitramite.porssiohjain.services.heating;

import com.nitramite.porssiohjain.entity.*;
import com.nitramite.porssiohjain.entity.repository.*;
import com.nitramite.porssiohjain.entity.enums.SiteOperationState;
import com.nitramite.porssiohjain.services.ControlPriceService;
import com.nitramite.porssiohjain.services.nordpool.NordpoolMarket;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.*;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class HeatingPlannerAutomationService {

    private static final BigDecimal DEFAULT_HEATER_POWER = new BigDecimal("2.0");
    private static final BigDecimal DEFAULT_FLOOR_HEATING_RATE = new BigDecimal("0.8");
    private static final BigDecimal DEFAULT_FLOOR_TO_ROOM_RATE = new BigDecimal("0.06");
    private static final BigDecimal DEFAULT_OUTDOOR_LOSS_RATE = new BigDecimal("0.012");
    private static final BigDecimal DEFAULT_WIND_LOSS_RATE = new BigDecimal("0.001");

    private final HeatingPlannerSettingsRepository settingsRepository;
    private final HeatingPlannerRoomRepository roomRepository;
    private final NordpoolRepository nordpoolRepository;
    private final SiteWeatherRepository weatherRepository;
    private final HeatingPlannerMeasurementService measurementService;
    private final HeatingPlannerThermalModelService thermalModelService;
    private final HeatingPlanSimulationService simulationService;
    private final HeatingPlannerPlanService planService;
    private final HeatingPlannerActiveControlService activeControlService;
    private final ControlPriceService controlPriceService;
    private final PlatformTransactionManager transactionManager;

    public Long invalidateForStateChange(Long accountId, Long siteId, Instant now) {
        var settings = settingsRepository.lockByAccountIdAndSiteId(accountId, siteId).orElse(null);
        if (settings == null) return null;
        activeControlService.suspendActivePlans(settings, now);
        planService.invalidateSimulations(settings, now);
        planService.invalidateAdvisories(settings);
        return settings.isEnabled() ? settings.getId() : null;
    }

    public void runEnabledPlanners(Instant now) {
        for (Long settingsId : settingsRepository.findEnabledIds()) {
            replan(settingsId, now);
        }
    }

    public void replan(Long settingsId, Instant now) {
        TransactionTemplate transaction = new TransactionTemplate(transactionManager);
        transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        try {
            transaction.executeWithoutResult(status -> settingsRepository.findById(settingsId)
                    .filter(HeatingPlannerSettingsEntity::isEnabled)
                    .ifPresent(settings -> generateAndMaybeActivate(settings, now)));
        } catch (RuntimeException exception) {
            log.error("Heating Planner automation failed for settingsId={}", settingsId, exception);
            // The failed site's transaction has ended; its error must survive that rollback.
            try {
                transaction.executeWithoutResult(status -> settingsRepository.findById(settingsId)
                        .ifPresent(settings -> {
                            settings.setLastAutomationError(truncate(exception.getMessage(), 1024));
                            settingsRepository.save(settings);
                        }));
            } catch (RuntimeException recordingFailure) {
                log.error("Could not save Heating Planner automation failure for settingsId={}",
                        settingsId, recordingFailure);
            }
        }
    }

    void generateAndMaybeActivate(HeatingPlannerSettingsEntity settings, Instant now) {
        ZoneId zone = zone(settings);
        ZonedDateTime horizonStart = now.atZone(zone).toLocalDate().atStartOfDay(zone);
        ZonedDateTime horizonEnd = horizonStart.plusDays(2);
        List<NordpoolEntity> prices = nordpoolRepository.findPricesBetween(
                NordpoolMarket.normalize(settings.getAccount().getMarketIndexName()),
                horizonStart.toInstant(), horizonEnd.toInstant());
        if (prices.size() < 2 || prices.stream().noneMatch(price -> !price.getDeliveryStart().isAfter(now)
                && price.getDeliveryEnd().isAfter(now))) {
            throw new IllegalStateException("Current Nordpool prices are unavailable");
        }
        List<NordpoolEntity> futurePrices = prices.stream()
                .filter(price -> price.getDeliveryEnd().isAfter(now))
                .toList();
        if (futurePrices.size() < 2) throw new IllegalStateException("Insufficient future Nordpool price coverage");
        List<SiteWeatherEntity> weather = weatherRepository.findBySiteAndForecastTimeBetweenOrderByForecastTimeAsc(
                settings.getSite(), horizonStart.toInstant(), horizonEnd.toInstant());
        if (weather.isEmpty()) throw new IllegalStateException("Weather forecast is unavailable");
        List<HeatingPlanSimulationService.MarketPoint> market = market(settings, futurePrices, weather, zone);

        Map<String, HeatingPlanSimulationService.SimulationResult> results = new LinkedHashMap<>();
        boolean away = settings.getSite().getOperationState() == SiteOperationState.AWAY;
        var burn = away ? planService.recordedBurn(settings.getAccount().getId(), settings.getSite().getId(), now) : null;
        for (HeatingPlannerRoomEntity room : roomRepository
                .findBySettingsIdOrderBySortOrderAscIdAsc(settings.getId()).stream()
                .filter(HeatingPlannerRoomEntity::isEnabled).toList()) {
            var roomMeasurement = measurementService.latestFreshRoomTemperature(room, now);
            var floorMeasurement = measurementService.latestFreshFloorTemperature(room, now);
            BigDecimal initialRoom = roomMeasurement.fresh() ? roomMeasurement.value() : room.getTargetRoomTemperature();
            BigDecimal initialFloor = floorMeasurement.fresh() ? floorMeasurement.value() : room.getNormalFloorTemperature();
            HeatingPlanSimulationService.ThermalModel configured = configuredModel(room);
            HeatingPlanSimulationService.ThermalModel model = thermalModelService.learnAndResolve(
                    settings.getAccount().getId(), settings.getSite().getId(), room.getName(), configured, now).model();
            var request = request(settings, room, market, model,
                    initialFloor, initialRoom, floorMeasurement.fresh() || hasEnabledHeatPump(room),
                    roomMeasurement.fresh(), horizonStart);
            results.put(room.getName(), away ? simulationService.simulate(request, now, burn)
                    : simulationService.simulate(request));
        }
        if (results.isEmpty()) throw new IllegalStateException("No enabled rooms are configured");
        if (!planService.persistSimulatedPlan(settings.getAccount().getId(), settings.getSite().getId(), results))
            throw new IllegalStateException("The generated whole-house plan could not be persisted");

        settings.setLastAutomaticPlanAt(now);
        settings.setLastAutomationError(null);
        settingsRepository.save(settings);
        if (settings.isActiveControlEnabled()) {
            var activation = activeControlService.activateLatestRecalculatedPlanIfOptedIn(
                    settings.getAccount().getId(), settings.getSite().getId(), now);
            if (activation.activated()) {
                settings.setLastAutomaticActivationAt(now);
                settings.setLastAutomationError(null);
            } else if (activation.statusMessage() != null) {
                settings.setLastAutomationError(truncate(activation.statusMessage(), 1024));
                log.info("Heating Planner automation status for settingsId={}: {}",
                        settings.getId(), activation.statusMessage());
            }
            settingsRepository.save(settings);
        }
    }

    private List<HeatingPlanSimulationService.MarketPoint> market(HeatingPlannerSettingsEntity settings,
                                                                  List<NordpoolEntity> prices,
                                                                  List<SiteWeatherEntity> weather, ZoneId zone) {
        return prices.stream().sorted(Comparator.comparing(NordpoolEntity::getDeliveryStart)).map(price -> {
            SiteWeatherEntity forecast = weather.stream().min(Comparator.comparing(point ->
                    Duration.between(point.getForecastTime(), price.getDeliveryStart()).abs())).orElseThrow();
            BigDecimal combinedPrice = controlPriceService.getCombinedPrice(
                    settings.getTaxPercent(), settings.getTransferContract(), price, zone)
                    .setScale(4, RoundingMode.HALF_UP);
            return new HeatingPlanSimulationService.MarketPoint(price.getDeliveryStart(), combinedPrice,
                    forecast.getTemperature() == null ? BigDecimal.ZERO : forecast.getTemperature(),
                    forecast.getWindSpeedMs() == null ? BigDecimal.ZERO : forecast.getWindSpeedMs());
        }).toList();
    }

    private HeatingPlanSimulationService.SimulationRequest request(HeatingPlannerSettingsEntity settings,
                                                                    HeatingPlannerRoomEntity room,
                                                                    List<HeatingPlanSimulationService.MarketPoint> market,
                                                                    HeatingPlanSimulationService.ThermalModel model,
                                                                    BigDecimal initialFloor, BigDecimal initialRoom,
                                                                    boolean floorFresh, boolean roomFresh,
                                                                    ZonedDateTime horizonStart) {
        HeatingPlanSimulationService.PriceThresholds priceThresholds =
                simulationService.calculatePriceThresholds(
                        market, settings.getCheapPricePercentile(), settings.getExpensivePricePercentile(),
                        settings.getCheapPriceThreshold(), settings.getExpensivePriceThreshold());
        var simulationSettings = new HeatingPlanSimulationService.Settings(
                Duration.ofMinutes(settings.getSimulationStepMinutes()), priceThresholds.cheapPriceThreshold(),
                priceThresholds.expensivePriceThreshold(), room.getNormalFloorTemperature(),
                room.getMaximumPreheatFloorTemperature(), room.getAbsoluteMaximumFloorTemperature(),
                room.getDischargeFloorSetpoint(), room.getMinimumRoomTemperature(), room.getMaximumRoomTemperature(),
                settings.getPlannerActiveBelowTemperature(), noPreheatWindows(settings, horizonStart));
        List<HeatingPlanSimulationService.StoveAvailability> availability = List.of(
                availability(settings, horizonStart), availability(settings, horizonStart.plusDays(1)));
        var stove = new HeatingPlanSimulationService.WoodStoveSettings(true, settings.isStoveLoaded(), "Configured load",
                settings.getWoodAmount(), Duration.ofMinutes(settings.getWoodReleaseDelayMinutes()),
                Duration.ofMinutes(settings.getWoodReleaseDurationMinutes()), new BigDecimal("0.35"),
                settings.getWoodRecommendationBelowTemperature(), availability);
        return new HeatingPlanSimulationService.SimulationRequest(initialFloor, initialRoom, simulationSettings,
                model, market, stove, floorFresh, roomFresh, settings.getSite().getOperationState())
                .withComfortSchedule(room.getComfortSchedule() == null ? null : room.getComfortSchedule().schedule(),
                        horizonStart.getZone());
    }

    private HeatingPlanSimulationService.StoveAvailability availability(HeatingPlannerSettingsEntity settings,
                                                                         ZonedDateTime day) {
        LocalTime from = settings.getStoveAvailableFrom();
        LocalTime to = settings.getStoveAvailableTo();
        ZonedDateTime starts = day.with(from);
        ZonedDateTime ends = day.with(to);
        if (ends.isBefore(starts)) ends = ends.plusDays(1);
        return new HeatingPlanSimulationService.StoveAvailability(starts.toInstant(), ends.toInstant());
    }

    private List<HeatingPlanSimulationService.NoPreheatWindow> noPreheatWindows(
            HeatingPlannerSettingsEntity settings, ZonedDateTime horizonStart) {
        if (!settings.isNoPreheatWindowEnabled()) {
            return List.of();
        }
        return List.of(
                noPreheatWindow(settings, horizonStart.minusDays(1)),
                noPreheatWindow(settings, horizonStart),
                noPreheatWindow(settings, horizonStart.plusDays(1)));
    }

    private HeatingPlanSimulationService.NoPreheatWindow noPreheatWindow(
            HeatingPlannerSettingsEntity settings, ZonedDateTime day) {
        LocalTime from = settings.getNoPreheatFrom();
        LocalTime to = settings.getNoPreheatTo();
        ZonedDateTime starts = day.with(from == null ? LocalTime.of(22, 0) : from);
        ZonedDateTime ends = day.with(to == null ? LocalTime.of(5, 0) : to);
        if (!ends.isAfter(starts)) ends = ends.plusDays(1);
        return new HeatingPlanSimulationService.NoPreheatWindow(starts.toInstant(), ends.toInstant());
    }

    private HeatingPlanSimulationService.ThermalModel configuredModel(HeatingPlannerRoomEntity room) {
        return new HeatingPlanSimulationService.ThermalModel(
                value(room.getHeaterPowerKw(), DEFAULT_HEATER_POWER),
                value(room.getFloorHeatingRate(), DEFAULT_FLOOR_HEATING_RATE),
                value(room.getFloorToRoomRate(), DEFAULT_FLOOR_TO_ROOM_RATE),
                value(room.getRoomOutdoorLossRate(), DEFAULT_OUTDOOR_LOSS_RATE),
                value(room.getWindLossRate(), DEFAULT_WIND_LOSS_RATE));
    }

    private boolean hasEnabledHeatPump(HeatingPlannerRoomEntity room) {
        return room.getHeatSources().stream().anyMatch(source -> source.isEnabled()
                && source.getSourceType() == com.nitramite.porssiohjain.entity.enums.HeatingPlannerHeatSourceType.HEAT_PUMP);
    }

    private ZoneId zone(HeatingPlannerSettingsEntity settings) {
        String timezone = settings.getTimezone();
        return ZoneId.of(timezone == null || timezone.isBlank() ? "Europe/Helsinki" : timezone);
    }

    private BigDecimal value(BigDecimal value, BigDecimal fallback) { return value == null ? fallback : value; }
    private String truncate(String value, int length) {
        String text = value == null || value.isBlank() ? "Unknown automation failure" : value;
        return text.substring(0, Math.min(length, text.length()));
    }
}
