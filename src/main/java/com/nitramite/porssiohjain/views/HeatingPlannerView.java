/*
 * Pörssiohjain - Energy usage optimization platform
 * Copyright (C) 2026  Martin Kankaanranta / Nitramite Tmi
 *
 * This source code is licensed under the Pörssiohjain Personal Use License v1.0.
 * See LICENSE for details.
 */

package com.nitramite.porssiohjain.views;

import com.nitramite.porssiohjain.entity.AccountEntity;
import com.nitramite.porssiohjain.entity.DeviceEntity;
import com.nitramite.porssiohjain.entity.ElectricityContractEntity;
import com.nitramite.porssiohjain.entity.HeatingPlannerRoomEntity;
import com.nitramite.porssiohjain.entity.HeatingPlannerRoomHeatSourceEntity;
import com.nitramite.porssiohjain.entity.NordpoolEntity;
import com.nitramite.porssiohjain.entity.SiteEntity;
import com.nitramite.porssiohjain.entity.SiteWeatherEntity;
import com.nitramite.porssiohjain.entity.DeviceMeasurementEntity;
import com.nitramite.porssiohjain.entity.enums.ContractType;
import com.nitramite.porssiohjain.entity.enums.DeviceType;
import com.nitramite.porssiohjain.entity.enums.HeatingPlannerHeatSourceType;
import com.nitramite.porssiohjain.entity.enums.SiteOperationState;
import com.nitramite.porssiohjain.entity.enums.DeviceMeasurementType;
import com.nitramite.porssiohjain.entity.repository.DeviceRepository;
import com.nitramite.porssiohjain.entity.repository.ElectricityContractRepository;
import com.nitramite.porssiohjain.entity.repository.NordpoolRepository;
import com.nitramite.porssiohjain.entity.repository.SiteRepository;
import com.nitramite.porssiohjain.entity.repository.SiteWeatherRepository;
import com.nitramite.porssiohjain.services.DeviceMeasurementService;
import com.nitramite.porssiohjain.services.AuthService;
import com.nitramite.porssiohjain.services.SiteService;
import com.nitramite.porssiohjain.services.ControlPriceService;
import com.nitramite.porssiohjain.services.I18nService;
import com.nitramite.porssiohjain.services.PushNotificationService;
import com.nitramite.porssiohjain.services.heating.HeatingPlannerConfigurationService;
import com.nitramite.porssiohjain.services.heating.HeatingPlannerActiveControlService;
import com.nitramite.porssiohjain.services.heating.HeatingPlannerMeasurementService;
import com.nitramite.porssiohjain.services.heating.HeatingPlannerPlanService;
import com.nitramite.porssiohjain.services.heating.HeatingPlannerThermalModelService;
import com.nitramite.porssiohjain.services.heating.HeatingPlanSimulationService;
import com.nitramite.porssiohjain.services.nordpool.NordpoolMarket;
import com.nitramite.porssiohjain.views.components.HeatingPlanChart;
import com.nitramite.porssiohjain.views.components.SiteWeatherForecastChart;
import com.nitramite.porssiohjain.views.components.DeviceMeasurementHistoryChart;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.details.Details;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.formlayout.FormLayout;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.grid.GridVariant;
import com.vaadin.flow.component.html.H1;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.notification.NotificationVariant;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.tabs.Tab;
import com.vaadin.flow.component.tabs.Tabs;
import com.vaadin.flow.component.textfield.NumberField;
import com.vaadin.flow.component.timepicker.TimePicker;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.BeforeEnterObserver;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.router.RouteParameters;
import jakarta.annotation.security.PermitAll;
import lombok.extern.slf4j.Slf4j;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@PageTitle("Pörssiohjain - Heating Planner")
@Route(value = "heating-planner/:siteId?", layout = MainLayout.class)
@PermitAll
@Slf4j
public class HeatingPlannerView extends VerticalLayout implements BeforeEnterObserver {

    private static final ZoneId ZONE = ZoneId.of("Europe/Helsinki");
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");
    private ZoneId displayZone = ZONE;
    private final AuthService authService;
    private final I18nService i18n;
    private final List<HeatingPlannerConfigurationService.ComfortScheduleConfiguration> comfortSchedules = new ArrayList<>();
    private final SiteWeatherRepository siteWeatherRepository;
    private final NordpoolRepository nordpoolRepository;
    private final SiteRepository siteRepository;
    private final SiteService siteService;
    private final DeviceRepository deviceRepository;
    private final ElectricityContractRepository contractRepository;
    private final HeatingPlanSimulationService simulationService;
    private final HeatingPlannerConfigurationService configurationService;
    private final HeatingPlannerMeasurementService measurementService;
    private final HeatingPlannerThermalModelService thermalModelService;
    private final HeatingPlannerActiveControlService activeControlService;
    private final HeatingPlannerPlanService planService;
    private final ControlPriceService controlPriceService;
    private final PushNotificationService pushNotificationService;
    private final DeviceMeasurementService measurementRepository;

    public HeatingPlannerView(AuthService authService, I18nService i18n,
                              HeatingPlanSimulationService simulationService,
                              SiteRepository siteRepository, SiteWeatherRepository siteWeatherRepository,
                              DeviceRepository deviceRepository,
                              NordpoolRepository nordpoolRepository,
                              ElectricityContractRepository contractRepository,
                              HeatingPlannerConfigurationService configurationService,
                              HeatingPlannerMeasurementService measurementService,
                              HeatingPlannerThermalModelService thermalModelService,
                              HeatingPlannerActiveControlService activeControlService,
                              HeatingPlannerPlanService planService,
                              ControlPriceService controlPriceService,
                              PushNotificationService pushNotificationService,
                              DeviceMeasurementService measurementRepository, SiteService siteService) {
        this.siteService = siteService;
        this.authService = authService;
        this.i18n = i18n;
        this.siteWeatherRepository = siteWeatherRepository;
        this.nordpoolRepository = nordpoolRepository;
        this.siteRepository = siteRepository;
        this.deviceRepository = deviceRepository;
        this.contractRepository = contractRepository;
        this.simulationService = simulationService;
        this.configurationService = configurationService;
        this.measurementService = measurementService;
        this.thermalModelService = thermalModelService;
        this.activeControlService = activeControlService;
        this.planService = planService;
        this.controlPriceService = controlPriceService;
        this.pushNotificationService = pushNotificationService;
        this.measurementRepository = measurementRepository;
        setSizeFull();
        setAlignItems(Alignment.CENTER);
    }

    private void buildPlanner(AccountEntity account, SiteEntity site, List<SiteEntity> sites) {
        displayZone = zoneForSite(site);
        List<DeviceEntity> devices = deviceRepository.findByAccountIdOrderByIdAsc(account.getId());
        List<DeviceEntity> thermostats = devices.stream()
                .filter(device -> device.getDeviceType() == DeviceType.THERMOSTAT)
                .toList();
        List<DeviceEntity> heatPumps = devices.stream()
                .filter(device -> device.getDeviceType() == DeviceType.HEAT_PUMP)
                .toList();
        List<DeviceEntity> heatingControllers = java.util.stream.Stream.concat(thermostats.stream(), heatPumps.stream())
                .toList();
        List<DeviceEntity> temperatureSensors = devices.stream()
                .filter(device -> device.getDeviceType() == DeviceType.TEMPERATURE_SENSOR)
                .toList();
        List<DeviceEntity> floorSensors = java.util.stream.Stream.concat(thermostats.stream(), temperatureSensors.stream())
                .distinct().toList();
        List<ElectricityContractEntity> transferContracts = contractRepository.findByAccountId(account.getId()).stream()
                .filter(contract -> contract.getType() == ContractType.TRANSFER)
                .toList();
        List<RoomOverview> roomRows = new ArrayList<>();
        AtomicBoolean loadingConfiguration = new AtomicBoolean(false);

        VerticalLayout card = new VerticalLayout();
        card.addClassName("responsive-card");
        card.setWidthFull();
        card.setMaxWidth("none");
        card.setAlignItems(Alignment.STRETCH);

        H1 title = new H1("Heating Planner");
        title.getStyle().set("margin", "0");
        Checkbox plannerEnabled = new Checkbox("Enabled", false);
        plannerEnabled.setHelperText("Disabling keeps the room configuration but prevents planner use.");
        HorizontalLayout heading = new HorizontalLayout(title, plannerEnabled);
        heading.setAlignItems(Alignment.CENTER);

        Paragraph summary = new Paragraph("Whole-house plan · coordinate floor heating and heat pumps around comfort and electricity price, and recommend wood burning before expensive periods");
        Span siteOperationStateStatus = new Span("Select a site to check its operation state.");
        VerticalLayout siteOperationStatePanel = new VerticalLayout(new H3("Site operation state"), siteOperationStateStatus);
        siteOperationStatePanel.setPadding(false);
        siteOperationStatePanel.setSpacing(false);
        siteOperationStatePanel.setWidthFull();
        Span plannerWeatherGateStatus = new Span("Select a site to check the planner weather gate.");
        VerticalLayout plannerWeatherGatePanel = new VerticalLayout(new H3("Planner weather gate"), plannerWeatherGateStatus);
        plannerWeatherGatePanel.setPadding(false);
        plannerWeatherGatePanel.setSpacing(false);
        plannerWeatherGatePanel.setWidthFull();
        plannerWeatherGatePanel.getStyle().set("margin", "var(--lumo-space-s) 0 var(--lumo-space-m) 0");

        ComboBox<SiteEntity> siteSelect = new ComboBox<>(i18n.tEnglish("heatingPlanner.site.select"));
        siteSelect.setItems(sites);
        siteSelect.setItemLabelGenerator(value -> value.getName() + " · " + value.getTimezone());
        SiteEntity currentOption = sites.stream().filter(value -> value.getId().equals(site.getId())).findFirst().orElseThrow();
        siteSelect.setValue(currentOption);
        siteSelect.setWidth("min(100%, 400px)");
        siteSelect.addValueChangeListener(event -> {
            SiteEntity next = event.getValue();
            if (next != null && next.getId().equals(site.getId())) return;
            // Keep the current site's selection if desktop navigation is canceled for unsaved edits.
            siteSelect.setValue(currentOption);
            if (next == null) return;
            getUI().ifPresent(ui -> ui.navigate(HeatingPlannerView.class,
                    new RouteParameters("siteId", next.getId().toString())));
        });
        boolean isDefault = configurationService.defaultSiteId(account.getId()).filter(site.getId()::equals).isPresent();
        Span defaultStatus = new Span(isDefault ? i18n.tEnglish("heatingPlanner.site.default") : "");
        Button makeDefault = new Button(i18n.tEnglish("heatingPlanner.site.setDefault"));
        makeDefault.setEnabled(!isDefault);
        makeDefault.addClickListener(event -> {
            try {
                configurationService.setDefaultSite(account.getId(), site.getId());
                defaultStatus.setText(i18n.tEnglish("heatingPlanner.site.default"));
                makeDefault.setEnabled(false);
                Notification.show(i18n.tEnglish("heatingPlanner.site.defaultSaved"));
            } catch (IllegalArgumentException exception) {
                Notification.show(exception.getMessage().startsWith("heatingPlanner.")
                        ? i18n.tEnglish(exception.getMessage()) : exception.getMessage())
                        .addThemeVariants(NotificationVariant.LUMO_ERROR);
            }
        });
        siteSelect.setHelperText(i18n.tEnglish("heatingPlanner.site.defaultHelp"));
        Checkbox away = new Checkbox("Away from home");
        away.setValue(siteOperationStateFor(site) == SiteOperationState.AWAY);
        HorizontalLayout siteContext = new HorizontalLayout(siteSelect, away, makeDefault, defaultStatus);
        siteContext.setAlignItems(Alignment.CENTER);
        siteContext.setWrap(true);
        Checkbox heatPumpControlEnabled = new Checkbox("Control heat pumps", false);
        heatPumpControlEnabled.setHelperText("Off observes heat-pump effects only. On lets Heating Planner adjust configured heat-pump setpoints.");
        NumberField taxPercent = numberField("Market VAT (%)", 25.5, 0, 100);
        NumberField cheapPriceThreshold = numberField("Cheap electricity at or below (c/kWh)", 5, 0, 200);
        cheapPriceThreshold.setStep(0.25);
        cheapPriceThreshold.setHelperText("Preheating may use prices no higher than this, after VAT and transfer.");
        NumberField expensivePriceThreshold = numberField("Expensive electricity at or above (c/kWh)", 20, 0, 200);
        expensivePriceThreshold.setStep(0.25);
        expensivePriceThreshold.setHelperText("Price-driven discharge and wood planning only start at or above this, after VAT and transfer.");
        NumberField cheapPricePercentile = numberField("Cheap price percentile", 0.25, 0, 0.95);
        cheapPricePercentile.setStep(0.05);
        cheapPricePercentile.setHelperText("0.25 means prices at or below the lower quartile are eligible for preheating.");
        NumberField expensivePricePercentile = numberField("Expensive price percentile", 0.75, 0.05, 1);
        expensivePricePercentile.setStep(0.05);
        expensivePricePercentile.setHelperText("Lower this, for example to 0.60, to avoid heating during more high-price hours.");
        Checkbox noPreheatWindowEnabled = new Checkbox("Block preheating in time window", false);
        noPreheatWindowEnabled.setHelperText("Only price-driven floor preheating is blocked; comfort recovery can still heat.");
        TimePicker noPreheatFrom = new TimePicker("No preheat from", LocalTime.of(22, 0));
        TimePicker noPreheatTo = new TimePicker("No preheat until", LocalTime.of(5, 0));
        noPreheatFrom.setWidthFull();
        noPreheatTo.setWidthFull();
        ComboBox<ElectricityContractEntity> transferContract = new ComboBox<>("Transfer contract");
        transferContract.setItems(transferContracts);
        transferContract.setItemLabelGenerator(ElectricityContractEntity::getName);
        transferContract.setClearButtonVisible(true);
        transferContract.setWidthFull();
        transferContract.setHelperText("Added to taxed Nordpool prices when calculating the plan.");

        Span siteWeatherStatus = new Span();
        Button configureSiteWeather = new Button("Set weather place in Sites", VaadinIcon.MAP_MARKER.create(),
                event -> getUI().ifPresent(ui -> ui.navigate(SitesView.class)));
        configureSiteWeather.addThemeVariants(ButtonVariant.LUMO_TERTIARY);
        VerticalLayout siteWarnings = new VerticalLayout(siteWeatherStatus, configureSiteWeather);
        siteWarnings.setPadding(false);
        siteWarnings.setSpacing(false);
        FormLayout siteForm = new FormLayout(heatPumpControlEnabled, taxPercent, transferContract,
                cheapPriceThreshold, expensivePriceThreshold, cheapPricePercentile, expensivePricePercentile,
                noPreheatWindowEnabled, noPreheatFrom, noPreheatTo,
                siteWarnings);
        siteForm.setWidthFull();
        siteForm.setResponsiveSteps(new FormLayout.ResponsiveStep("0", 1), new FormLayout.ResponsiveStep("650px", 2));
        VerticalLayout siteConfigurationContent = new VerticalLayout();
        siteConfigurationContent.setPadding(false);
        siteConfigurationContent.setWidthFull();
        siteConfigurationContent.setAlignItems(Alignment.STRETCH);
        VerticalLayout weatherForecastChartHost = new VerticalLayout();
        weatherForecastChartHost.setPadding(false);
        weatherForecastChartHost.setWidthFull();
        siteConfigurationContent.add(siteForm, weatherForecastChartHost);
        Details siteConfiguration = new Details("Site and weather forecast", siteConfigurationContent);
        siteConfiguration.setWidthFull();
        siteConfiguration.setOpened(false);

        Checkbox notifyThermostatChanges = new Checkbox("Thermostat temperature changes");
        Checkbox notifyHeatPumpChanges = new Checkbox("Heat pump state and target temperature changes");
        notifyThermostatChanges.setHelperText("Send a push notification after the gateway reports the planner's requested temperature.");
        notifyHeatPumpChanges.setHelperText("Send a push notification when a planner heat pump command is applied. Includes the new target °C.");
        VerticalLayout notificationOptions = new VerticalLayout(notifyThermostatChanges, notifyHeatPumpChanges);
        notificationOptions.setPadding(false);
        Details notifications = new Details("Notifications", notificationOptions);
        notifications.setWidthFull();
        notifications.setOpened(false);
        notifyThermostatChanges.addValueChangeListener(event -> {
            if (!loadingConfiguration.get() && account != null && site != null) {
                configurationService.setChangeNotifications(account.getId(), site.getId(),
                        event.getValue(), notifyHeatPumpChanges.getValue());
            }
        });
        notifyHeatPumpChanges.addValueChangeListener(event -> {
            if (!loadingConfiguration.get() && account != null && site != null) {
                configurationService.setChangeNotifications(account.getId(), site.getId(),
                        notifyThermostatChanges.getValue(), event.getValue());
            }
        });

        Checkbox loaded = new Checkbox("Stove is loaded and ready", true);
        TimePicker availableFrom = new TimePicker("Available to light from", LocalTime.of(6, 0));
        TimePicker availableTo = new TimePicker("Available to light until", LocalTime.of(22, 0));
        NumberField woodAmount = numberField("Static wood load (kg)", 8, 1, 30);
        NumberField releaseDelay = numberField("Delay before useful heat (hours)", 0.75, 0, 12);
        NumberField releaseDuration = numberField("Heat release duration (hours)", 6, 0.25, 48);
        NumberField plannerWeatherThreshold = numberField("Planner active below (°C)", 5, -40, 40);
        NumberField woodWeatherThreshold = numberField("Recommend wood below (°C)", 0, -40, 40);
        Button testWoodNotification = new Button("Send test wood-stove notification", VaadinIcon.BELL.create());
        testWoodNotification.addThemeVariants(ButtonVariant.LUMO_TERTIARY);
        testWoodNotification.getElement().setAttribute("title",
                "Sends the real wood-burning command notification to your registered devices without changing a plan.");
        testWoodNotification.addClickListener(event -> {
            SiteEntity selectedSite = site;
            if (account == null || selectedSite == null) {
                showError("Select a site before sending a test notification.");
                return;
            }
            String roomName = roomRows.stream()
                    .filter(room -> room.heatSource() == HeatingPlannerHeatSourceType.WOOD_STOVE)
                    .map(RoomOverview::room)
                    .filter(name -> name != null && !name.isBlank())
                    .findFirst().orElse("Living room");
            ZoneId zone = selectedSite.getTimezone() == null || selectedSite.getTimezone().isBlank()
                    ? ZONE : ZoneId.of(selectedSite.getTimezone());
            ZonedDateTime notifyAt = ZonedDateTime.now(zone);
            long delayMinutes = Math.round(valueOrDefault(releaseDelay.getValue(), 0.75) * 60);
            long durationMinutes = Math.round(valueOrDefault(releaseDuration.getValue(), 6.0) * 60);
            ZonedDateTime releaseStartsAt = notifyAt.plusMinutes(delayMinutes);
            Locale locale = account.getLocale() == null || account.getLocale().isBlank()
                    ? Locale.ENGLISH : Locale.of(account.getLocale());
            boolean sent = pushNotificationService.sendHeatingPlannerWoodRecommendationTest(
                    account, selectedSite.getId(), roomName,
                    decimalOrDefault(woodAmount.getValue(), "8.00"), notifyAt,
                    releaseStartsAt, releaseStartsAt.plusMinutes(durationMinutes), locale);
            if (sent) {
                Notification.show("Test wood-stove notification sent.", 4000, Notification.Position.BOTTOM_CENTER)
                        .addThemeVariants(NotificationVariant.LUMO_SUCCESS);
            } else {
                showError("Test notification could not be sent. Check push notification setup and registered devices.");
            }
        });
        FormLayout stoveForm = new FormLayout(loaded, availableFrom, availableTo);
        stoveForm.setWidthFull();
        stoveForm.setResponsiveSteps(new FormLayout.ResponsiveStep("0", 1), new FormLayout.ResponsiveStep("650px", 3));
        Details stoveConfiguration = new Details("Wood stove availability", stoveForm);
        stoveConfiguration.setWidthFull();
        stoveConfiguration.setOpened(false);
        FormLayout stoveHeatProfileForm = new FormLayout(woodAmount, releaseDelay, releaseDuration,
                plannerWeatherThreshold, woodWeatherThreshold, testWoodNotification);
        stoveHeatProfileForm.setWidthFull();
        stoveHeatProfileForm.setResponsiveSteps(new FormLayout.ResponsiveStep("0", 1),
                new FormLayout.ResponsiveStep("650px", 3));
        Details stoveHeatProfileConfiguration = new Details("Wood stove heat profile", stoveHeatProfileForm);
        stoveHeatProfileConfiguration.setWidthFull();
        stoveHeatProfileConfiguration.setOpened(false);

        Grid<RoomOverview> rooms = roomOverviewGrid(roomRows, heatingControllers, temperatureSensors, floorSensors);
        Button addRoom = new Button("Add room", VaadinIcon.PLUS.create(), event -> {
            roomRows.add(new RoomOverview("New room", HeatingPlannerHeatSourceType.FLOOR_HEATING, new BigDecimal("21.00"),
                    new BigDecimal("20.00"),
                    new BigDecimal("23.00"), new BigDecimal("27.00"), new BigDecimal("29.00"),
                    new BigDecimal("19.00"), false, new BigDecimal("2.00"), null, null, null));
            rooms.getDataProvider().refreshAll();
            DesktopFormState.markDirty(rooms);
        });
        addRoom.addThemeVariants(ButtonVariant.LUMO_TERTIARY);
        Button manageComfortSchedules = new Button(i18n.tEnglish("heatingPlanner.comfort.schedules"), event -> {
            if (account == null || site == null) return;
            var dialog = new HeatingComfortSchedulesDialog(configurationService, i18n, account.getId(), site.getId(),
                    () -> {
                        comfortSchedules.clear();
                        comfortSchedules.addAll(configurationService.comfortSchedules(account.getId(), site.getId()));
                        roomRows.forEach(row -> {
                            if (row.comfortSchedule != null) {
                                row.setComfortSchedule(comfortSchedules.stream()
                                        .filter(schedule -> schedule.id().equals(row.comfortSchedule.id())).findFirst().orElse(null));
                            }
                        });
                        rooms.getDataProvider().refreshAll();
                    }, id -> roomRows.stream().anyMatch(row -> row.comfortSchedule != null
                            && id.equals(row.comfortSchedule.id())));
            add(dialog);
            dialog.addOpenedChangeListener(opened -> { if (!opened.isOpened()) dialog.removeFromParent(); });
            dialog.open();
        });
        HorizontalLayout roomActions = new HorizontalLayout(addRoom, manageComfortSchedules);
        roomActions.setWrap(true);
        VerticalLayout roomConfigurationContent = new VerticalLayout(rooms, roomActions);
        roomConfigurationContent.addComponentAsFirst(new Paragraph(i18n.tEnglish("heatingPlanner.site.devices")));
        roomConfigurationContent.setPadding(false);
        roomConfigurationContent.setWidthFull();
        roomConfigurationContent.setAlignItems(Alignment.STRETCH);
        Details roomConfiguration = new Details("Rooms and heat sources", roomConfigurationContent);
        roomConfiguration.setWidthFull();
        roomConfiguration.setOpened(false);
        Details recentMeasurements = recentMeasurementsDetails(account.getId(), roomRows, measurementRepository);

        VerticalLayout planHost = new VerticalLayout();
        planHost.setPadding(false);
        planHost.setWidthFull();
        Span activeControlStatus = new Span();
        Button enableActiveControl = new Button("Enable active thermostat control", VaadinIcon.POWER_OFF.create());
        Button disableActiveControl = new Button("Disable active control", VaadinIcon.CLOSE_CIRCLE.create());
        enableActiveControl.addThemeVariants(ButtonVariant.LUMO_PRIMARY, ButtonVariant.LUMO_ERROR);
        disableActiveControl.addThemeVariants(ButtonVariant.LUMO_ERROR);
        HorizontalLayout activeControlActions = new HorizontalLayout(enableActiveControl, disableActiveControl);
        activeControlActions.setWrap(true);
        VerticalLayout activeControlPanel = new VerticalLayout(new H3("Active thermostat control"),
                activeControlStatus, activeControlActions);
        activeControlPanel.setPadding(false);
        activeControlPanel.setSpacing(false);
        java.util.function.Consumer<Boolean> refreshPlan = persist -> {
            planHost.removeAll();
            SiteEntity selectedSite = siteRepository.findByIdAndAccountId(site.getId(), account.getId()).orElse(null);
            if (selectedSite == null) {
                planHost.add(new Paragraph(i18n.tEnglish("heatingPlanner.site.notFound")));
                return;
            }
            refreshSiteOperationStateStatus(siteOperationStateStatus, selectedSite);
            boolean awayMode = siteOperationStateFor(selectedSite) == SiteOperationState.AWAY;
            away.setValue(awayMode);
            List<SiteWeatherEntity> forecast = forecastForHorizon(selectedSite);
            MarketSeries marketSeries = marketSeries(account, selectedSite, decimalOrDefault(taxPercent.getValue(), "25.50"),
                    transferContract.getValue(), forecast, controlPriceService);
            refreshPlannerWeatherGateStatus(plannerWeatherGateStatus, marketSeries.points(),
                    plannerWeatherThreshold.getValue());
            HeatingPlanSimulationService.PriceThresholds priceThresholds;
            try {
                priceThresholds = simulationService.calculatePriceThresholds(marketSeries.points(),
                        decimalOrDefault(cheapPricePercentile.getValue(), "0.2500"),
                        decimalOrDefault(expensivePricePercentile.getValue(), "0.7500"),
                        decimalOrDefault(cheapPriceThreshold.getValue(), "5.0000"),
                        decimalOrDefault(expensivePriceThreshold.getValue(), "20.0000"));
            } catch (IllegalArgumentException ex) {
                planHost.add(new Paragraph(ex.getMessage()));
                return;
            }
            Instant calculationTime = Instant.now();
            var recordedBurn = awayMode ? planService.recordedBurn(account.getId(), selectedSite.getId(), calculationTime) : null;
            List<RoomPlan> roomPlans = roomRows.stream()
                    .map(room -> {
                        MeasurementInputs measurements = measurementInputs(room, measurementService, calculationTime);
                        try {
                            HeatingPlanSimulationService.ThermalModel model = defaultThermalModel();
                            String modelEvidence = "configured conservative thermal defaults";
                            if (account != null && selectedSite != null) {
                                var resolution = thermalModelService.resolveSaved(account.getId(), selectedSite.getId(),
                                        room.room(), model, calculationTime);
                                model = resolution.model();
                                modelEvidence = resolution.learned()
                                        ? "observed cooling model, " + resolution.sampleCount() + " samples, confidence "
                                        + resolution.confidence().movePointRight(2).setScale(2, RoundingMode.HALF_UP) + "% · "
                                        + resolution.reason()
                                        : resolution.reason();
                            }
                            modelEvidence = thermalModelEvidence(modelEvidence, model);
                            return new RoomPlan(room.room(), room.heatSource(), room.heatPumpPriceOptimizationEnabled(),
                                    room.heatPumpTemperatureAdjustment(), room.controller(),
                                    measurements.roomTemperature(), measurements.floorTemperature(),
                                    measurements.roomMeasurement(), measurements.floorMeasurement(),
                                    room.targetRoomTemperature(), room.minimumRoomTemperature(), room.normalFloorTemperature(),
                                    room.maximumPreheatFloorTemperature(), room.absoluteMaximumFloorTemperature(),
                                    room.dischargeFloorSetpoint(), modelEvidence,
                                    simulatePlan(recordedBurn, simulationRequest(
                                            loaded.getValue(), availableFrom.getValue(), availableTo.getValue(),
                                            woodAmount.getValue(), releaseDelay.getValue(), releaseDuration.getValue(),
                                            plannerWeatherThreshold.getValue(), woodWeatherThreshold.getValue(),
                                            measurements.floorTemperature(), measurements.roomTemperature(),
                                            room.targetRoomTemperature(), room.minimumRoomTemperature(), room.normalFloorTemperature(),
                                            room.maximumPreheatFloorTemperature(), room.absoluteMaximumFloorTemperature(),
                                            room.dischargeFloorSetpoint(), marketSeries.points(), model,
                                            measurements.roomMeasurement().fresh(),
                                            measurements.floorMeasurement().fresh()
                                                    || room.heatSource() == HeatingPlannerHeatSourceType.HEAT_PUMP,
                                            priceThresholds, noPreheatWindowEnabled.getValue(),
                                            noPreheatFrom.getValue(), noPreheatTo.getValue(), zoneForSite(selectedSite),
                                            siteOperationStateFor(selectedSite)).withComfortSchedule(
                                            room.comfortSchedule == null ? null : room.comfortSchedule.schedule(),
                                            zoneForSite(selectedSite)), calculationTime),
                                    null, room.comfortSchedule);
                        } catch (IllegalArgumentException ex) {
                            return new RoomPlan(room.room(), room.heatSource(), room.heatPumpPriceOptimizationEnabled(),
                                    room.heatPumpTemperatureAdjustment(), room.controller(),
                                    measurements.roomTemperature(), measurements.floorTemperature(),
                                    measurements.roomMeasurement(), measurements.floorMeasurement(),
                                    room.targetRoomTemperature(), room.minimumRoomTemperature(), room.normalFloorTemperature(),
                                    room.maximumPreheatFloorTemperature(), room.absoluteMaximumFloorTemperature(),
                                    room.dischargeFloorSetpoint(), "Model unavailable because plan inputs are invalid",
                                    null, ex.getMessage().startsWith("heatingPlanner.") ? i18n.tEnglish(ex.getMessage()) : ex.getMessage(), room.comfortSchedule);
                        }
                    })
                    .toList();
            if (roomPlans.isEmpty()) {
                roomPlans = List.of(new RoomPlan("Unconfigured house", HeatingPlannerHeatSourceType.OTHER,
                        false, new BigDecimal("2.00"), null,
                        new BigDecimal("21.00"), new BigDecimal("22.00"),
                        HeatingPlannerMeasurementService.LatestMeasurement.missing(),
                        HeatingPlannerMeasurementService.LatestMeasurement.missing(),
                        new BigDecimal("21.00"), new BigDecimal("20.00"), new BigDecimal("23.00"), new BigDecimal("27.00"),
                        new BigDecimal("29.00"), new BigDecimal("19.00"),
                        thermalModelEvidence("Configured fallback thermal model", defaultThermalModel()),
                        simulatePlan(recordedBurn, simulationRequest(
                                loaded.getValue(), availableFrom.getValue(), availableTo.getValue(),
                                woodAmount.getValue(), releaseDelay.getValue(), releaseDuration.getValue(),
                                plannerWeatherThreshold.getValue(), woodWeatherThreshold.getValue(),
                                new BigDecimal("22.00"), new BigDecimal("21.00"),
                                new BigDecimal("21.00"), new BigDecimal("20.00"), new BigDecimal("23.00"), new BigDecimal("27.00"),
                                new BigDecimal("29.00"), new BigDecimal("19.00"), marketSeries.points(),
                                defaultThermalModel(), false, false, priceThresholds,
                                noPreheatWindowEnabled.getValue(), noPreheatFrom.getValue(),
                                noPreheatTo.getValue(), zoneForSite(selectedSite),
                                siteOperationStateFor(selectedSite)), calculationTime),
                        null, null));
            }
            if (persist) {
                Map<String, HeatingPlanSimulationService.SimulationResult> resultsByRoom = new LinkedHashMap<>();
                roomPlans.stream()
                        .filter(roomPlan -> roomPlan.result() != null)
                        .forEach(roomPlan -> resultsByRoom.put(roomPlan.room(), roomPlan.result()));
                if (!resultsByRoom.isEmpty()) {
                    boolean persisted = planService.persistSimulatedPlan(
                            account.getId(), selectedSite.getId(), resultsByRoom);
                    if (persisted) {
                        var activation = activeControlService.activateLatestRecalculatedPlanIfOptedIn(
                                account.getId(), selectedSite.getId(), calculationTime);
                        if (activation.statusMessage() != null) {
                            Notification.show(activation.statusMessage());
                        }
                    }
                }
            }
            PlanEvidenceInputs evidenceInputs = new PlanEvidenceInputs(calculationTime,
                    plannerWeatherThreshold.getValue(), woodWeatherThreshold.getValue(), loaded.getValue(),
                    availableFrom.getValue(), availableTo.getValue(), woodAmount.getValue(),
                    releaseDelay.getValue(), releaseDuration.getValue(), priceThresholds.cheapPriceThreshold(),
                    priceThresholds.expensivePriceThreshold(), cheapPricePercentile.getValue(),
                    expensivePricePercentile.getValue(), decimalOrDefault(cheapPriceThreshold.getValue(), "5.0000"),
                    decimalOrDefault(expensivePriceThreshold.getValue(), "20.0000"),
                    noPreheatWindowEnabled.getValue(), noPreheatFrom.getValue(), noPreheatTo.getValue());
            ZoneId chartZone = zoneForSite(selectedSite);
            var chartHistory = planService.chartHistory(account.getId(),
                    selectedSite == null ? null : selectedSite.getId(),
                    calculationTime.atZone(chartZone).toLocalDate().atStartOfDay(chartZone).toInstant(), calculationTime);
            planHost.add(planContent(roomPlans, selectedSite, forecast, marketSeries, evidenceInputs,
                    heatPumpControlEnabled.getValue(), chartHistory));
            refreshActiveControlState(activeControlService, account.getId(), selectedSite,
                    activeControlStatus, enableActiveControl, disableActiveControl);
        };
        Runnable calculate = () -> refreshPlan.accept(true);
        away.addValueChangeListener(event -> {
            if (!event.isFromClient()) return;
            try {
                siteService.setOperationState(account.getId(), site.getId(),
                        event.getValue() ? SiteOperationState.AWAY : SiteOperationState.NORMAL);
                refreshPlan.accept(false);
            } catch (RuntimeException exception) {
                away.setValue(event.getOldValue());
                Notification.show("Could not confirm the site operation state.").addThemeVariants(NotificationVariant.LUMO_ERROR);
            }
        });
        Button recalculate = new Button("Recalculate plan", VaadinIcon.REFRESH.create(), event -> calculate.run());
        recalculate.setWidthFull();
        recalculate.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        Button thermalModels = new Button("Thermal model", VaadinIcon.COG.create(), event -> {
            if (account == null || site == null) {
                Notification.show("Select a site to inspect its thermal models")
                        .addThemeVariants(NotificationVariant.LUMO_WARNING);
                return;
            }
            openThermalModelDialog(thermalModelService, account.getId(), site,
                    () -> refreshActiveControlState(activeControlService, account.getId(), site,
                            activeControlStatus, enableActiveControl, disableActiveControl));
        });
        activeControlActions.add(thermalModels);
        enableActiveControl.addClickListener(event -> {
            SiteEntity selectedSite = site;
            if (account == null || selectedSite == null) return;
            var readiness = activeControlService.readiness(account.getId(), selectedSite.getId(), Instant.now());
            if (!readiness.ready()) {
                showActiveControlIssues(readiness.issues());
                return;
            }
            Dialog confirmation = new Dialog();
            confirmation.setHeaderTitle("Enable active thermostat control?");
            VerticalLayout content = new VerticalLayout(
                    new Paragraph("Heating Planner will send the active plan's floor setpoints to the selected Zigbee thermostats."),
                    new Span("Plan: " + readiness.candidatePlanVersion()),
                    new Span(readiness.issues().isEmpty()
                            ? "Fresh room and floor sensors, learned-model confidence, gateway state, and plan coverage have been verified."
                            : "Only rooms passing sensor, model, gateway, and plan checks will be controlled. Excluded rooms remain on fallback: "
                            + String.join("; ", readiness.issues())));
            content.setPadding(false);
            Button confirm = new Button("Enable control", click -> {
                try {
                    activeControlService.activate(account.getId(), selectedSite.getId(), Instant.now());
                    confirmation.close();
                    Notification.show("Active thermostat control enabled")
                            .addThemeVariants(NotificationVariant.LUMO_SUCCESS);
                    refreshActiveControlState(activeControlService, account.getId(), selectedSite,
                            activeControlStatus, enableActiveControl, disableActiveControl);
                } catch (IllegalStateException ex) {
                    confirmation.close();
                    Notification.show(ex.getMessage()).addThemeVariants(NotificationVariant.LUMO_ERROR);
                }
            });
            confirm.addThemeVariants(ButtonVariant.LUMO_PRIMARY, ButtonVariant.LUMO_ERROR);
            confirmation.add(content);
            confirmation.getFooter().add(new Button("Cancel", click -> confirmation.close()), confirm);
            confirmation.open();
        });
        disableActiveControl.addClickListener(event -> {
            SiteEntity selectedSite = site;
            if (account == null || selectedSite == null) return;
            activeControlService.disable(account.getId(), selectedSite.getId(), Instant.now());
            Notification.show("Active control disabled; Heating Planner commands were expired")
                    .addThemeVariants(NotificationVariant.LUMO_SUCCESS);
            refreshActiveControlState(activeControlService, account.getId(), selectedSite,
                    activeControlStatus, enableActiveControl, disableActiveControl);
        });
        Button saveConfiguration = new Button("Save rooms", VaadinIcon.CHECK.create(), event -> {
            SiteEntity selectedSite = site;
            if (account == null || selectedSite == null) {
                Notification.show("Select a site before saving").addThemeVariants(NotificationVariant.LUMO_WARNING);
                return;
            }
            try {
                configurationService.save(account.getId(), selectedSite.getId(),
                        new HeatingPlannerConfigurationService.SettingsConfiguration(
                                plannerEnabled.getValue(),
                                decimalOrDefault(plannerWeatherThreshold.getValue(), "5.00"),
                                decimalOrDefault(woodWeatherThreshold.getValue(), "0.00"),
                                decimalOrDefault(taxPercent.getValue(), "25.50"),
                                transferContract.getValue() == null ? null : transferContract.getValue().getId(),
                                loaded.getValue(),
                                availableFrom.getValue(),
                                availableTo.getValue(),
                                decimalOrDefault(woodAmount.getValue(), "8.00"),
                                minutesFromHours(releaseDelay.getValue(), 45),
                                minutesFromHours(releaseDuration.getValue(), 360),
                                decimalOrDefault(cheapPriceThreshold.getValue(), "5.0000"),
                                decimalOrDefault(expensivePriceThreshold.getValue(), "20.0000"),
                                decimalOrDefault(cheapPricePercentile.getValue(), "0.2500"),
                                decimalOrDefault(expensivePricePercentile.getValue(), "0.7500"),
                                noPreheatWindowEnabled.getValue(),
                                timeOrDefault(noPreheatFrom.getValue(), LocalTime.of(22, 0)),
                                timeOrDefault(noPreheatTo.getValue(), LocalTime.of(5, 0))
                        ),
                        roomRows.stream()
                                .map(row -> new HeatingPlannerConfigurationService.RoomConfiguration(
                                        row.room(), row.heatSource(), row.heatPumpPriceOptimizationEnabled(),
                                        row.heatPumpTemperatureAdjustment(), row.targetRoomTemperature(), row.minimumRoomTemperature(),
                                        row.normalFloorTemperature(), row.maximumPreheatFloorTemperature(),
                                        row.absoluteMaximumFloorTemperature(), row.dischargeFloorSetpoint(),
                                        row.controller() == null ? null : row.controller().getId(),
                                        row.roomSensor() == null ? null : row.roomSensor().getId(),
                                        row.floorSensor() == null ? null : row.floorSensor().getId(), row.comfortSchedule
                                ))
                                .toList());
                DesktopFormState.saved(rooms);
                Notification.show("Heating Planner rooms saved").addThemeVariants(NotificationVariant.LUMO_SUCCESS);
                calculate.run();
            } catch (IllegalArgumentException ex) {
                String message = ex.getMessage().startsWith("heatingPlanner.") ? i18n.tEnglish(ex.getMessage()) : ex.getMessage();
                Notification.show(message).addThemeVariants(NotificationVariant.LUMO_ERROR);
            }
        });
        saveConfiguration.addThemeVariants(ButtonVariant.LUMO_SUCCESS, ButtonVariant.LUMO_PRIMARY);
        roomConfigurationContent.add(saveConfiguration);
        plannerEnabled.addValueChangeListener(event -> {
            if (loadingConfiguration.get()) {
                return;
            }
            SiteEntity selectedSite = site;
            if (account == null || selectedSite == null) {
                Notification.show("Select a site before changing Heating Planner status")
                        .addThemeVariants(NotificationVariant.LUMO_WARNING);
                return;
            }
            try {
                savePlannerSettings(configurationService, account.getId(), selectedSite, plannerEnabled,
                        plannerWeatherThreshold, woodWeatherThreshold, taxPercent, transferContract,
                        loaded, availableFrom, availableTo, woodAmount, releaseDelay, releaseDuration,
                        cheapPriceThreshold, expensivePriceThreshold, cheapPricePercentile, expensivePricePercentile, noPreheatWindowEnabled, noPreheatFrom, noPreheatTo);
                if (!event.getValue()) {
                    activeControlService.disable(account.getId(), selectedSite.getId(), Instant.now());
                }
                Notification.show(event.getValue() ? "Heating Planner enabled" : "Heating Planner disabled")
                        .addThemeVariants(NotificationVariant.LUMO_SUCCESS);
                refreshActiveControlState(activeControlService, account.getId(), selectedSite,
                        activeControlStatus, enableActiveControl, disableActiveControl);
            } catch (IllegalArgumentException ex) {
                Notification.show(ex.getMessage()).addThemeVariants(NotificationVariant.LUMO_ERROR);
                loadingConfiguration.set(true);
                plannerEnabled.setValue(event.getOldValue());
                loadingConfiguration.set(false);
            }
        });
        heatPumpControlEnabled.addValueChangeListener(event -> {
            if (loadingConfiguration.get()) return;
            SiteEntity selectedSite = site;
            if (account == null || selectedSite == null) return;
            configurationService.setHeatPumpControlEnabled(account.getId(), selectedSite.getId(), event.getValue());
            Notification.show(event.getValue() ? "Heating Planner heat-pump control enabled"
                    : "Heat pumps are now observed only").addThemeVariants(NotificationVariant.LUMO_SUCCESS);
        });
        plannerWeatherThreshold.addValueChangeListener(event -> {
            if (!loadingConfiguration.get()) {
                savePlannerSettingsSilently(configurationService, account.getId(),
                        site, plannerEnabled, plannerWeatherThreshold, woodWeatherThreshold,
                        taxPercent, transferContract, loaded, availableFrom, availableTo, woodAmount,
                        releaseDelay, releaseDuration, cheapPriceThreshold, expensivePriceThreshold,
                        cheapPricePercentile, expensivePricePercentile, noPreheatWindowEnabled, noPreheatFrom, noPreheatTo);
                calculate.run();
            }
        });
        woodWeatherThreshold.addValueChangeListener(event -> {
            if (!loadingConfiguration.get()) {
                savePlannerSettingsSilently(configurationService, account.getId(),
                        site, plannerEnabled, plannerWeatherThreshold, woodWeatherThreshold,
                        taxPercent, transferContract, loaded, availableFrom, availableTo, woodAmount,
                        releaseDelay, releaseDuration, cheapPriceThreshold, expensivePriceThreshold,
                        cheapPricePercentile, expensivePricePercentile, noPreheatWindowEnabled, noPreheatFrom, noPreheatTo);
                calculate.run();
            }
        });
        taxPercent.addValueChangeListener(event -> {
            if (!loadingConfiguration.get()) {
                savePlannerSettingsSilently(configurationService, account.getId(),
                        site, plannerEnabled, plannerWeatherThreshold, woodWeatherThreshold,
                        taxPercent, transferContract, loaded, availableFrom, availableTo, woodAmount,
                        releaseDelay, releaseDuration, cheapPriceThreshold, expensivePriceThreshold,
                        cheapPricePercentile, expensivePricePercentile, noPreheatWindowEnabled, noPreheatFrom, noPreheatTo);
                calculate.run();
            }
        });
        cheapPriceThreshold.addValueChangeListener(event -> {
            if (!loadingConfiguration.get()) {
                savePlannerSettingsSilently(configurationService, account.getId(),
                        site, plannerEnabled, plannerWeatherThreshold, woodWeatherThreshold,
                        taxPercent, transferContract, loaded, availableFrom, availableTo, woodAmount,
                        releaseDelay, releaseDuration, cheapPriceThreshold, expensivePriceThreshold,
                        cheapPricePercentile, expensivePricePercentile, noPreheatWindowEnabled, noPreheatFrom, noPreheatTo);
                calculate.run();
            }
        });
        expensivePriceThreshold.addValueChangeListener(event -> {
            if (!loadingConfiguration.get()) {
                savePlannerSettingsSilently(configurationService, account.getId(),
                        site, plannerEnabled, plannerWeatherThreshold, woodWeatherThreshold,
                        taxPercent, transferContract, loaded, availableFrom, availableTo, woodAmount,
                        releaseDelay, releaseDuration, cheapPriceThreshold, expensivePriceThreshold,
                        cheapPricePercentile, expensivePricePercentile, noPreheatWindowEnabled, noPreheatFrom, noPreheatTo);
                calculate.run();
            }
        });
        cheapPricePercentile.addValueChangeListener(event -> {
            if (!loadingConfiguration.get()) {
                savePlannerSettingsSilently(configurationService, account.getId(),
                        site, plannerEnabled, plannerWeatherThreshold, woodWeatherThreshold,
                        taxPercent, transferContract, loaded, availableFrom, availableTo, woodAmount,
                        releaseDelay, releaseDuration, cheapPriceThreshold, expensivePriceThreshold,
                        cheapPricePercentile, expensivePricePercentile, noPreheatWindowEnabled, noPreheatFrom, noPreheatTo);
                calculate.run();
            }
        });
        expensivePricePercentile.addValueChangeListener(event -> {
            if (!loadingConfiguration.get()) {
                savePlannerSettingsSilently(configurationService, account.getId(),
                        site, plannerEnabled, plannerWeatherThreshold, woodWeatherThreshold,
                        taxPercent, transferContract, loaded, availableFrom, availableTo, woodAmount,
                        releaseDelay, releaseDuration, cheapPriceThreshold, expensivePriceThreshold,
                        cheapPricePercentile, expensivePricePercentile, noPreheatWindowEnabled, noPreheatFrom, noPreheatTo);
                calculate.run();
            }
        });
        noPreheatWindowEnabled.addValueChangeListener(event -> {
            if (!loadingConfiguration.get()) {
                savePlannerSettingsSilently(configurationService, account.getId(),
                        site, plannerEnabled, plannerWeatherThreshold, woodWeatherThreshold,
                        taxPercent, transferContract, loaded, availableFrom, availableTo, woodAmount,
                        releaseDelay, releaseDuration, cheapPriceThreshold, expensivePriceThreshold,
                        cheapPricePercentile, expensivePricePercentile, noPreheatWindowEnabled, noPreheatFrom, noPreheatTo);
                calculate.run();
            }
        });
        noPreheatFrom.addValueChangeListener(event -> {
            if (!loadingConfiguration.get()) {
                savePlannerSettingsSilently(configurationService, account.getId(),
                        site, plannerEnabled, plannerWeatherThreshold, woodWeatherThreshold,
                        taxPercent, transferContract, loaded, availableFrom, availableTo, woodAmount,
                        releaseDelay, releaseDuration, cheapPriceThreshold, expensivePriceThreshold,
                        cheapPricePercentile, expensivePricePercentile, noPreheatWindowEnabled, noPreheatFrom, noPreheatTo);
                calculate.run();
            }
        });
        noPreheatTo.addValueChangeListener(event -> {
            if (!loadingConfiguration.get()) {
                savePlannerSettingsSilently(configurationService, account.getId(),
                        site, plannerEnabled, plannerWeatherThreshold, woodWeatherThreshold,
                        taxPercent, transferContract, loaded, availableFrom, availableTo, woodAmount,
                        releaseDelay, releaseDuration, cheapPriceThreshold, expensivePriceThreshold,
                        cheapPricePercentile, expensivePricePercentile, noPreheatWindowEnabled, noPreheatFrom, noPreheatTo);
                calculate.run();
            }
        });
        transferContract.addValueChangeListener(event -> {
            if (!loadingConfiguration.get()) {
                savePlannerSettingsSilently(configurationService, account.getId(),
                        site, plannerEnabled, plannerWeatherThreshold, woodWeatherThreshold,
                        taxPercent, transferContract, loaded, availableFrom, availableTo, woodAmount,
                        releaseDelay, releaseDuration, cheapPriceThreshold, expensivePriceThreshold,
                        cheapPricePercentile, expensivePricePercentile, noPreheatWindowEnabled, noPreheatFrom, noPreheatTo);
                calculate.run();
            }
        });
        loaded.addValueChangeListener(event -> {
            if (!loadingConfiguration.get()) {
                savePlannerSettingsSilently(configurationService, account.getId(),
                        site, plannerEnabled, plannerWeatherThreshold, woodWeatherThreshold,
                        taxPercent, transferContract, loaded, availableFrom, availableTo, woodAmount,
                        releaseDelay, releaseDuration, cheapPriceThreshold, expensivePriceThreshold,
                        cheapPricePercentile, expensivePricePercentile, noPreheatWindowEnabled, noPreheatFrom, noPreheatTo);
                calculate.run();
            }
        });
        availableFrom.addValueChangeListener(event -> {
            if (!loadingConfiguration.get()) {
                savePlannerSettingsSilently(configurationService, account.getId(),
                        site, plannerEnabled, plannerWeatherThreshold, woodWeatherThreshold,
                        taxPercent, transferContract, loaded, availableFrom, availableTo, woodAmount,
                        releaseDelay, releaseDuration, cheapPriceThreshold, expensivePriceThreshold,
                        cheapPricePercentile, expensivePricePercentile, noPreheatWindowEnabled, noPreheatFrom, noPreheatTo);
                calculate.run();
            }
        });
        availableTo.addValueChangeListener(event -> {
            if (!loadingConfiguration.get()) {
                savePlannerSettingsSilently(configurationService, account.getId(),
                        site, plannerEnabled, plannerWeatherThreshold, woodWeatherThreshold,
                        taxPercent, transferContract, loaded, availableFrom, availableTo, woodAmount,
                        releaseDelay, releaseDuration, cheapPriceThreshold, expensivePriceThreshold,
                        cheapPricePercentile, expensivePricePercentile, noPreheatWindowEnabled, noPreheatFrom, noPreheatTo);
                calculate.run();
            }
        });
        woodAmount.addValueChangeListener(event -> {
            if (!loadingConfiguration.get()) {
                savePlannerSettingsSilently(configurationService, account.getId(),
                        site, plannerEnabled, plannerWeatherThreshold, woodWeatherThreshold,
                        taxPercent, transferContract, loaded, availableFrom, availableTo, woodAmount,
                        releaseDelay, releaseDuration, cheapPriceThreshold, expensivePriceThreshold,
                        cheapPricePercentile, expensivePricePercentile, noPreheatWindowEnabled, noPreheatFrom, noPreheatTo);
                calculate.run();
            }
        });
        releaseDelay.addValueChangeListener(event -> {
            if (!loadingConfiguration.get()) {
                savePlannerSettingsSilently(configurationService, account.getId(),
                        site, plannerEnabled, plannerWeatherThreshold, woodWeatherThreshold,
                        taxPercent, transferContract, loaded, availableFrom, availableTo, woodAmount,
                        releaseDelay, releaseDuration, cheapPriceThreshold, expensivePriceThreshold,
                        cheapPricePercentile, expensivePricePercentile, noPreheatWindowEnabled, noPreheatFrom, noPreheatTo);
                calculate.run();
            }
        });
        releaseDuration.addValueChangeListener(event -> {
            if (!loadingConfiguration.get()) {
                savePlannerSettingsSilently(configurationService, account.getId(),
                        site, plannerEnabled, plannerWeatherThreshold, woodWeatherThreshold,
                        taxPercent, transferContract, loaded, availableFrom, availableTo, woodAmount,
                        releaseDelay, releaseDuration, cheapPriceThreshold, expensivePriceThreshold,
                        cheapPricePercentile, expensivePricePercentile, noPreheatWindowEnabled, noPreheatFrom, noPreheatTo);
                calculate.run();
            }
        });
        updateSiteWeatherStatus(siteWeatherStatus, configureSiteWeather, site);
        updateWeatherForecastChart(weatherForecastChartHost, site);
        loadConfiguration(configurationService, account.getId(), site,
                loadingConfiguration, plannerEnabled, heatPumpControlEnabled, plannerWeatherThreshold, woodWeatherThreshold,
                taxPercent, transferContract, loaded, availableFrom, availableTo, woodAmount,
                releaseDelay, releaseDuration, cheapPriceThreshold, expensivePriceThreshold,
                cheapPricePercentile, expensivePricePercentile, noPreheatWindowEnabled,
                noPreheatFrom, noPreheatTo, roomRows, rooms,
                heatingControllers, temperatureSensors, floorSensors, transferContracts);
        loadNotificationOptions(configurationService, account.getId(),
                site, loadingConfiguration, notifyThermostatChanges, notifyHeatPumpChanges);
        calculate.run();

        card.add(heading, siteContext, summary, siteOperationStatePanel, plannerWeatherGatePanel, activeControlPanel, siteConfiguration, notifications, roomConfiguration, recentMeasurements, stoveConfiguration,
                stoveHeatProfileConfiguration, recalculate, planHost);
        add(card);
    }

    private void loadNotificationOptions(HeatingPlannerConfigurationService service, Long accountId, SiteEntity site,
                                         AtomicBoolean loading, Checkbox thermostat, Checkbox heatPump) {
        var options = accountId == null || site == null
                ? new HeatingPlannerConfigurationService.ChangeNotifications(false, false)
                : service.changeNotifications(accountId, site.getId());
        loading.set(true);
        try {
            thermostat.setValue(options.thermostat());
            heatPump.setValue(options.heatPump());
        } finally {
            loading.set(false);
        }
    }

    private Details recentMeasurementsDetails(Long accountId, List<RoomOverview> roomRows,
                                               DeviceMeasurementService measurementRepository) {
        VerticalLayout content = new VerticalLayout();
        content.setPadding(false);
        content.setWidthFull();
        content.setAlignItems(Alignment.STRETCH);

        Span status = new Span();
        VerticalLayout groups = new VerticalLayout();
        groups.setPadding(false);
        groups.setWidthFull();
        groups.setAlignItems(Alignment.STRETCH);

        Runnable refresh = () -> {
            groups.removeAll();
            if (accountId == null) {
                status.setText("Sign in to see received sensor readings.");
                return;
            }
            Instant after = Instant.now().minus(Duration.ofHours(12));
            var deviceIds = roomRows.stream()
                    .flatMap(row -> Stream.of(row.controller(), row.roomSensor(), row.floorSensor()))
                    .filter(Objects::nonNull).map(DeviceEntity::getId).collect(Collectors.toSet());
            List<RecentMeasurementRow> rows = measurementRepository
                    .latestForAccount(accountId, after)
                    .stream()
                    .filter(measurement -> measurement.getDevice() != null
                            && deviceIds.contains(measurement.getDevice().getId()))
                    .map(this::recentMeasurementRow)
                    .toList();
            Map<DeviceMeasurementType, List<RecentMeasurementRow>> rowsByType = new EnumMap<>(DeviceMeasurementType.class);
            for (RecentMeasurementRow row : rows) {
                rowsByType.computeIfAbsent(row.measurementType(), type -> new ArrayList<>()).add(row);
            }
            for (DeviceMeasurementType type : DeviceMeasurementType.values()) {
                List<RecentMeasurementRow> typeRows = rowsByType.get(type);
                if (typeRows != null) {
                    groups.add(new H3(measurementTypeLabel(type) + " (" + typeRows.size() + ")"),
                            recentMeasurementsGrid(accountId, typeRows, measurementRepository));
                }
            }
            status.setText("Showing the latest value for " + rows.size()
                    + " distinct device and measurement combinations from the past 12 hours. Cloud snapshot times are poll times, not sensor report times. Click a row for history.");
        };
        Button refreshButton = new Button("Refresh readings", VaadinIcon.REFRESH.create(), event -> refresh.run());
        refreshButton.addThemeVariants(ButtonVariant.LUMO_TERTIARY);
        content.add(new Paragraph(i18n.tEnglish("heatingPlanner.site.readings")), status, refreshButton, groups);
        Details details = new Details("Recent sensor readings", content);
        details.setWidthFull();
        details.setOpened(false);
        AtomicBoolean initialized = new AtomicBoolean(false);
        details.addOpenedChangeListener(event -> {
            if (event.isOpened() && initialized.compareAndSet(false, true)) refresh.run();
        });
        return details;
    }

    private Grid<RecentMeasurementRow> recentMeasurementsGrid(Long accountId, List<RecentMeasurementRow> rows,
                                                            DeviceMeasurementService measurementRepository) {
        Grid<RecentMeasurementRow> grid = new Grid<>(RecentMeasurementRow.class, false);
        grid.setWidthFull();
        grid.addColumn(RecentMeasurementRow::measuredAt)
                .setHeader("Measured")
                .setWidth("170px")
                .setFlexGrow(0);
        grid.addColumn(RecentMeasurementRow::receivedAt)
                .setHeader("Received")
                .setWidth("170px")
                .setFlexGrow(0);
        grid.addComponentColumn(row -> wrappingCell(row.device()))
                .setHeader("Device")
                .setFlexGrow(2);
        grid.addColumn(RecentMeasurementRow::source)
                .setHeader("Source")
                .setWidth("160px")
                .setFlexGrow(0);
        grid.addColumn(RecentMeasurementRow::sourceKey)
                .setHeader("Property")
                .setFlexGrow(1);
        grid.addColumn(RecentMeasurementRow::type)
                .setHeader("Type")
                .setWidth("170px")
                .setFlexGrow(0);
        grid.addColumn(RecentMeasurementRow::value)
                .setHeader("Value")
                .setWidth("110px")
                .setFlexGrow(0);
        grid.addThemeVariants(GridVariant.LUMO_ROW_STRIPES, GridVariant.LUMO_WRAP_CELL_CONTENT);
        grid.setAllRowsVisible(true);
        grid.addItemClickListener(event -> openMeasurementHistoryDialog(
                accountId, event.getItem(), measurementRepository));
        grid.setItems(rows);
        return grid;
    }

    private String measurementTypeLabel(DeviceMeasurementType type) {
        return switch (type) {
            case TEMPERATURE -> "Temperature";
            case HUMIDITY -> "Humidity";
            case BATTERY_PERCENTAGE -> "Battery percentage";
            case THERMOSTAT_SETPOINT -> "Thermostat setpoint";
        };
    }

    private String measurementUnit(DeviceMeasurementType type) {
        return switch (type) {
            case TEMPERATURE, THERMOSTAT_SETPOINT -> "°C";
            case HUMIDITY, BATTERY_PERCENTAGE -> "%";
        };
    }

    private void showError(String message) {
        Notification.show(message, 5000, Notification.Position.BOTTOM_CENTER)
                .addThemeVariants(NotificationVariant.LUMO_ERROR);
    }

    private double valueOrDefault(Double value, double fallback) {
        return value == null ? fallback : value;
    }

    private RecentMeasurementRow recentMeasurementRow(DeviceMeasurementEntity measurement) {
        DeviceEntity device = measurement.getDevice();
        String deviceName = device == null ? "-" : deviceLabel(device);
        return new RecentMeasurementRow(
                measurement.getMeasuredAt() == null ? "Cloud snapshot (report time unknown)" : formatInstant(measurement.getMeasuredAt()),
                formatInstant(measurement.getReceivedAt()),
                deviceName,
                device.getId(),
                measurement.getSource().toString(),
                measurement.getSourceKey(),
                measurement.getMeasurementType() + " · " + measurement.getMeasurementKey(),
                measurement.getValue().stripTrailingZeros().toPlainString(),
                measurement.getMeasurementType(),
                measurement.getMeasurementKey()
        );
    }

    private void openMeasurementHistoryDialog(Long accountId, RecentMeasurementRow selected,
                                              DeviceMeasurementService measurementRepository) {
        if (accountId == null || selected == null) {
            return;
        }
        List<DeviceMeasurementEntity> measurements = measurementRepository.recentHistory(
                        accountId, selected.deviceId(), selected.measurementType(), selected.measurementKey());
        List<RecentMeasurementRow> history = measurements
                .stream()
                .map(this::recentMeasurementRow)
                .toList();
        Grid<RecentMeasurementRow> historyGrid = new Grid<>(RecentMeasurementRow.class, false);
        historyGrid.addColumn(RecentMeasurementRow::measuredAt).setHeader("Measured").setFlexGrow(1);
        historyGrid.addColumn(RecentMeasurementRow::receivedAt).setHeader("Received").setFlexGrow(1);
        historyGrid.addColumn(RecentMeasurementRow::value).setHeader("Value").setWidth("120px").setFlexGrow(0);
        historyGrid.addThemeVariants(GridVariant.LUMO_ROW_STRIPES);
        historyGrid.setItems(history);
        historyGrid.setWidthFull();
        historyGrid.setHeight("320px");
        historyGrid.getStyle().set("flex-shrink", "0");

        VerticalLayout content = new VerticalLayout();
        content.setPadding(false);
        content.setWidthFull();
        content.setAlignItems(Alignment.STRETCH);
        content.add(new Paragraph(selected.device() + " · Newest " + history.size()
                        + " history values (limited to 500). Times shown in " + displayZone.getId() + "."),
                new DeviceMeasurementHistoryChart(measurements, displayZone,
                        measurementTypeLabel(selected.measurementType()), measurementUnit(selected.measurementType())),
                historyGrid);

        Dialog dialog = new Dialog();
        dialog.setHeaderTitle(selected.device() + " · " + selected.type());
        dialog.setWidth("min(900px, 95vw)");
        dialog.setMaxHeight("90vh");
        dialog.add(content);
        dialog.getFooter().add(new Button("Close", event -> dialog.close()));
        dialog.open();
    }

    private VerticalLayout planContent(List<RoomPlan> roomPlans, SiteEntity site,
                                       List<SiteWeatherEntity> forecast, MarketSeries marketSeries,
                                       PlanEvidenceInputs inputs, boolean heatPumpControlEnabled,
                                       Map<String, List<HeatingPlanSimulationService.SimulationPoint>> chartHistory) {
        VerticalLayout plan = new VerticalLayout();
        plan.setPadding(false);
        Details evidence = new Details("Inputs used to determine this plan",
                evidenceContent(roomPlans, site, forecast, marketSeries, inputs, heatPumpControlEnabled));
        evidence.setOpened(false);
        Details calculationBreakdown = roomCalculationBreakdown(roomPlans);
        ZoneId zone = zoneForSite(site);
        LocalDate today = inputs.calculatedAt().atZone(zone).toLocalDate();
        VerticalLayout todayContent = dayContent(roomPlans, today, true, heatPumpControlEnabled,
                marketSeries, chartHistory, zone, inputs.calculatedAt());
        VerticalLayout tomorrowContent = dayContent(roomPlans, today.plusDays(1), false, heatPumpControlEnabled,
                marketSeries, Map.of(), zone, inputs.calculatedAt());
        Tab todayTab = new Tab("Today");
        Tab tomorrowTab = new Tab("Tomorrow");
        Tabs tabs = new Tabs(todayTab, tomorrowTab);
        tabs.setWidthFull();
        tomorrowContent.setVisible(false);
        tabs.addSelectedChangeListener(event -> {
            boolean showToday = event.getSelectedTab() == todayTab;
            todayContent.setVisible(showToday);
            tomorrowContent.setVisible(!showToday);
        });
        plan.add(evidence, calculationBreakdown, tabs, todayContent, tomorrowContent);
        return plan;
    }

    private NumberField numberField(String label, double value, double min, double max) {
        NumberField field = new NumberField(label);
        field.setValue(value);
        field.setMin(min);
        field.setMax(max);
        field.setStep(0.25);
        return field;
    }

    private void refreshActiveControlState(HeatingPlannerActiveControlService service, Long accountId, SiteEntity site,
                                           Span status, Button enable, Button disable) {
        if (accountId == null || site == null) {
            status.setText("Select a site to check active-control readiness.");
            enable.setEnabled(false);
            disable.setEnabled(false);
            return;
        }
        var readiness = service.readiness(accountId, site.getId(), Instant.now());
        boolean plannerInactive = readiness.issues().stream()
                .anyMatch(issue -> issue.contains("Heating Planner is inactive"));
        status.getElement().getThemeList().removeAll(List.of("success", "warning", "contrast"));
        if (readiness.active() && plannerInactive) {
            status.setText("Opted in, currently inactive — the latest plan is weather-gated off, so existing heating controls keep priority. "
                    + String.join("; ", readiness.issues()));
            status.getElement().getThemeList().addAll(List.of("badge", "contrast"));
        } else if (readiness.active()) {
            boolean activationDeferred = readiness.lastAutomationError() != null
                    || readiness.issues().contains("No floor-heating room currently passes all active-control checks");
            String excludedRooms = readiness.issues().stream()
                    .filter(issue -> issue.contains(":"))
                    .filter(issue -> readiness.lastAutomationError() == null
                            || !readiness.lastAutomationError().contains(issue))
                    .collect(java.util.stream.Collectors.joining("; "));
            status.setText((activationDeferred ? "Opted in, automatic activation deferred" : "ACTIVE")
                    + " — automatic recalculation runs every 15 minutes"
                    + (readiness.lastAutomaticActivationAt() == null ? ""
                    : "; last automatic activation " + formatInstant(readiness.lastAutomaticActivationAt()))
                    + (readiness.lastAutomationError() == null ? ""
                    : "; latest automation status: " + readiness.lastAutomationError())
                    + (excludedRooms.isEmpty() ? "" : "; excluded rooms remain on fallback: " + excludedRooms));
            status.getElement().getThemeList().addAll(List.of("badge", activationDeferred ? "warning" : "success"));
        } else if (readiness.ready()) {
            status.setText(readiness.issues().isEmpty()
                    ? "Ready — all activation checks pass. Review and explicitly enable control when desired."
                    : "Partially ready — ready rooms can use active control; excluded rooms remain on fallback. "
                    + String.join("; ", readiness.issues()));
            status.getElement().getThemeList().addAll(List.of("badge", "contrast"));
        } else {
            status.setText("Not ready — " + String.join("; ", readiness.issues()));
            status.getElement().getThemeList().addAll(List.of("badge", "warning"));
        }
        enable.setText(readiness.active() ? "Activate latest recalculated plan" : "Enable active thermostat control");
        enable.setEnabled(readiness.ready());
        disable.setEnabled(readiness.active());
    }

    private void openThermalModelDialog(HeatingPlannerThermalModelService service, Long accountId, SiteEntity site,
                                        Runnable refreshReadiness) {
        Dialog dialog = new Dialog();
        dialog.setHeaderTitle("Thermal models · " + site.getName());
        dialog.setWidth("1050px");
        dialog.setMaxWidth("95vw");
        Grid<HeatingPlannerThermalModelService.ModelStatus> grid = new Grid<>();
        grid.setWidthFull();
        grid.setAllRowsVisible(true);
        grid.addColumn(model -> model.roomName() + (model.enabled() ? "" : " (disabled)"))
                .setHeader("Room").setFlexGrow(1);
        grid.addColumn(model -> model.confidence().movePointRight(2).setScale(2, RoundingMode.HALF_UP) + "%")
                .setHeader("Confidence").setWidth("115px").setFlexGrow(0);
        grid.addColumn(HeatingPlannerThermalModelService.ModelStatus::sampleCount)
                .setHeader("Cooling intervals").setWidth("140px").setFlexGrow(0);
        grid.addComponentColumn(model -> wrappingCell(model.status())).setHeader("Model requirement").setFlexGrow(2);
        DateTimeFormatter dateTime = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm").withZone(zoneForSite(site));
        grid.addComponentColumn(model -> wrappingCell("Trained: "
                + (model.trainedAt() == null ? "—" : dateTime.format(model.trainedAt()))
                + " · Last cooling observation: "
                + (model.evidenceAt() == null ? "—" : dateTime.format(model.evidenceAt()))))
                .setHeader("Evidence").setFlexGrow(2);
        VerticalLayout rebuildResults = new VerticalLayout();
        rebuildResults.setPadding(false);
        rebuildResults.setSpacing(false);
        Span summary = new Span();
        Runnable refresh = () -> {
            var models = service.modelStatuses(accountId, site.getId(), Instant.now());
            grid.setItems(models);
            summary.setText(models.isEmpty() ? "Save rooms and their sensors before rebuilding models."
                    : models.size() + " saved room models · dates in " + zoneForSite(site));
        };
        Button rebuild = new Button("Rebuild from retained measurements", VaadinIcon.REFRESH.create(), event -> {
            rebuildResults.removeAll();
            try {
                var results = service.rebuildModels(accountId, site.getId(), Instant.now());
                results.forEach(result -> rebuildResults.add(new Paragraph(
                        result.status().roomName() + ": " + result.reason())));
                refresh.run();
                refreshReadiness.run();
            } catch (RuntimeException exception) {
                log.error("Heating Planner thermal model rebuild failed for accountId={}, siteId={}",
                        accountId, site.getId(), exception);
                Notification.show("Thermal model rebuild failed; try again or check the server logs")
                        .addThemeVariants(NotificationVariant.LUMO_ERROR);
            }
        });
        rebuild.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        VerticalLayout content = new VerticalLayout(
                new Paragraph("Confidence describes the learned cooling model. Active floor control requires at least 25%, plus fresh sensors, thermostat state, and a current plan."),
                new Paragraph("Rebuilding uses up to 14 days of retained room measurements with matching weather. Flat and warming readings do not train the cooling model. A qualifying previous model is retained for up to 14 days after its last cooling observation when a rebuild lacks sufficient confidence."),
                summary, grid, rebuild,
                new Paragraph("Rebuilding updates saved models. Use Recalculate plan to apply them to the displayed plan; automatic replanning also uses them on its next run. Save room or sensor changes first."),
                rebuildResults);
        content.setPadding(false);
        content.setWidthFull();
        dialog.add(content);
        dialog.getFooter().add(new Button("Close", event -> dialog.close()));
        refresh.run();
        dialog.open();
    }

    private void showActiveControlIssues(List<String> issues) {
        Dialog dialog = new Dialog();
        dialog.setHeaderTitle("Active control is not ready");
        VerticalLayout content = new VerticalLayout();
        content.setPadding(false);
        issues.forEach(issue -> content.add(new Span("• " + issue)));
        dialog.add(content);
        dialog.getFooter().add(new Button("Close", event -> dialog.close()));
        dialog.open();
    }

    private Grid<RoomOverview> roomOverviewGrid(List<RoomOverview> roomRows, List<DeviceEntity> heatingControllers,
                                                List<DeviceEntity> temperatureSensors,
                                                List<DeviceEntity> floorSensors) {
        Grid<RoomOverview> grid = new Grid<>(RoomOverview.class, false);
        grid.setWidthFull();
        grid.setMinWidth("0");
        grid.addClassName("heating-planner-rooms");
        grid.addComponentColumn(row -> {
            com.vaadin.flow.component.textfield.TextField room = new com.vaadin.flow.component.textfield.TextField();
            room.setValue(row.room());
            room.setWidthFull();
            room.addValueChangeListener(event -> row.setRoom(event.getValue()));
            DesktopFormState.watchChanges(room, grid);
            return room;
        }).setHeader("Room").setWidth("210px").setFlexGrow(0);
        grid.addComponentColumn(row -> {
            ComboBox<HeatingPlannerHeatSourceType> heatSource = new ComboBox<>();
            heatSource.setItems(java.util.Arrays.stream(HeatingPlannerHeatSourceType.values())
                    .filter(type -> type != HeatingPlannerHeatSourceType.HEAT_PUMP_OBSERVED_ONLY)
                    .toList());
            heatSource.setItemLabelGenerator(HeatingPlannerHeatSourceType::label);
            heatSource.setValue(row.heatSource());
            heatSource.setWidthFull();
            heatSource.addValueChangeListener(event -> {
                HeatingPlannerHeatSourceType selected = event.getValue();
                row.setHeatSource(selected);
                if (row.controller() != null) {
                    boolean compatible = selected == HeatingPlannerHeatSourceType.HEAT_PUMP
                            ? row.controller().getDeviceType() == DeviceType.HEAT_PUMP
                            : row.controller().getDeviceType() == DeviceType.THERMOSTAT;
                    if (!compatible) row.setController(null);
                }
                if (selected == HeatingPlannerHeatSourceType.HEAT_PUMP) row.setFloorSensor(null);
                grid.getDataProvider().refreshItem(row);
            });
            DesktopFormState.watchChanges(heatSource, grid);
            return heatSource;
        }).setHeader("Heat source").setWidth("230px").setFlexGrow(0);
        grid.addComponentColumn(row -> {
            Checkbox optimize = new Checkbox();
            optimize.setValue(row.heatPumpPriceOptimizationEnabled());
            optimize.setEnabled(row.heatSource() == HeatingPlannerHeatSourceType.HEAT_PUMP);
            optimize.setTooltipText("Raise the request in cheap periods and lower it in expensive periods.");
            optimize.addValueChangeListener(event -> row.setHeatPumpPriceOptimizationEnabled(event.getValue()));
            DesktopFormState.watchChanges(optimize, grid);
            return optimize;
        }).setHeader("Price shift").setWidth("110px").setFlexGrow(0);
        grid.addComponentColumn(row -> {
            NumberField adjustment = new NumberField();
            adjustment.setValue(row.heatPumpTemperatureAdjustment().doubleValue());
            adjustment.setMin(0);
            adjustment.setMax(5);
            adjustment.setStep(0.5);
            adjustment.setSuffixComponent(new Span("±°C"));
            adjustment.setEnabled(row.heatSource() == HeatingPlannerHeatSourceType.HEAT_PUMP);
            adjustment.setWidthFull();
            adjustment.addValueChangeListener(event -> {
                if (event.getValue() != null) row.setHeatPumpTemperatureAdjustment(BigDecimal.valueOf(event.getValue()));
            });
            DesktopFormState.watchChanges(adjustment, grid);
            return adjustment;
        }).setHeader("HP adjustment").setWidth("200px").setFlexGrow(0);
        grid.addComponentColumn(row -> {
            ComboBox<HeatingPlannerConfigurationService.ComfortScheduleConfiguration> schedule = new ComboBox<>();
            schedule.setItems(comfortSchedules);
            schedule.setItemLabelGenerator(item -> item.name() + " (default "
                    + item.schedule().defaultTarget().stripTrailingZeros().toPlainString() + " °C)");
            schedule.setPlaceholder(i18n.tEnglish("heatingPlanner.comfort.constant"));
            schedule.setClearButtonVisible(true);
            schedule.setWidthFull();
            schedule.setValue(row.comfortSchedule);
            schedule.addValueChangeListener(event -> {
                row.setComfortSchedule(event.getValue());
                grid.getDataProvider().refreshItem(row);
            });
            DesktopFormState.watchChanges(schedule, grid);
            return schedule;
        }).setHeader(i18n.tEnglish("heatingPlanner.comfort.schedule")).setWidth("260px").setFlexGrow(0);
        grid.addComponentColumn(row -> {
            NumberField target = new NumberField();
            target.setValue(row.targetRoomTemperature().doubleValue());
            target.setMin(5);
            target.setMax(35);
            target.setStep(0.25);
            target.setSuffixComponent(new Span("°C"));
            target.setWidthFull();
            target.setEnabled(row.comfortSchedule == null);
            target.setTooltipText(i18n.tEnglish("heatingPlanner.comfort.targetHelp"));
            target.addValueChangeListener(event -> {
                if (event.getValue() != null) {
                    row.setTargetRoomTemperature(BigDecimal.valueOf(event.getValue()));
                }
            });
            DesktopFormState.watchChanges(target, grid);
            return target;
        }).setHeader("Comfort target").setWidth("200px").setFlexGrow(0);
        grid.addComponentColumn(row -> {
            NumberField minimum = new NumberField();
            minimum.setValue(row.minimumRoomTemperature().doubleValue());
            minimum.setMin(5);
            minimum.setMax(35);
            minimum.setStep(0.25);
            minimum.setSuffixComponent(new Span("°C"));
            minimum.setWidthFull();
            minimum.addValueChangeListener(event -> {
                if (event.getValue() != null) {
                    row.setMinimumRoomTemperature(BigDecimal.valueOf(event.getValue()));
                }
            });
            DesktopFormState.watchChanges(minimum, grid);
            return minimum;
        }).setHeader("Comfort minimum").setWidth("200px").setFlexGrow(0);
        grid.addComponentColumn(row -> {
            NumberField field = roomTemperatureField(row.maximumPreheatFloorTemperature(), 5, 40,
                    row::setMaximumPreheatFloorTemperature);
            field.setEnabled(row.heatSource() == HeatingPlannerHeatSourceType.FLOOR_HEATING);
            DesktopFormState.watchChanges(field, grid);
            return field;
        }).setHeader("Floor preheat max").setWidth("200px").setFlexGrow(0);
        grid.addComponentColumn(row -> {
            ComboBox<DeviceEntity> controller = new ComboBox<>();
            controller.setItems(heatingControllers.stream()
                    .filter(device -> row.heatSource() == HeatingPlannerHeatSourceType.HEAT_PUMP
                            ? device.getDeviceType() == DeviceType.HEAT_PUMP
                            : device.getDeviceType() == DeviceType.THERMOSTAT)
                    .toList());
            controller.setItemLabelGenerator(this::deviceLabel);
            controller.setValue(row.controller());
            controller.setPlaceholder("No controller");
            controller.setClearButtonVisible(true);
            controller.setWidthFull();
            controller.addValueChangeListener(event -> row.setController(event.getValue()));
            DesktopFormState.watchChanges(controller, grid);
            return controller;
        }).setHeader("Controlling device").setWidth("280px").setFlexGrow(0);
        grid.addComponentColumn(row -> {
            ComboBox<DeviceEntity> sensor = new ComboBox<>();
            sensor.setItems(temperatureSensors);
            sensor.setItemLabelGenerator(this::deviceLabel);
            sensor.setValue(row.roomSensor());
            sensor.setPlaceholder("No room sensor");
            sensor.setClearButtonVisible(true);
            sensor.setWidthFull();
            sensor.addValueChangeListener(event -> row.setRoomSensor(event.getValue()));
            DesktopFormState.watchChanges(sensor, grid);
            return sensor;
        }).setHeader("Room sensor").setWidth("280px").setFlexGrow(0);
        grid.addComponentColumn(row -> {
            ComboBox<DeviceEntity> sensor = new ComboBox<>();
            sensor.setItems(floorSensors);
            sensor.setItemLabelGenerator(this::deviceLabel);
            sensor.setValue(row.floorSensor());
            sensor.setPlaceholder("Required for preheating");
            if (row.heatSource() == HeatingPlannerHeatSourceType.HEAT_PUMP) {
                sensor.setPlaceholder("Not used for heat pumps");
                sensor.setEnabled(false);
            }
            sensor.setClearButtonVisible(true);
            sensor.setWidthFull();
            sensor.addValueChangeListener(event -> row.setFloorSensor(event.getValue()));
            DesktopFormState.watchChanges(sensor, grid);
            return sensor;
        }).setHeader("Floor sensor").setWidth("280px").setFlexGrow(0);
        grid.addComponentColumn(row -> {
            Button delete = new Button(VaadinIcon.TRASH.create(), event -> {
                roomRows.remove(row);
                DesktopFormState.markDirty(grid);
                grid.getDataProvider().refreshAll();
            });
            delete.addThemeVariants(ButtonVariant.LUMO_ERROR, ButtonVariant.LUMO_PRIMARY);
            delete.getElement().setAttribute("aria-label", "Delete room");
            return delete;
        }).setHeader("").setWidth("70px").setFlexGrow(0);
        grid.addThemeVariants(GridVariant.LUMO_ROW_STRIPES, GridVariant.LUMO_WRAP_CELL_CONTENT);
        grid.setAllRowsVisible(true);
        grid.setItems(roomRows);
        return grid;
    }

    private NumberField roomTemperatureField(BigDecimal value, double min, double max,
                                             java.util.function.Consumer<BigDecimal> valueConsumer) {
        NumberField field = new NumberField();
        field.setValue(value.doubleValue());
        field.setMin(min);
        field.setMax(max);
        field.setStep(0.25);
        field.setSuffixComponent(new Span("°C"));
        field.setWidthFull();
        field.addValueChangeListener(event -> {
            if (event.getValue() != null) {
                valueConsumer.accept(BigDecimal.valueOf(event.getValue()));
            }
        });
        return field;
    }

    private VerticalLayout dayContent(List<RoomPlan> roomPlans, LocalDate date, boolean today,
                                      boolean heatPumpControlEnabled, MarketSeries marketSeries,
                                      Map<String, List<HeatingPlanSimulationService.SimulationPoint>> chartHistory,
                                      ZoneId zone, Instant calculatedAt) {
        VerticalLayout content = new VerticalLayout();
        content.setPadding(false);
        List<RoomDayPlan> plans = roomPlans.stream()
                .filter(plan -> plan.result() != null)
                .map(plan -> new RoomDayPlan(plan, plan.result().points().stream()
                        .filter(point -> point.time().atZone(zone).toLocalDate().equals(date))
                        .toList()))
                .filter(plan -> !plan.points().isEmpty())
                .toList();
        List<RoomPlan> invalidPlans = roomPlans.stream()
                .filter(plan -> plan.result() == null)
                .toList();
        invalidPlans.forEach(plan -> content.add(new Paragraph(plan.room() + ": " + plan.planError())));
        if (plans.isEmpty()) {
            content.add(new Paragraph(invalidPlans.isEmpty() ? "Plan unavailable." : "Fix room settings and recalculate."));
            return content;
        }
        ComboBox<RoomDayPlan> roomFilter = new ComboBox<>("Room plan");
        roomFilter.setItems(plans);
        roomFilter.setItemLabelGenerator(plan -> plan.roomPlan().room());
        roomFilter.setValue(plans.getFirst());
        roomFilter.setWidthFull();
        VerticalLayout selectedRoomPlan = new VerticalLayout();
        selectedRoomPlan.setPadding(false);
        selectedRoomPlan.setWidthFull();
        Runnable renderSelectedRoom = () -> {
            selectedRoomPlan.removeAll();
            RoomDayPlan selected = roomFilter.getValue();
            if (selected != null) {
                selectedRoomPlan.add(new HeatingPlanChart(marketSeries.points(), selected.points(),
                                chartHistory.getOrDefault(selected.roomPlan().room(), List.of()), date, zone,
                                i18n.tEnglish("heatingPlanner.chart.now"), calculatedAt));
                if (today) {
                    selectedRoomPlan.add(new Paragraph("The chart covers the whole local day. Earlier temperatures and "
                            + "setpoints are saved predictions, not measurements; gaps mean no saved prediction is available. "
                            + "The current and future periods use the latest calculation. The current-time line updates every minute."));
                }
                selectedRoomPlan.add(plannedActions(selected.points(), selected.roomPlan().result(), zone));
            }
        };
        roomFilter.addValueChangeListener(event -> renderSelectedRoom.run());
        renderSelectedRoom.run();
        content.add(roomFilter, selectedRoomPlan);
        if (today) {
            content.add(currentCommandPreview(roomPlans, heatPumpControlEnabled), woodBurningPreview(roomPlans));
        }
        return content;
    }

    private VerticalLayout plannedActions(List<HeatingPlanSimulationService.SimulationPoint> points,
                                          HeatingPlanSimulationService.SimulationResult result, ZoneId zone) {
        VerticalLayout section = new VerticalLayout();
        section.setPadding(false);
        Grid<PlanAction> actions = new Grid<>(PlanAction.class, false);
        actions.addColumn(PlanAction::time)
                .setHeader("Time")
                .setWidth("90px")
                .setFlexGrow(0);
        actions.addComponentColumn(action -> wrappingCell(action.action()))
                .setHeader("Plan")
                .setFlexGrow(2);
        actions.addComponentColumn(action -> wrappingCell(action.reason()))
                .setHeader("Why")
                .setFlexGrow(3);
        actions.addThemeVariants(GridVariant.LUMO_ROW_STRIPES, GridVariant.LUMO_WRAP_CELL_CONTENT);
        actions.setAllRowsVisible(true);
        actions.setItems(actions(points, result.woodStoveRecommendation(), zone));
        section.add(new H3("Planned actions"), actions);
        return section;
    }

    private VerticalLayout currentCommandPreview(List<RoomPlan> roomPlans, boolean heatPumpControlEnabled) {
        VerticalLayout section = new VerticalLayout();
        section.setPadding(false);
        Grid<CurrentCommandPreview> grid = new Grid<>(CurrentCommandPreview.class, false);
        grid.addColumn(CurrentCommandPreview::room).setHeader("Room").setFlexGrow(1);
        grid.addComponentColumn(row -> wrappingCell(row.thermostat())).setHeader("Controller").setFlexGrow(2);
        grid.addColumn(CurrentCommandPreview::command).setHeader("Would command now").setFlexGrow(1);
        grid.addComponentColumn(row -> wrappingCell(row.reason())).setHeader("Why").setFlexGrow(3);
        grid.addThemeVariants(GridVariant.LUMO_ROW_STRIPES, GridVariant.LUMO_WRAP_CELL_CONTENT);
        Instant now = Instant.now();
        List<CurrentCommandPreview> previews = roomPlans.stream()
                .map(plan -> currentCommand(plan, now, heatPumpControlEnabled))
                .toList();
        grid.setItems(previews);
        grid.setAllRowsVisible(true);
        Span warning = new Span("Floor commands require Active thermostat control. Heat-pump commands require the site's Control heat pumps switch. Expired or disabled planner control leaves existing controls as fallback.");
        warning.getElement().getThemeList().addAll(List.of("badge", "warning"));
        section.add(new H3("Current planned heating setpoints"), warning, grid);
        return section;
    }

    private CurrentCommandPreview currentCommand(RoomPlan plan, Instant now, boolean heatPumpControlEnabled) {
        if (plan.result() == null) {
            return new CurrentCommandPreview(plan.room(), deviceLabel(plan.controller()), "No command", plan.planError());
        }
        if (plan.sourceType() != HeatingPlannerHeatSourceType.FLOOR_HEATING
                && plan.sourceType() != HeatingPlannerHeatSourceType.HEAT_PUMP) {
            return new CurrentCommandPreview(plan.room(), deviceLabel(plan.controller()), "No command",
                    "The configured heat source is observed only.");
        }
        if (plan.controller() == null) {
            return new CurrentCommandPreview(plan.room(), "Not configured", "No command",
                    "No controlling thermostat is selected for this room.");
        }
        HeatingPlanSimulationService.SimulationPoint point = currentPoint(plan.result(), now);
        if (point == null) {
            return new CurrentCommandPreview(plan.room(), deviceLabel(plan.controller()), "No command", "No plan point is available.");
        }
        if (!plan.result().plannerActive()
                || point.mode() == HeatingPlanSimulationService.OperatingMode.INACTIVE) {
            return new CurrentCommandPreview(plan.room(), deviceLabel(plan.controller()), "No command", point.reason());
        }
        if (plan.sourceType() == HeatingPlannerHeatSourceType.HEAT_PUMP) {
            var decision = heatPumpDecision(plan, point);
            BigDecimal setpoint = decision.setpoint();
            if (awayPlan(plan)) {
                return new CurrentCommandPreview(plan.room(), deviceLabel(plan.controller()), "Observed only", decision.reason());
            }
            if (!heatPumpControlEnabled) {
                return new CurrentCommandPreview(plan.room(), deviceLabel(plan.controller()), "Observed only",
                        "The site's Control heat pumps switch is off. Planned request would be " + setpoint + " °C.");
            }
            if (!plan.roomMeasurement().fresh()) {
                return new CurrentCommandPreview(plan.room(), deviceLabel(plan.controller()), "No command",
                        "Room measurement is missing or stale; heat-pump control is suppressed.");
            }
            return new CurrentCommandPreview(plan.room(), deviceLabel(plan.controller()),
                    setpoint + " °C", decision.reason());
        }
        return new CurrentCommandPreview(plan.room(), deviceLabel(plan.controller()),
                point.floorSetpoint() + " °C", point.reason());
    }

    private HeatingPlanSimulationService.SimulationPoint currentPoint(HeatingPlanSimulationService.SimulationResult result,
                                                                      Instant now) {
        if (result == null) {
            return null;
        }
        return result.points().stream()
                .filter(candidate -> !candidate.time().isAfter(now))
                .reduce((left, right) -> right)
                .orElseGet(() -> result.points().stream().findFirst().orElse(null));
    }

    private VerticalLayout woodBurningPreview(List<RoomPlan> roomPlans) {
        VerticalLayout section = new VerticalLayout();
        section.setPadding(false);
        HeatingPlanSimulationService.WoodStoveRecommendation wood = roomPlans.stream()
                .map(RoomPlan::result)
                .map(HeatingPlanSimulationService.SimulationResult::woodStoveRecommendation)
                .filter(java.util.Objects::nonNull)
                .min(Comparator.comparing(HeatingPlanSimulationService.WoodStoveRecommendation::notifyAt))
                .orElse(null);
        H3 heading = new H3("Simulated wood-burning call");
        if (wood == null) {
            section.add(heading, new Paragraph("No wood-burning call is required by the current plan. The stove must be loaded, the weather gate and expensive-period conditions must match, and the call time must be inside the availability window."));
        } else {
            section.add(heading,
                    new Span("Would call at: " + formatInstant(wood.notifyAt())),
                    new Span("Light: " + wood.loadName() + " (" + wood.woodAmount() + " kg)"),
                    new Span("Useful heat expected: " + formatInstant(wood.releaseStartsAt()) + " – " + formatInstant(wood.releaseEndsAt())),
                    new Span("Reason: " + wood.reason()),
                    new Span("A push notification will be sent at the call time if Heating Planner remains enabled, the stove is still marked loaded, and the time is inside your availability window."));
        }
        return section;
    }

    private Span wrappingCell(String text) {
        Span cell = new Span(text);
        cell.setWidthFull();
        cell.getStyle()
                .set("white-space", "normal")
                .set("overflow-wrap", "anywhere")
                .set("line-height", "1.35");
        return cell;
    }

    private List<PlanAction> actions(List<HeatingPlanSimulationService.SimulationPoint> points,
                                     HeatingPlanSimulationService.WoodStoveRecommendation wood, ZoneId zone) {
        List<PlanAction> actions = new ArrayList<>();
        HeatingPlanSimulationService.OperatingMode previous = null;
        for (var point : points) {
            if (point.mode() != previous) {
                actions.add(new PlanAction(TIME.format(point.time().atZone(zone)),
                        switch (point.mode()) {
                            case PREHEAT -> "Preheat floor to " + point.floorSetpoint() + " °C";
                            case DISCHARGE -> "Use stored heat; floor setpoint " + point.floorSetpoint() + " °C";
                            case COMFORT_RECOVERY -> "Protect room comfort";
                            case NORMAL -> "Maintain normal floor temperature";
                            case INACTIVE -> "Heating optimization inactive";
                        }, point.reason()));
                previous = point.mode();
            }
        }
        if (wood != null && wood.notifyAt().atZone(zone).toLocalDate()
                .equals(points.getFirst().time().atZone(zone).toLocalDate())) {
            actions.add(new PlanAction(TIME.format(wood.notifyAt().atZone(zone)),
                    "Push notification: light " + wood.loadName() + " (" + wood.woodAmount() + " kg)", wood.reason()));
        }
        actions.sort((left, right) -> left.time().compareTo(right.time()));
        return actions;
    }

    private VerticalLayout evidenceContent(List<RoomPlan> roomPlans, SiteEntity site,
                                           List<SiteWeatherEntity> forecast, MarketSeries marketSeries,
                                           PlanEvidenceInputs inputs, boolean heatPumpControlEnabled) {
        VerticalLayout evidence = new VerticalLayout();
        evidence.setPadding(false);
        evidence.setSpacing(true);
        evidence.setWidthFull();
        String siteText = site == null ? "not selected" : site.getName() + " (" + site.getTimezone() + ")";
        String weatherText = site == null ? "no site selected"
                : hasWeatherPlace(site) ? forecastSummary(forecast)
                : "site has no weather place configured; simulation uses the explicit fallback of 0 °C outdoor temperature and 0 m/s wind";
        evidence.add(
                evidenceSection("Overview", evidenceGrid(
                        new EvidenceValue("Generated", DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
                                .withZone(zoneForSite(site)).format(inputs.calculatedAt())),
                        new EvidenceValue("Simulation", "Starts with the latest sensor inputs in the current price period; "
                                + "later temperatures are predictions. Fully elapsed periods are excluded."),
                        new EvidenceValue("Planner status", plannerStatusText(roomPlans)),
                        new EvidenceValue("Site", siteText),
                        new EvidenceValue("Weather", weatherText)
                )),
                evidenceSection("Prices and gates", evidenceGrid(
                        new EvidenceValue("Site operation state", switch (siteOperationStateFor(site)) {
                            case AWAY -> "AWAY — comfort minimums apply across all periods";
                            case POWER_SAVE -> "POWER SAVE — all periods are treated as expensive for decisions; displayed prices remain actual";
                            case NORMAL -> "NORMAL — decisions use actual combined prices";
                        }),
                        new EvidenceValue("Market prices", marketSeries.description()),
                        new EvidenceValue("Cheap limit", "≤ " + priceDisplay(inputs.cheapPriceThreshold())
                                + " c/kWh combined, percentile " + percentileDisplay(inputs.cheapPricePercentile())
                                + ", configured max " + priceDisplay(inputs.configuredCheapPriceThreshold())),
                        new EvidenceValue("Expensive limit", "≥ " + priceDisplay(inputs.expensivePriceThreshold())
                                + " c/kWh combined, percentile " + percentileDisplay(inputs.expensivePricePercentile())
                                + ", configured min " + priceDisplay(inputs.configuredExpensivePriceThreshold())),
                        new EvidenceValue("Price sample", marketSeries.points().size()
                                + " today-and-tomorrow combined-price points; current and future periods are simulated in 15 min steps"),
                        new EvidenceValue("No-preheat window", inputs.noPreheatWindowEnabled()
                                ? timeOrDefault(inputs.noPreheatFrom(), LocalTime.of(22, 0))
                                + "–" + timeOrDefault(inputs.noPreheatTo(), LocalTime.of(5, 0))
                                + " blocks price-driven floor preheating"
                                : "off"),
                        new EvidenceValue("Planner active below", decimalDisplay(inputs.plannerWeatherThreshold()) + " °C"),
                        new EvidenceValue("Planner gate", plannerGateText(marketSeries.points(),
                                inputs.plannerWeatherThreshold())),
                        new EvidenceValue("Recommend wood below", decimalDisplay(inputs.woodWeatherThreshold()) + " °C")
                )),
                evidenceSection("Latest Sensors", sensorEvidenceGrid(roomPlans)),
                evidenceSection("Room Limits", roomLimitEvidenceGrid(roomPlans)),
                evidenceSection("Heat Pumps", heatPumpEvidence(roomPlans, heatPumpControlEnabled)),
                evidenceSection("Wood Stove", evidenceGrid(
                        new EvidenceValue("State", inputs.stoveLoaded() ? "loaded and ready" : "not loaded"),
                        new EvidenceValue("Availability", timeOrDefault(inputs.availableFrom(), LocalTime.of(6, 0))
                                + "–" + timeOrDefault(inputs.availableTo(), LocalTime.of(22, 0))),
                        new EvidenceValue("Load", decimalDisplay(inputs.woodAmount()) + " kg"),
                        new EvidenceValue("Useful heat starts after", durationDisplay(inputs.releaseDelayHours())),
                        new EvidenceValue("Release duration", durationDisplay(inputs.releaseDurationHours())),
                        new EvidenceValue("Initial room-heating rate", "0.35 °C/h")
                )),
                evidenceSection("Thermal Models", modelEvidenceGrid(roomPlans))
        );
        return evidence;
    }

    private VerticalLayout evidenceSection(String title, Component content) {
        VerticalLayout section = new VerticalLayout();
        section.setPadding(false);
        section.setSpacing(false);
        section.setWidthFull();
        section.getStyle()
                .set("border-top", "1px solid var(--lumo-contrast-10pct)")
                .set("padding-top", "var(--lumo-space-m)");
        H3 heading = new H3(title);
        heading.getStyle()
                .set("font-size", "var(--lumo-font-size-m)")
                .set("margin", "0 0 var(--lumo-space-s) 0");
        section.add(heading, content);
        return section;
    }

    private FormLayout evidenceGrid(EvidenceValue... values) {
        FormLayout grid = new FormLayout();
        grid.setWidthFull();
        grid.setResponsiveSteps(new FormLayout.ResponsiveStep("0", 1),
                new FormLayout.ResponsiveStep("650px", 2),
                new FormLayout.ResponsiveStep("1000px", 3));
        for (EvidenceValue value : values) {
            grid.add(evidenceValue(value.label(), value.value()));
        }
        return grid;
    }

    private VerticalLayout evidenceValue(String label, String value) {
        VerticalLayout item = new VerticalLayout();
        item.setPadding(false);
        item.setSpacing(false);
        item.setWidthFull();
        Span labelText = new Span(label);
        labelText.getStyle()
                .set("font-size", "var(--lumo-font-size-xs)")
                .set("color", "var(--lumo-secondary-text-color)")
                .set("font-weight", "600");
        Span valueText = wrappingCell(value);
        valueText.getStyle().set("font-weight", "500");
        item.add(labelText, valueText);
        return item;
    }

    private Grid<RoomSensorEvidenceRow> sensorEvidenceGrid(List<RoomPlan> roomPlans) {
        Grid<RoomSensorEvidenceRow> grid = new Grid<>(RoomSensorEvidenceRow.class, false);
        grid.setWidthFull();
        grid.addColumn(RoomSensorEvidenceRow::room).setHeader("Room").setFlexGrow(1);
        grid.addComponentColumn(row -> wrappingCell(row.roomTemperature())).setHeader("Room temperature").setFlexGrow(2);
        grid.addComponentColumn(row -> wrappingCell(row.floorTemperature())).setHeader("Floor temperature").setFlexGrow(2);
        grid.addThemeVariants(GridVariant.LUMO_ROW_STRIPES, GridVariant.LUMO_WRAP_CELL_CONTENT);
        grid.setAllRowsVisible(true);
        grid.setItems(roomPlans.stream()
                .map(plan -> new RoomSensorEvidenceRow(plan.room(),
                        measurementText(plan.roomMeasurement(), plan.initialRoomTemperature()),
                        plan.sourceType() == HeatingPlannerHeatSourceType.HEAT_PUMP
                                ? "not used for heat-pump control"
                                : measurementText(plan.floorMeasurement(), plan.initialFloorTemperature())))
                .toList());
        return grid;
    }

    private Grid<RoomLimitEvidenceRow> roomLimitEvidenceGrid(List<RoomPlan> roomPlans) {
        Grid<RoomLimitEvidenceRow> grid = new Grid<>(RoomLimitEvidenceRow.class, false);
        grid.setWidthFull();
        grid.addColumn(RoomLimitEvidenceRow::room).setHeader("Room").setFlexGrow(1);
        grid.addComponentColumn(row -> wrappingCell(row.comfort())).setHeader("Comfort").setFlexGrow(2);
        grid.addComponentColumn(row -> wrappingCell(row.floor())).setHeader("Floor").setFlexGrow(3);
        grid.addThemeVariants(GridVariant.LUMO_ROW_STRIPES, GridVariant.LUMO_WRAP_CELL_CONTENT);
        grid.setAllRowsVisible(true);
        grid.setItems(roomPlans.stream()
                .map(plan -> new RoomLimitEvidenceRow(plan.room(),
                        comfortDescription(plan) + ", configured minimum "
                                + plan.minimumRoomTemperature() + " °C, simulation maximum "
                                + comfortMaximumDescription(plan),
                        plan.sourceType() == HeatingPlannerHeatSourceType.HEAT_PUMP
                                ? "not applicable to heat-pump control"
                                : "normal " + normalFloorTarget(plan) + " °C, preheat max "
                                + plan.maximumPreheatFloorTemperature() + " °C, absolute max "
                                + plan.absoluteMaximumFloorTemperature() + " °C, discharge "
                                + dischargeFloorTarget(plan) + " °C"))
                .toList());
        return grid;
    }

    private VerticalLayout heatPumpEvidence(List<RoomPlan> roomPlans, boolean heatPumpControlEnabled) {
        VerticalLayout content = new VerticalLayout();
        content.setPadding(false);
        content.setSpacing(false);
        content.setWidthFull();
        boolean controlling = heatPumpControlEnabled && roomPlans.stream().noneMatch(this::awayPlan);
        Span master = new Span("Site mode: " + (controlling
                ? "CONTROLLED — eligible heat pumps may receive planned setpoints"
                : "OBSERVED ONLY — no Heating Planner heat-pump commands are sent"));
        master.getElement().getThemeList().add(controlling ? "badge success" : "badge contrast");
        Grid<HeatPumpEvidenceRow> grid = new Grid<>(HeatPumpEvidenceRow.class, false);
        grid.setWidthFull();
        grid.addColumn(HeatPumpEvidenceRow::room).setHeader("Room").setFlexGrow(1);
        grid.addComponentColumn(row -> wrappingCell(row.controller())).setHeader("Controller").setFlexGrow(2);
        grid.addComponentColumn(row -> wrappingCell(row.roomSensor())).setHeader("Room sensor input").setFlexGrow(2);
        grid.addComponentColumn(row -> wrappingCell(row.predictedRoomTemperature()))
                .setHeader("Predicted room temperature").setFlexGrow(2);
        grid.addComponentColumn(row -> wrappingCell(row.strategy())).setHeader("Setpoint strategy").setFlexGrow(3);
        grid.addComponentColumn(row -> wrappingCell(row.currentRequest())).setHeader("Current planned request").setFlexGrow(2);
        grid.addThemeVariants(GridVariant.LUMO_ROW_STRIPES, GridVariant.LUMO_WRAP_CELL_CONTENT);
        grid.setAllRowsVisible(true);
        Instant now = Instant.now();
        List<HeatPumpEvidenceRow> rows = roomPlans.stream()
                .filter(plan -> plan.sourceType() == HeatingPlannerHeatSourceType.HEAT_PUMP)
                .map(plan -> {
                    HeatingPlanSimulationService.SimulationPoint point = currentPoint(plan.result(), now);
                    var decision = heatPumpDecision(plan, point);
                    BigDecimal request = decision.setpoint();
                    String strategy = comfortDescription(plan) + ", minimum "
                            + plan.minimumRoomTemperature() + " °C, adjustment ±"
                            + plan.heatPumpTemperatureAdjustment() + " °C; price shifting "
                            + (plan.heatPumpPriceOptimizationEnabled()
                            ? "enabled (raise when cheap, lower when expensive)" : "disabled");
                    String currentRequest = request == null ? "none — " + decision.reason()
                            : request + " °C requested setpoint — " + decision.reason();
                    return new HeatPumpEvidenceRow(plan.room(),
                            plan.controller() == null ? "not configured" : deviceLabel(plan.controller()),
                            measurementText(plan.roomMeasurement(), plan.initialRoomTemperature()),
                            point == null ? "unavailable" : point.roomTemperature() + " °C after this 15 min step",
                            strategy, currentRequest);
                }).toList();
        grid.setItems(rows);
        if (rows.isEmpty()) content.add(master, new Span("No heat-pump rooms are configured."));
        else content.add(master, grid);
        return content;
    }

    private Grid<RoomModelEvidenceRow> modelEvidenceGrid(List<RoomPlan> roomPlans) {
        Grid<RoomModelEvidenceRow> grid = new Grid<>(RoomModelEvidenceRow.class, false);
        grid.setWidthFull();
        grid.addColumn(RoomModelEvidenceRow::room).setHeader("Room").setFlexGrow(1);
        grid.addComponentColumn(row -> wrappingCell(row.model())).setHeader("Model").setFlexGrow(4);
        grid.addThemeVariants(GridVariant.LUMO_ROW_STRIPES, GridVariant.LUMO_WRAP_CELL_CONTENT);
        grid.setAllRowsVisible(true);
        grid.setItems(roomPlans.stream()
                .map(plan -> new RoomModelEvidenceRow(plan.room(), plan.modelEvidence()))
                .toList());
        return grid;
    }

    private Details roomCalculationBreakdown(List<RoomPlan> roomPlans) {
        VerticalLayout content = new VerticalLayout();
        content.setPadding(false);
        content.setWidthFull();
        content.add(new Span("The comfort minimum is configured separately for each room. "
                + "The simulation comfort maximum is target + 2.5 °C. "
                + "With a comfort schedule, normal and discharge floor setpoints follow target changes, capped by the preheat maximum; the floor values shown are the defaults. "
                + "Decisions use simulated temperatures seeded from the sensor inputs shown below."));

        Grid<RoomCalculationRow> grid = new Grid<>(RoomCalculationRow.class, false);
        grid.setWidthFull();
        grid.addColumn(RoomCalculationRow::room).setHeader("Room").setFlexGrow(1);
        grid.addComponentColumn(row -> wrappingCell(row.startingState())).setHeader("Starting state").setFlexGrow(2);
        grid.addComponentColumn(row -> wrappingCell(row.limits())).setHeader("Setpoints and limits").setFlexGrow(2);
        grid.addComponentColumn(row -> wrappingCell(row.currentDecision())).setHeader("Current decision").setFlexGrow(2);
        grid.addComponentColumn(row -> wrappingCell(row.reason())).setHeader("Why").setFlexGrow(3);
        grid.addThemeVariants(GridVariant.LUMO_ROW_STRIPES, GridVariant.LUMO_WRAP_CELL_CONTENT);
        grid.setAllRowsVisible(true);
        grid.setItems(roomPlans.stream().map(this::roomCalculationRow).toList());
        content.add(grid);

        Details details = new Details("Per-room calculation breakdown", content);
        details.setWidthFull();
        details.setOpened(false);
        return details;
    }

    private RoomCalculationRow roomCalculationRow(RoomPlan plan) {
        String startingState = "room " + measurementText(plan.roomMeasurement(), plan.initialRoomTemperature())
                + (plan.sourceType() == HeatingPlannerHeatSourceType.HEAT_PUMP ? ""
                : "; floor " + measurementText(plan.floorMeasurement(), plan.initialFloorTemperature()));
        String limits = comfortDescription(plan) + ", configured minimum "
                + plan.minimumRoomTemperature() + " °C, simulation maximum "
                + comfortMaximumDescription(plan);
        if (plan.sourceType() == HeatingPlannerHeatSourceType.HEAT_PUMP) {
            limits += "; heat-pump adjustment ±" + plan.heatPumpTemperatureAdjustment() + " °C";
        } else {
            limits += "; normal floor " + normalFloorTarget(plan) + " °C, preheat max "
                    + plan.maximumPreheatFloorTemperature() + " °C, absolute max "
                    + plan.absoluteMaximumFloorTemperature() + " °C, discharge "
                    + dischargeFloorTarget(plan) + " °C";
        }
        if (plan.result() == null) {
            return new RoomCalculationRow(plan.room(), startingState, limits, "No plan point", plan.planError());
        }
        HeatingPlanSimulationService.SimulationPoint point = currentPoint(plan.result(), Instant.now());
        if (point == null) {
            return new RoomCalculationRow(plan.room(), startingState, limits, "No plan point", "No plan point is available.");
        }
        if (plan.sourceType() == HeatingPlannerHeatSourceType.HEAT_PUMP) {
            var decision = heatPumpDecision(plan, point);
            return new RoomCalculationRow(plan.room(), startingState, limits,
                    decision.setpoint() == null ? "No planned request" : "Requested heat-pump setpoint "
                    + decision.setpoint() + " °C", decision.reason());
        }
        String decision = point.mode() + ": floor setpoint " + point.floorSetpoint() + " °C, heating "
                + (point.heating() ? "on" : "off");
        return new RoomCalculationRow(plan.room(), startingState, limits, decision, point.reason());
    }

    private String plannerStatusText(List<RoomPlan> roomPlans) {
        List<HeatingPlanSimulationService.SimulationResult> results = roomPlans.stream()
                .map(RoomPlan::result)
                .filter(java.util.Objects::nonNull)
                .toList();
        if (results.isEmpty()) {
            return "unavailable — " + roomPlans.stream()
                    .map(RoomPlan::planError)
                    .filter(java.util.Objects::nonNull)
                    .findFirst()
                    .orElse("no valid room plan");
        }
        long activeCount = results.stream().filter(HeatingPlanSimulationService.SimulationResult::plannerActive).count();
        String reason = results.stream()
                .map(HeatingPlanSimulationService.SimulationResult::plannerStatusReason)
                .filter(java.util.Objects::nonNull)
                .findFirst()
                .orElse("no planner status reason");
        if (activeCount == results.size()) {
            return "active — " + reason;
        }
        if (activeCount == 0) {
            return "inactive — " + reason + "; existing heating controls keep priority";
        }
        return "partially active — " + activeCount + " of " + results.size()
                + " room plans pass the planner activation gate";
    }

    private String plannerGateText(List<HeatingPlanSimulationService.MarketPoint> market,
                                   Double plannerWeatherThreshold) {
        if (market == null || market.isEmpty()) {
            return "inactive — no forecast points are available for the today-and-tomorrow horizon";
        }
        BigDecimal threshold = BigDecimal.valueOf(plannerWeatherThreshold == null ? 5.0 : plannerWeatherThreshold);
        BigDecimal coldest = market.stream()
                .map(HeatingPlanSimulationService.MarketPoint::outdoorTemperature)
                .filter(java.util.Objects::nonNull)
                .min(BigDecimal::compareTo)
                .orElse(null);
        if (coldest == null) {
            return "inactive — no outdoor-temperature forecast value is available";
        }
        if (coldest.compareTo(threshold) < 0) {
            return "active — coldest forecast " + decimalDisplay(coldest.doubleValue())
                    + " °C is below " + decimalDisplay(threshold.doubleValue()) + " °C";
        }
        return "inactive — coldest forecast " + decimalDisplay(coldest.doubleValue())
                + " °C is not below " + decimalDisplay(threshold.doubleValue())
                + " °C, so existing heating controls keep priority";
    }

    private void refreshPlannerWeatherGateStatus(Span status, List<HeatingPlanSimulationService.MarketPoint> market,
                                                 Double plannerWeatherThreshold) {
        status.getElement().getThemeList().clear();
        status.getStyle()
                .set("display", "inline-block")
                .set("white-space", "normal")
                .set("overflow-wrap", "anywhere");
        if (market == null || market.isEmpty()) {
            status.setText("WEATHER GATE OFF — no today-and-tomorrow forecast points are available.");
            status.getElement().getThemeList().addAll(List.of("badge", "warning"));
            return;
        }
        BigDecimal threshold = BigDecimal.valueOf(plannerWeatherThreshold == null ? 5.0 : plannerWeatherThreshold);
        BigDecimal coldest = market.stream()
                .map(HeatingPlanSimulationService.MarketPoint::outdoorTemperature)
                .filter(java.util.Objects::nonNull)
                .min(BigDecimal::compareTo)
                .orElse(null);
        if (coldest == null) {
            status.setText("WEATHER GATE OFF — no outdoor-temperature forecast value is available.");
            status.getElement().getThemeList().addAll(List.of("badge", "warning"));
            return;
        }
        if (coldest.compareTo(threshold) < 0) {
            status.setText("WEATHER GATE ACTIVE — forecast " + decimalDisplay(coldest.doubleValue())
                    + " °C is below configured " + decimalDisplay(threshold.doubleValue()) + " °C.");
            status.getElement().getThemeList().addAll(List.of("badge", "success"));
            return;
        }
        status.setText("WEATHER GATE OFF — forecast " + decimalDisplay(coldest.doubleValue())
                + " °C is not below configured " + decimalDisplay(threshold.doubleValue()) + " °C.");
        status.getElement().getThemeList().addAll(List.of("badge", "warning"));
    }

    private HeatingPlanSimulationService.SimulationResult simulatePlan(
            HeatingPlanSimulationService.WoodStoveRecommendation recordedBurn,
            HeatingPlanSimulationService.SimulationRequest request, Instant calculationTime) {
        return recordedBurn == null ? simulationService.simulate(request, calculationTime)
                : simulationService.simulate(request, calculationTime, recordedBurn);
    }

    private SiteOperationState siteOperationStateFor(SiteEntity site) {
        return site == null || site.getOperationState() == null
                ? SiteOperationState.NORMAL : site.getOperationState();
    }

    private void refreshSiteOperationStateStatus(Span status, SiteEntity site) {
        status.getElement().getThemeList().clear();
        status.getStyle().set("display", "inline-block").set("white-space", "normal");
        if (site == null) {
            status.setText("Select a site to check its operation state.");
            status.getElement().getThemeList().addAll(List.of("badge", "warning"));
        } else if (siteOperationStateFor(site) == SiteOperationState.AWAY) {
            status.setText("AWAY — each room targets its comfort minimum. Preheating and new stove advice are paused. "
                    + "The weather gate and sensor checks can put thermostats on fallback.");
            status.getElement().getThemeList().addAll(List.of("badge", "warning"));
        } else if (siteOperationStateFor(site) == SiteOperationState.POWER_SAVE) {
            status.setText("POWER SAVE — electricity is treated as expensive for planning. Comfort and safety limits still apply.");
            status.getElement().getThemeList().addAll(List.of("badge", "warning"));
        } else {
            status.setText("NORMAL — standard price-based planning is active when the weather gate allows it.");
            status.getElement().getThemeList().addAll(List.of("badge", "success"));
        }
    }

    private HeatingPlanSimulationService.SimulationRequest simulationRequest(boolean stoveLoaded, LocalTime availableFrom,
                                                                             LocalTime availableTo, Double woodAmount,
                                                                             Double releaseDelayHours,
                                                                             Double releaseDurationHours,
                                                                             Double plannerWeatherThreshold,
                                                                             Double woodWeatherThreshold,
                                                                             BigDecimal initialFloorTemperature,
                                                                             BigDecimal initialRoomTemperature,
                                                                             BigDecimal targetRoomTemperature,
                                                                             BigDecimal minimumRoomTemperature,
                                                                             BigDecimal normalFloorTemperature,
                                                                             BigDecimal maximumPreheatFloorTemperature,
                                                                             BigDecimal absoluteMaximumFloorTemperature,
                                                                             BigDecimal dischargeFloorSetpoint,
                                                                             List<HeatingPlanSimulationService.MarketPoint> market,
                                                                             HeatingPlanSimulationService.ThermalModel model,
                                                                             boolean roomMeasurementFresh,
                                                                             boolean floorMeasurementFresh,
                                                                             HeatingPlanSimulationService.PriceThresholds priceThresholds,
                                                                             boolean noPreheatWindowEnabled,
                                                                             LocalTime noPreheatFrom,
                                                                             LocalTime noPreheatTo,
                                                                             ZoneId zone,
                                                                             SiteOperationState siteOperationState) {
        ZonedDateTime start = LocalDate.now(zone).atStartOfDay(zone);
        BigDecimal initialFloor = initialFloorTemperature == null ? new BigDecimal("22.00") : initialFloorTemperature;
        BigDecimal initialRoom = initialRoomTemperature == null ? new BigDecimal("21.00") : initialRoomTemperature;
        BigDecimal target = targetRoomTemperature == null ? new BigDecimal("21.00") : targetRoomTemperature;
        BigDecimal minimumRoom = minimumRoomTemperature == null ? target.subtract(BigDecimal.ONE) : minimumRoomTemperature;
        BigDecimal normalFloor = normalFloorTemperature == null ? new BigDecimal("23.00") : normalFloorTemperature;
        BigDecimal maximumPreheatFloor = maximumPreheatFloorTemperature == null
                ? new BigDecimal("27.00") : maximumPreheatFloorTemperature;
        BigDecimal absoluteMaximumFloor = absoluteMaximumFloorTemperature == null
                ? new BigDecimal("29.00") : absoluteMaximumFloorTemperature;
        BigDecimal dischargeFloor = dischargeFloorSetpoint == null ? new BigDecimal("19.00") : dischargeFloorSetpoint;
        var settings = new HeatingPlanSimulationService.Settings(Duration.ofMinutes(15),
                priceThresholds.cheapPriceThreshold(), priceThresholds.expensivePriceThreshold(),
                normalFloor, maximumPreheatFloor,
                absoluteMaximumFloor, dischargeFloor, minimumRoom,
                target.add(new BigDecimal("2.50")),
                BigDecimal.valueOf(plannerWeatherThreshold),
                noPreheatWindows(noPreheatWindowEnabled, noPreheatFrom, noPreheatTo, start));
        List<HeatingPlanSimulationService.StoveAvailability> availability = List.of(
                new HeatingPlanSimulationService.StoveAvailability(
                        start.with(timeOrDefault(availableFrom, LocalTime.of(6, 0))).toInstant(),
                        start.with(timeOrDefault(availableTo, LocalTime.of(22, 0))).toInstant()),
                new HeatingPlanSimulationService.StoveAvailability(
                        start.plusDays(1).with(timeOrDefault(availableFrom, LocalTime.of(6, 0))).toInstant(),
                        start.plusDays(1).with(timeOrDefault(availableTo, LocalTime.of(22, 0))).toInstant())
        );
        var stove = new HeatingPlanSimulationService.WoodStoveSettings(true, stoveLoaded, "Static wood load",
                BigDecimal.valueOf(woodAmount), Duration.ofMinutes(Math.round(releaseDelayHours * 60)),
                Duration.ofMinutes(Math.round(releaseDurationHours * 60)), new BigDecimal("0.35"),
                BigDecimal.valueOf(woodWeatherThreshold), availability);
        return new HeatingPlanSimulationService.SimulationRequest(initialFloor, initialRoom,
                settings, model, market, stove, floorMeasurementFresh, roomMeasurementFresh, siteOperationState);
    }

    private List<HeatingPlanSimulationService.NoPreheatWindow> noPreheatWindows(
            boolean enabled, LocalTime from, LocalTime to, ZonedDateTime start) {
        if (!enabled) {
            return List.of();
        }
        return List.of(
                noPreheatWindow(from, to, start.minusDays(1)),
                noPreheatWindow(from, to, start),
                noPreheatWindow(from, to, start.plusDays(1)));
    }

    private HeatingPlanSimulationService.NoPreheatWindow noPreheatWindow(
            LocalTime from, LocalTime to, ZonedDateTime day) {
        ZonedDateTime starts = day.with(timeOrDefault(from, LocalTime.of(22, 0)));
        ZonedDateTime ends = day.with(timeOrDefault(to, LocalTime.of(5, 0)));
        if (!ends.isAfter(starts)) {
            ends = ends.plusDays(1);
        }
        return new HeatingPlanSimulationService.NoPreheatWindow(starts.toInstant(), ends.toInstant());
    }

    private HeatingPlanSimulationService.ThermalModel defaultThermalModel() {
        return new HeatingPlanSimulationService.ThermalModel(new BigDecimal("2"), new BigDecimal("0.8"),
                new BigDecimal("0.06"), new BigDecimal("0.012"), new BigDecimal("0.001"));
    }

    private MeasurementInputs measurementInputs(RoomOverview room, HeatingPlannerMeasurementService measurementService,
                                                Instant now) {
        HeatingPlannerRoomEntity measurementRoom = new HeatingPlannerRoomEntity();
        measurementRoom.setRoomSensorDevice(room.roomSensor());
        measurementRoom.setRoomSensorMeasurementKey(room.roomSensor() == null
                ? null : HeatingPlannerMeasurementService.DEFAULT_TEMPERATURE_KEY);
        measurementRoom.setFloorSensorDevice(room.floorSensor());
        measurementRoom.setFloorSensorMeasurementKey(room.floorSensor() == null
                ? null : HeatingPlannerMeasurementService.DEFAULT_TEMPERATURE_KEY);
        measurementRoom.getHeatSources().add(HeatingPlannerRoomHeatSourceEntity.builder()
                .enabled(true)
                .controllingDevice(room.controller())
                .build());
        HeatingPlannerMeasurementService.LatestMeasurement roomMeasurement =
                measurementService.latestFreshRoomTemperature(measurementRoom, now);
        HeatingPlannerMeasurementService.LatestMeasurement floorMeasurement;
        floorMeasurement = measurementService.latestFreshFloorTemperature(measurementRoom, now);
        BigDecimal roomTemperature = roomMeasurement.fresh() ? roomMeasurement.value() : new BigDecimal("21.00");
        BigDecimal floorTemperature = floorMeasurement.fresh() ? floorMeasurement.value() : new BigDecimal("22.00");
        return new MeasurementInputs(roomTemperature, floorTemperature, roomMeasurement, floorMeasurement);
    }

    private String sensorEvidence(List<RoomPlan> roomPlans) {
        return roomPlans.stream()
                .map(plan -> plan.room() + " room " + measurementText(plan.roomMeasurement(), plan.initialRoomTemperature())
                        + ", floor " + measurementText(plan.floorMeasurement(), plan.initialFloorTemperature()))
                .collect(java.util.stream.Collectors.joining("; "));
    }

    private BigDecimal normalFloorTarget(RoomPlan plan) {
        return awayPlan(plan) ? plan.minimumRoomTemperature().add(RoomOverview.NORMAL_FLOOR_OFFSET)
                .min(plan.maximumPreheatFloorTemperature()) : plan.normalFloorTemperature();
    }

    private BigDecimal dischargeFloorTarget(RoomPlan plan) {
        return awayPlan(plan) ? plan.minimumRoomTemperature().subtract(RoomOverview.DISCHARGE_OFFSET)
                .min(plan.maximumPreheatFloorTemperature()) : plan.dischargeFloorSetpoint();
    }

    private String roomLimitEvidence(RoomPlan plan) {
        return plan.room() + " " + comfortDescription(plan) + ", comfort guard "
                + plan.minimumRoomTemperature() + "…"
                + comfortMaximumDescription(plan) + ", floor normal "
                + normalFloorTarget(plan) + " °C, preheat max "
                + plan.maximumPreheatFloorTemperature() + " °C, absolute max "
                + plan.absoluteMaximumFloorTemperature() + " °C, discharge "
                + dischargeFloorTarget(plan) + " °C";
    }

    private String thermalModelEvidence(String source, HeatingPlanSimulationService.ThermalModel model) {
        return source + " [floor heating " + model.floorHeatingRate()
                + " °C/h, floor-to-room " + model.floorToRoomRate()
                + " °C/h, outdoor loss " + model.roomOutdoorLossRate()
                + ", wind loss " + model.windLossRate() + "]";
    }

    private String measurementText(HeatingPlannerMeasurementService.LatestMeasurement measurement, BigDecimal fallback) {
        if (measurement.fresh()) {
            return measurement.cloudSnapshot()
                    ? measurement.value() + " °C · cloud snapshot fetched at " + formatInstant(measurement.observedAt())
                        + " (sensor report time unknown)"
                    : measurement.value() + " °C fresh at " + formatInstant(measurement.measuredAt());
        }
        if (measurement.freshness() == HeatingPlannerMeasurementService.Freshness.STALE) {
            return "stale/unavailable " + (measurement.cloudSnapshot() ? "cloud snapshot fetched at " : "reading at ")
                    + formatInstant(measurement.observedAt()) + ", using " + fallback + " °C estimate";
        }
        return "missing, using " + fallback + " °C estimate";
    }

    private MarketSeries marketSeries(com.nitramite.porssiohjain.entity.AccountEntity account, SiteEntity site,
                                      BigDecimal taxPercent, ElectricityContractEntity transferContract,
                                      List<SiteWeatherEntity> forecast, ControlPriceService controlPriceService) {
        ZoneId zone = zoneForSite(site);
        ZonedDateTime start = LocalDate.now(zone).atStartOfDay(zone);
        ZonedDateTime end = start.plusDays(2);
        if (account == null) {
            return fallbackMarketSeries(start, forecast, "fallback prices because account is unavailable");
        }
        String marketIndex = NordpoolMarket.normalize(account.getMarketIndexName());
        List<NordpoolEntity> prices = nordpoolRepository.findPricesBetween(marketIndex, start.toInstant(), end.toInstant());
        if (prices.isEmpty()) {
            return fallbackMarketSeries(start, forecast, "fallback prices because Nordpool rows are missing for " + marketIndex);
        }
        List<HeatingPlanSimulationService.MarketPoint> points = prices.stream()
                .sorted(Comparator.comparing(NordpoolEntity::getDeliveryStart))
                .map(price -> {
                    BigDecimal combinedPrice = controlPriceService
                            .getCombinedPrice(taxPercent, transferContract, price, zone)
                            .setScale(4, RoundingMode.HALF_UP);
                    WeatherValues weather = weatherAt(forecast, price.getDeliveryStart(), price.getDeliveryStart().atZone(zone).getHour());
                    return new HeatingPlanSimulationService.MarketPoint(price.getDeliveryStart(), combinedPrice,
                            weather.temperature(), weather.windSpeedMs());
                })
                .toList();
        String transferText = transferContract == null ? "no transfer contract" : "transfer " + transferContract.getName();
        return new MarketSeries(points, "Nordpool " + marketIndex + " with " + taxPercent + "% VAT and " + transferText
                + " (" + points.size() + " rows)");
    }

    private MarketSeries fallbackMarketSeries(ZonedDateTime start, List<SiteWeatherEntity> forecast, String reason) {
        List<HeatingPlanSimulationService.MarketPoint> market = new ArrayList<>();
        for (ZonedDateTime period = start; period.isBefore(start.plusDays(2)); period = period.plusMinutes(15)) {
            int localHour = period.getHour();
            BigDecimal price = localHour >= 7 && localHour < 11 ? new BigDecimal("26.0")
                    : localHour >= 17 && localHour < 21 ? new BigDecimal("31.0")
                    : localHour >= 1 && localHour < 6 ? new BigDecimal("3.5") : new BigDecimal("11.0");
            Instant time = period.toInstant();
            WeatherValues weather = weatherAt(forecast, time, localHour);
            market.add(new HeatingPlanSimulationService.MarketPoint(time, price, weather.temperature(), weather.windSpeedMs()));
        }
        return new MarketSeries(market, reason);
    }

    private WeatherValues weatherAt(List<SiteWeatherEntity> forecast, Instant time, int localHour) {
        Optional<SiteWeatherEntity> weather = nearestForecast(forecast, time);
        BigDecimal outdoor = weather.map(SiteWeatherEntity::getTemperature)
                .orElse(BigDecimal.ZERO);
        BigDecimal wind = weather.map(SiteWeatherEntity::getWindSpeedMs)
                .orElse(BigDecimal.ZERO);
        return new WeatherValues(outdoor, wind);
    }

    private ZoneId zoneForSite(SiteEntity site) {
        if (site == null || site.getTimezone() == null || site.getTimezone().isBlank()) {
            return ZONE;
        }
        return ZoneId.of(site.getTimezone());
    }

    @Override
    public void beforeEnter(BeforeEnterEvent event) {
        AccountEntity account = ViewAuthUtils.findAuthenticatedAccount(authService);
        if (account == null) {
            event.forwardTo(LoginView.class);
            return;
        }
        List<SiteEntity> sites = siteRepository.findByAccountId(account.getId());
        if (sites.isEmpty()) {
            removeAll();
            comfortSchedules.clear();
            Button createSite = new Button(i18n.tEnglish("heatingPlanner.site.create"),
                    click -> getUI().ifPresent(ui -> ui.navigate(SitesView.class)));
            add(new H1("Heating Planner"), new Paragraph(i18n.tEnglish("heatingPlanner.site.empty")), createSite);
            return;
        }
        Optional<String> parameter = event.getRouteParameters().get("siteId");
        Long siteId;
        try {
            siteId = parameter.isPresent() ? Long.valueOf(parameter.get())
                    : configurationService.preferredSiteId(account.getId()).orElseGet(() -> sites.stream()
                    .map(SiteEntity::getId).min(Long::compareTo).orElseThrow());
        } catch (IllegalArgumentException exception) {
            event.forwardTo(HeatingPlannerView.class);
            return;
        }
        SiteEntity site = siteRepository.findByIdAndAccountId(siteId, account.getId()).orElse(null);
        if (site == null) {
            Notification.show(i18n.tEnglish("heatingPlanner.site.notFound"))
                    .addThemeVariants(NotificationVariant.LUMO_WARNING);
            event.forwardTo(HeatingPlannerView.class);
            return;
        }
        removeAll();
        comfortSchedules.clear();
        buildPlanner(account, site, sites);
    }

    private record PlanAction(String time, String action, String reason) {
    }

    private BigDecimal targetForPoint(RoomPlan plan, HeatingPlanSimulationService.SimulationPoint point) {
        return point == null || point.comfortTarget() == null ? plan.targetRoomTemperature() : point.comfortTarget();
    }

    private HeatingPlannerPlanService.HeatPumpSetpointDecision heatPumpDecision(
            RoomPlan plan, HeatingPlanSimulationService.SimulationPoint point) {
        if (awayPlan(plan)) {
            return new HeatingPlannerPlanService.HeatPumpSetpointDecision(null, "Away mode observes heat pumps only.");
        }
        return HeatingPlannerPlanService.plannedHeatPumpDecision(targetForPoint(plan, point),
                plan.minimumRoomTemperature(), plan.heatPumpTemperatureAdjustment(),
                plan.heatPumpPriceOptimizationEnabled(), point);
    }

    private boolean awayPlan(RoomPlan plan) {
        return plan.result() != null && plan.result().siteOperationState() == SiteOperationState.AWAY;
    }

    private String comfortMaximumDescription(RoomPlan plan) {
        if (awayPlan(plan)) return plan.minimumRoomTemperature().add(new BigDecimal("2.50")) + " °C";
        return plan.comfortSchedule() == null ? plan.targetRoomTemperature().add(new BigDecimal("2.50")) + " °C"
                : "scheduled target + 2.5 °C";
    }

    private String comfortDescription(RoomPlan plan) {
        if (awayPlan(plan)) return "Away target " + plan.minimumRoomTemperature() + " °C";
        if (plan.comfortSchedule() == null) return "comfort target " + plan.targetRoomTemperature() + " °C";
        var schedule = plan.comfortSchedule();
        return schedule.name() + " · default " + schedule.schedule().defaultTarget() + " °C"
                + schedule.schedule().periods().stream().map(period -> " · " + TIME.format(period.from())
                        + "–" + TIME.format(period.to()) + " " + period.target() + " °C")
                .collect(java.util.stream.Collectors.joining());
    }

    private record RoomPlan(String room, HeatingPlannerHeatSourceType sourceType,
                            boolean heatPumpPriceOptimizationEnabled,
                            BigDecimal heatPumpTemperatureAdjustment,
                            DeviceEntity controller,
                            BigDecimal initialRoomTemperature,
                            BigDecimal initialFloorTemperature,
                            HeatingPlannerMeasurementService.LatestMeasurement roomMeasurement,
                            HeatingPlannerMeasurementService.LatestMeasurement floorMeasurement,
                            BigDecimal targetRoomTemperature,
                            BigDecimal minimumRoomTemperature,
                            BigDecimal normalFloorTemperature,
                            BigDecimal maximumPreheatFloorTemperature,
                            BigDecimal absoluteMaximumFloorTemperature,
                            BigDecimal dischargeFloorSetpoint,
                            String modelEvidence,
                            HeatingPlanSimulationService.SimulationResult result,
                            String planError,
                            HeatingPlannerConfigurationService.ComfortScheduleConfiguration comfortSchedule) {
    }

    private record RoomDayPlan(RoomPlan roomPlan, List<HeatingPlanSimulationService.SimulationPoint> points) {
    }

    private record CurrentCommandPreview(String room, String thermostat, String command, String reason) {
    }

    private record RoomCalculationRow(String room, String startingState, String limits,
                                      String currentDecision, String reason) {
    }

    private record EvidenceValue(String label, String value) {
    }

    private record RoomSensorEvidenceRow(String room, String roomTemperature, String floorTemperature) {
    }

    private record RoomLimitEvidenceRow(String room, String comfort, String floor) {
    }

    private record HeatPumpEvidenceRow(String room, String controller, String roomSensor,
                                       String predictedRoomTemperature, String strategy, String currentRequest) {
    }

    private record RoomModelEvidenceRow(String room, String model) {
    }

    private record MarketSeries(List<HeatingPlanSimulationService.MarketPoint> points, String description) {
    }

    private record WeatherValues(BigDecimal temperature, BigDecimal windSpeedMs) {
    }

    private record RecentMeasurementRow(String measuredAt, String receivedAt, String device, Long deviceId, String source,
                                        String sourceKey, String type, String value,
                                        DeviceMeasurementType measurementType, String measurementKey) {
    }

    private record MeasurementInputs(
            BigDecimal roomTemperature,
            BigDecimal floorTemperature,
            HeatingPlannerMeasurementService.LatestMeasurement roomMeasurement,
            HeatingPlannerMeasurementService.LatestMeasurement floorMeasurement
    ) {
    }

    private record PlanEvidenceInputs(
            Instant calculatedAt,
            Double plannerWeatherThreshold,
            Double woodWeatherThreshold,
            boolean stoveLoaded,
            LocalTime availableFrom,
            LocalTime availableTo,
            Double woodAmount,
            Double releaseDelayHours,
            Double releaseDurationHours,
            BigDecimal cheapPriceThreshold,
            BigDecimal expensivePriceThreshold,
            Double cheapPricePercentile,
            Double expensivePricePercentile,
            BigDecimal configuredCheapPriceThreshold,
            BigDecimal configuredExpensivePriceThreshold,
            boolean noPreheatWindowEnabled,
            LocalTime noPreheatFrom,
            LocalTime noPreheatTo
    ) {
    }

    private BigDecimal decimalOrDefault(Double value, String fallback) {
        return value == null ? new BigDecimal(fallback) : BigDecimal.valueOf(value);
    }

    private Integer minutesFromHours(Double value, int fallbackMinutes) {
        return value == null ? fallbackMinutes : Math.toIntExact(Math.round(value * 60));
    }

    private String decimalDisplay(Double value) {
        return BigDecimal.valueOf(value == null ? 8.0 : value).stripTrailingZeros().toPlainString();
    }

    private String priceDisplay(BigDecimal value) {
        return value.setScale(4, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
    }

    private String percentileDisplay(Double value) {
        return decimalOrDefault(value, "0.0000").setScale(2, RoundingMode.HALF_UP)
                .stripTrailingZeros().toPlainString();
    }

    private String durationDisplay(Double hours) {
        int minutes = minutesFromHours(hours, 0);
        if (minutes < 60) {
            return minutes + " min";
        }
        int wholeHours = minutes / 60;
        int remainingMinutes = minutes % 60;
        return remainingMinutes == 0
                ? wholeHours + " h"
                : wholeHours + " h " + remainingMinutes + " min";
    }

    private LocalTime timeOrDefault(LocalTime value, LocalTime fallback) {
        return value == null ? fallback : value;
    }

    private void savePlannerSettingsSilently(HeatingPlannerConfigurationService configurationService, Long accountId,
                                             SiteEntity site, Checkbox plannerEnabled,
                                             NumberField plannerWeatherThreshold, NumberField woodWeatherThreshold,
                                             NumberField taxPercent,
                                             ComboBox<ElectricityContractEntity> transferContract,
                                             Checkbox loaded, TimePicker availableFrom, TimePicker availableTo,
                                             NumberField woodAmount, NumberField releaseDelay,
                                             NumberField releaseDuration,
                                             NumberField cheapPriceThreshold,
                                             NumberField expensivePriceThreshold,
                                             NumberField cheapPricePercentile,
                                             NumberField expensivePricePercentile,
                                             Checkbox noPreheatWindowEnabled,
                                             TimePicker noPreheatFrom,
                                             TimePicker noPreheatTo) {
        if (accountId == null || site == null) {
            return;
        }
        try {
            savePlannerSettings(configurationService, accountId, site, plannerEnabled, plannerWeatherThreshold,
                    woodWeatherThreshold, taxPercent, transferContract, loaded, availableFrom, availableTo,
                    woodAmount, releaseDelay, releaseDuration, cheapPriceThreshold, expensivePriceThreshold,
                    cheapPricePercentile, expensivePricePercentile, noPreheatWindowEnabled, noPreheatFrom, noPreheatTo);
        } catch (IllegalArgumentException ex) {
            Notification.show(ex.getMessage()).addThemeVariants(NotificationVariant.LUMO_ERROR);
        }
    }

    private void savePlannerSettings(HeatingPlannerConfigurationService configurationService, Long accountId,
                                     SiteEntity site, Checkbox plannerEnabled,
                                     NumberField plannerWeatherThreshold, NumberField woodWeatherThreshold,
                                     NumberField taxPercent,
                                     ComboBox<ElectricityContractEntity> transferContract,
                                     Checkbox loaded, TimePicker availableFrom, TimePicker availableTo,
                                     NumberField woodAmount, NumberField releaseDelay,
                                     NumberField releaseDuration,
                                     NumberField cheapPriceThreshold,
                                     NumberField expensivePriceThreshold,
                                     NumberField cheapPricePercentile,
                                     NumberField expensivePricePercentile,
                                     Checkbox noPreheatWindowEnabled,
                                     TimePicker noPreheatFrom,
                                     TimePicker noPreheatTo) {
        configurationService.saveSettings(accountId, site.getId(),
                new HeatingPlannerConfigurationService.SettingsConfiguration(
                        plannerEnabled.getValue(),
                        decimalOrDefault(plannerWeatherThreshold.getValue(), "5.00"),
                        decimalOrDefault(woodWeatherThreshold.getValue(), "0.00"),
                        decimalOrDefault(taxPercent.getValue(), "25.50"),
                        transferContract.getValue() == null ? null : transferContract.getValue().getId(),
                        loaded.getValue(),
                        timeOrDefault(availableFrom.getValue(), LocalTime.of(6, 0)),
                        timeOrDefault(availableTo.getValue(), LocalTime.of(22, 0)),
                        decimalOrDefault(woodAmount.getValue(), "8.00"),
                        minutesFromHours(releaseDelay.getValue(), 45),
                        minutesFromHours(releaseDuration.getValue(), 360),
                        decimalOrDefault(cheapPriceThreshold.getValue(), "5.0000"),
                        decimalOrDefault(expensivePriceThreshold.getValue(), "20.0000"),
                        decimalOrDefault(cheapPricePercentile.getValue(), "0.2500"),
                        decimalOrDefault(expensivePricePercentile.getValue(), "0.7500"),
                        noPreheatWindowEnabled.getValue(),
                        timeOrDefault(noPreheatFrom.getValue(), LocalTime.of(22, 0)),
                        timeOrDefault(noPreheatTo.getValue(), LocalTime.of(5, 0))
                ));
    }

    private void loadConfiguration(HeatingPlannerConfigurationService configurationService, Long accountId, SiteEntity site,
                                   AtomicBoolean loadingConfiguration, Checkbox plannerEnabled, Checkbox heatPumpControlEnabled,
                                   NumberField plannerWeatherThreshold,
                                   NumberField woodWeatherThreshold, NumberField taxPercent,
                                   ComboBox<ElectricityContractEntity> transferContract,
                                   Checkbox loaded, TimePicker availableFrom, TimePicker availableTo,
                                   NumberField woodAmount, NumberField releaseDelay, NumberField releaseDuration,
                                   NumberField cheapPriceThreshold, NumberField expensivePriceThreshold,
                                   NumberField cheapPricePercentile, NumberField expensivePricePercentile,
                                   Checkbox noPreheatWindowEnabled, TimePicker noPreheatFrom, TimePicker noPreheatTo,
                                   List<RoomOverview> roomRows,
                                   Grid<RoomOverview> rooms, List<DeviceEntity> heatingControllers,
                                   List<DeviceEntity> temperatureSensors,
                                   List<DeviceEntity> floorSensors,
                                   List<ElectricityContractEntity> transferContracts) {
        DesktopFormState.saved(rooms);
        roomRows.clear();
        comfortSchedules.clear();
        if (accountId != null && site != null) comfortSchedules.addAll(configurationService.comfortSchedules(accountId, site.getId()));
        loadingConfiguration.set(true);
        if (accountId != null && site != null) {
            HeatingPlannerConfigurationService.Configuration configuration = configurationService.configuration(accountId, site.getId());
            plannerEnabled.setValue(configuration.enabled());
            heatPumpControlEnabled.setValue(configuration.heatPumpControlEnabled());
            plannerWeatherThreshold.setValue(configuration.plannerActiveBelowTemperature().doubleValue());
            woodWeatherThreshold.setValue(configuration.woodRecommendationBelowTemperature().doubleValue());
            taxPercent.setValue(configuration.taxPercent().doubleValue());
            transferContract.clear();
            transferContracts.stream()
                    .filter(contract -> configuration.transferContractId() != null
                            && contract.getId().equals(configuration.transferContractId()))
                    .findFirst()
                    .ifPresent(transferContract::setValue);
            loaded.setValue(configuration.stoveLoaded());
            availableFrom.setValue(timeOrDefault(configuration.stoveAvailableFrom(), LocalTime.of(6, 0)));
            availableTo.setValue(timeOrDefault(configuration.stoveAvailableTo(), LocalTime.of(22, 0)));
            woodAmount.setValue(configuration.woodAmount().doubleValue());
            releaseDelay.setValue(configuration.woodReleaseDelayMinutes() / 60.0);
            releaseDuration.setValue(configuration.woodReleaseDurationMinutes() / 60.0);
            cheapPriceThreshold.setValue(configuration.cheapPriceThreshold().doubleValue());
            expensivePriceThreshold.setValue(configuration.expensivePriceThreshold().doubleValue());
            cheapPricePercentile.setValue(configuration.cheapPricePercentile().doubleValue());
            expensivePricePercentile.setValue(configuration.expensivePricePercentile().doubleValue());
            noPreheatWindowEnabled.setValue(configuration.noPreheatWindowEnabled());
            noPreheatFrom.setValue(timeOrDefault(configuration.noPreheatFrom(), LocalTime.of(22, 0)));
            noPreheatTo.setValue(timeOrDefault(configuration.noPreheatTo(), LocalTime.of(5, 0)));
            configuration.rooms().stream()
                    .map(room -> {
                        RoomOverview row = new RoomOverview(
                            room.name(),
                            room.sourceType(),
                            room.targetRoomTemperature(),
                            room.minimumRoomTemperature(),
                            room.normalFloorTemperature(),
                            room.maximumPreheatFloorTemperature(),
                            room.absoluteMaximumFloorTemperature(),
                            room.dischargeFloorSetpoint(),
                            room.heatPumpPriceOptimizationEnabled(),
                            room.heatPumpTemperatureAdjustment(),
                            heatingControllers.stream()
                                    .filter(device -> room.controllingDeviceId() != null
                                            && device.getId().equals(room.controllingDeviceId()))
                                    .findFirst()
                                    .orElse(null),
                            temperatureSensors.stream()
                                    .filter(device -> room.roomSensorDeviceId() != null
                                            && device.getId().equals(room.roomSensorDeviceId()))
                                    .findFirst()
                                    .orElse(null),
                            floorSensors.stream()
                                    .filter(device -> room.floorSensorDeviceId() != null
                                            && device.getId().equals(room.floorSensorDeviceId()))
                                    .findFirst().orElse(null)
                        );
                        if (room.comfortSchedule() != null) {
                            row.normalFloorTemperature = room.normalFloorTemperature();
                            row.maximumPreheatFloorTemperature = room.maximumPreheatFloorTemperature();
                            row.absoluteMaximumFloorTemperature = room.absoluteMaximumFloorTemperature();
                            row.dischargeFloorSetpoint = room.dischargeFloorSetpoint();
                            row.setComfortSchedule(room.comfortSchedule());
                        }
                        return row;
                    })
                    .forEach(roomRows::add);
        } else {
            plannerEnabled.setValue(false);
            heatPumpControlEnabled.setValue(false);
            taxPercent.setValue(25.5);
            transferContract.clear();
            loaded.setValue(false);
            availableFrom.setValue(LocalTime.of(6, 0));
            availableTo.setValue(LocalTime.of(22, 0));
            woodAmount.setValue(8.0);
            releaseDelay.setValue(0.75);
            releaseDuration.setValue(6.0);
            cheapPriceThreshold.setValue(5.0);
            expensivePriceThreshold.setValue(20.0);
            cheapPricePercentile.setValue(0.25);
            expensivePricePercentile.setValue(0.75);
            noPreheatWindowEnabled.setValue(false);
            noPreheatFrom.setValue(LocalTime.of(22, 0));
            noPreheatTo.setValue(LocalTime.of(5, 0));
        }
        loadingConfiguration.set(false);
        rooms.getDataProvider().refreshAll();
    }

    private void updateSiteWeatherStatus(Span status, Button configureButton, SiteEntity site) {
        if (site == null) {
            status.setText("Select a site before using real weather forecast data.");
            configureButton.setVisible(false);
            return;
        }
        if (!hasWeatherPlace(site)) {
            status.setText("Selected site has no weather place. Open Sites and set the weather place.");
            configureButton.setVisible(true);
            return;
        }
        List<SiteWeatherEntity> forecast = forecastForHorizon(site);
        status.setText(forecastSummary(forecast));
        configureButton.setVisible(false);
    }

    private List<SiteWeatherEntity> forecastForHorizon(SiteEntity site) {
        if (site == null || !hasWeatherPlace(site)) {
            return List.of();
        }
        ZoneId zone = zoneForSite(site);
        ZonedDateTime start = LocalDate.now(zone).atStartOfDay(zone);
        return siteWeatherRepository.findBySiteAndForecastTimeBetweenOrderByForecastTimeAsc(
                site, start.toInstant(), start.plusDays(2).toInstant());
    }

    private void updateWeatherForecastChart(VerticalLayout host, SiteEntity site) {
        host.removeAll();
        if (site == null) {
            host.add(new Paragraph("Select a site to inspect its weather forecast."));
            return;
        }
        List<SiteWeatherEntity> forecast = forecastForHorizon(site);
        if (forecast.isEmpty()) {
            host.add(new Paragraph("No stored weather forecast rows for today and tomorrow."));
            return;
        }
        host.add(new H3("Weather forecast"), new SiteWeatherForecastChart(forecast, zoneForSite(site)));
    }

    private Optional<SiteWeatherEntity> nearestForecast(List<SiteWeatherEntity> forecast, Instant time) {
        return forecast.stream()
                .min((left, right) -> Long.compare(
                        Math.abs(Duration.between(left.getForecastTime(), time).toMinutes()),
                        Math.abs(Duration.between(right.getForecastTime(), time).toMinutes())));
    }

    private String forecastSummary(List<SiteWeatherEntity> forecast) {
        if (forecast.isEmpty()) {
            return "No stored forecast rows for today and tomorrow; simulation uses the explicit fallback of 0 °C outdoor temperature and 0 m/s wind.";
        }
        BigDecimal min = forecast.stream().map(SiteWeatherEntity::getTemperature).filter(value -> value != null)
                .min(BigDecimal::compareTo).orElse(null);
        BigDecimal max = forecast.stream().map(SiteWeatherEntity::getTemperature).filter(value -> value != null)
                .max(BigDecimal::compareTo).orElse(null);
        Instant fetchedAt = forecast.stream().map(SiteWeatherEntity::getFetchedAt).filter(value -> value != null)
                .max(Instant::compareTo).orElse(null);
        String range = min == null || max == null ? "temperature unavailable" : min + "…" + max + " °C";
        String fetched = fetchedAt == null ? "fetch time unavailable"
                : "fetched " + DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(displayZone).format(fetchedAt);
        return "Using " + forecast.size() + " stored forecast rows for today and tomorrow, " + range + ", " + fetched + ".";
    }

    private boolean hasWeatherPlace(SiteEntity site) {
        return site.getWeatherPlace() != null && !site.getWeatherPlace().isBlank();
    }

    private String formatInstant(Instant instant) {
        if (instant == null) {
            return "-";
        }
        return DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(displayZone).format(instant);
    }

    private String deviceLabel(DeviceEntity device) {
        if (device == null) {
            return "";
        }
        return device.getDeviceName() + " · " + device.getDevicePlatform();
    }

    private static final class RoomOverview {
        private static final BigDecimal NORMAL_FLOOR_OFFSET = new BigDecimal("2.00");
        private static final BigDecimal ABSOLUTE_MAXIMUM_OFFSET = new BigDecimal("2.00");
        private static final BigDecimal DISCHARGE_OFFSET = new BigDecimal("2.00");
        private String room;
        private HeatingPlannerHeatSourceType heatSource;
        private BigDecimal targetRoomTemperature;
        private HeatingPlannerConfigurationService.ComfortScheduleConfiguration comfortSchedule;
        private BigDecimal minimumRoomTemperature;
        private BigDecimal normalFloorTemperature;
        private BigDecimal maximumPreheatFloorTemperature;
        private BigDecimal absoluteMaximumFloorTemperature;
        private BigDecimal dischargeFloorSetpoint;
        private boolean heatPumpPriceOptimizationEnabled;
        private BigDecimal heatPumpTemperatureAdjustment;
        private DeviceEntity controller;
        private DeviceEntity roomSensor;
        private DeviceEntity floorSensor;

        private RoomOverview(String room, HeatingPlannerHeatSourceType heatSource, BigDecimal targetRoomTemperature,
                             BigDecimal minimumRoomTemperature, BigDecimal normalFloorTemperature, BigDecimal maximumPreheatFloorTemperature,
                             BigDecimal absoluteMaximumFloorTemperature, BigDecimal dischargeFloorSetpoint,
                             boolean heatPumpPriceOptimizationEnabled, BigDecimal heatPumpTemperatureAdjustment,
                             DeviceEntity controller, DeviceEntity roomSensor, DeviceEntity floorSensor) {
            this.room = room;
            this.heatSource = heatSource;
            this.targetRoomTemperature = targetRoomTemperature == null ? new BigDecimal("21.00") : targetRoomTemperature;
            this.minimumRoomTemperature = minimumRoomTemperature == null
                    ? this.targetRoomTemperature.subtract(BigDecimal.ONE) : minimumRoomTemperature;
            this.maximumPreheatFloorTemperature = maximumPreheatFloorTemperature == null
                    ? new BigDecimal("27.00") : maximumPreheatFloorTemperature;
            this.heatPumpPriceOptimizationEnabled = heatPumpPriceOptimizationEnabled;
            this.heatPumpTemperatureAdjustment = heatPumpTemperatureAdjustment == null
                    ? new BigDecimal("2.00") : heatPumpTemperatureAdjustment;
            deriveHiddenFloorSetpoints();
            this.controller = controller;
            this.roomSensor = roomSensor;
            this.floorSensor = heatSource == HeatingPlannerHeatSourceType.HEAT_PUMP ? null : floorSensor;
        }

        private String room() {
            return room;
        }

        private void setRoom(String room) {
            this.room = room;
        }

        private HeatingPlannerHeatSourceType heatSource() {
            return heatSource;
        }

        private void setHeatSource(HeatingPlannerHeatSourceType heatSource) {
            this.heatSource = heatSource;
        }

        private BigDecimal targetRoomTemperature() {
            return targetRoomTemperature;
        }

        private void setComfortSchedule(HeatingPlannerConfigurationService.ComfortScheduleConfiguration schedule) {
            comfortSchedule = schedule;
            if (schedule != null) {
                BigDecimal target = schedule.schedule().defaultTarget();
                normalFloorTemperature = target.add(NORMAL_FLOOR_OFFSET).min(maximumPreheatFloorTemperature);
                dischargeFloorSetpoint = target.subtract(DISCHARGE_OFFSET).min(maximumPreheatFloorTemperature);
                targetRoomTemperature = target;
            }
        }

        private void setTargetRoomTemperature(BigDecimal targetRoomTemperature) {
            this.targetRoomTemperature = targetRoomTemperature;
            deriveHiddenFloorSetpoints();
        }

        private BigDecimal minimumRoomTemperature() {
            return minimumRoomTemperature;
        }

        private void setMinimumRoomTemperature(BigDecimal minimumRoomTemperature) {
            this.minimumRoomTemperature = minimumRoomTemperature;
        }

        private BigDecimal normalFloorTemperature() {
            return normalFloorTemperature;
        }

        private void setNormalFloorTemperature(BigDecimal normalFloorTemperature) {
            this.normalFloorTemperature = normalFloorTemperature;
        }

        private BigDecimal maximumPreheatFloorTemperature() {
            return maximumPreheatFloorTemperature;
        }

        private void setMaximumPreheatFloorTemperature(BigDecimal maximumPreheatFloorTemperature) {
            this.maximumPreheatFloorTemperature = maximumPreheatFloorTemperature;
            if (comfortSchedule == null) {
                deriveHiddenFloorSetpoints();
            } else {
                absoluteMaximumFloorTemperature = maximumPreheatFloorTemperature.add(ABSOLUTE_MAXIMUM_OFFSET);
                setComfortSchedule(comfortSchedule);
            }
        }

        private BigDecimal absoluteMaximumFloorTemperature() {
            return absoluteMaximumFloorTemperature;
        }

        private void setAbsoluteMaximumFloorTemperature(BigDecimal absoluteMaximumFloorTemperature) {
            this.absoluteMaximumFloorTemperature = absoluteMaximumFloorTemperature;
        }

        private BigDecimal dischargeFloorSetpoint() {
            return dischargeFloorSetpoint;
        }

        private boolean heatPumpPriceOptimizationEnabled() { return heatPumpPriceOptimizationEnabled; }

        private void setHeatPumpPriceOptimizationEnabled(boolean enabled) {
            this.heatPumpPriceOptimizationEnabled = enabled;
        }

        private BigDecimal heatPumpTemperatureAdjustment() { return heatPumpTemperatureAdjustment; }

        private void setHeatPumpTemperatureAdjustment(BigDecimal adjustment) {
            this.heatPumpTemperatureAdjustment = adjustment;
        }

        private void setDischargeFloorSetpoint(BigDecimal dischargeFloorSetpoint) {
            this.dischargeFloorSetpoint = dischargeFloorSetpoint;
        }

        private void deriveHiddenFloorSetpoints() {
            if (targetRoomTemperature == null) {
                targetRoomTemperature = new BigDecimal("21.00");
            }
            if (minimumRoomTemperature == null) {
                minimumRoomTemperature = targetRoomTemperature.subtract(BigDecimal.ONE);
            }
            if (maximumPreheatFloorTemperature == null) {
                maximumPreheatFloorTemperature = new BigDecimal("27.00");
            }
            normalFloorTemperature = targetRoomTemperature.add(NORMAL_FLOOR_OFFSET);
            if (maximumPreheatFloorTemperature.compareTo(normalFloorTemperature) < 0) {
                maximumPreheatFloorTemperature = normalFloorTemperature;
            }
            absoluteMaximumFloorTemperature = maximumPreheatFloorTemperature.add(ABSOLUTE_MAXIMUM_OFFSET);
            dischargeFloorSetpoint = targetRoomTemperature.subtract(DISCHARGE_OFFSET);
        }

        private DeviceEntity controller() {
            return controller;
        }

        private void setController(DeviceEntity controller) {
            this.controller = controller;
        }

        private DeviceEntity roomSensor() {
            return roomSensor;
        }

        private void setRoomSensor(DeviceEntity roomSensor) {
            this.roomSensor = roomSensor;
        }

        private DeviceEntity floorSensor() {
            return floorSensor;
        }

        private void setFloorSensor(DeviceEntity floorSensor) {
            this.floorSensor = floorSensor;
        }
    }
}
