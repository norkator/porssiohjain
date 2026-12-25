/*
 * Pörssiohjain - Energy usage optimization platform
 * Copyright (C) 2026  Martin Kankaanranta / Nitramite Tmi
 *
 * This source code is licensed under the Pörssiohjain Personal Use License v1.0.
 * Private self-hosting for personal household use is permitted.
 * Commercial use, resale, managed hosting, or offering the software as a
 * service to third parties requires separate written permission.
 * See LICENSE for details.
 */

package com.nitramite.porssiohjain.services;

import com.nitramite.porssiohjain.entity.AccountEntity;
import com.nitramite.porssiohjain.entity.SiteEntity;
import com.nitramite.porssiohjain.entity.enums.SiteType;
import com.nitramite.porssiohjain.entity.enums.SiteOperationState;
import com.nitramite.porssiohjain.entity.repository.AccountRepository;
import com.nitramite.porssiohjain.entity.repository.SiteRepository;
import com.nitramite.porssiohjain.services.fmi.FmiWeatherService;
import com.nitramite.porssiohjain.services.heating.HeatingPlannerAutomationService;
import com.nitramite.porssiohjain.entity.repository.HeatingPlannerSettingsRepository;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import com.nitramite.porssiohjain.services.models.SiteResponse;
import com.nitramite.porssiohjain.services.models.SiteWeatherForecastResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.time.ZoneId;
import java.util.List;

@Service
@RequiredArgsConstructor
public class SiteService {

    private final SiteRepository siteRepository;
    private final AccountRepository accountRepository;
    private final FmiWeatherService fmiWeatherService;
    private final SiteWeatherService siteWeatherService;
    private final FinnishWeatherPlaceService finnishWeatherPlaceService;
    private final DemoAccountGuard demoAccountGuard;
    private final AccountLimitService accountLimitService;
    private final PlatformTransactionManager transactionManager;
    private final HeatingPlannerAutomationService heatingPlanner;
    private final HeatingPlannerSettingsRepository settingsRepository;

    public SiteEntity createSite(
            Long accountId, String name, SiteType type, Boolean enabled, String weatherPlace, String timezone,
            SiteOperationState operationState
    ) {
        demoAccountGuard.assertWritable(accountId);
        SiteEntity site = new TransactionTemplate(transactionManager).execute(status -> {
            AccountEntity account = accountRepository.findWithLockById(accountId)
                    .orElseThrow(() -> new IllegalArgumentException("Account not found"));
            accountLimitService.assertCanCreateSite(accountId);
            return siteRepository.save(SiteEntity.builder()
                    .name(name)
                    .type(type)
                    .operationState(operationState == null ? SiteOperationState.NORMAL : operationState)
                    .enabled(enabled)
                    .weatherPlace(normalizeWeatherPlace(weatherPlace))
                    .timezone(normalizeTimezone(timezone))
                    .account(account)
                    .build());
        });
        siteWeatherService.fetchForecastForSite(site);
        return site;
    }

    public SiteEntity updateSite(Long siteId, String name, SiteType type, Boolean enabled, String weatherPlace,
                                 String timezone, SiteOperationState operationState) {
        SiteEntity site = siteRepository.findById(siteId)
                .orElseThrow(() -> new IllegalArgumentException("Site not found"));
        demoAccountGuard.assertWritable(site.getAccount().getId());
        return updateSite(site, name, type, enabled, weatherPlace, timezone, operationState);
    }

    public SiteEntity updateSite(Long accountId, Long siteId, String name, SiteType type, Boolean enabled,
                                 String weatherPlace, String timezone, SiteOperationState operationState) {
        demoAccountGuard.assertWritable(accountId);
        SiteEntity site = siteRepository.findByIdAndAccountId(siteId, accountId)
                .orElseThrow(() -> new IllegalArgumentException("Site not found"));
        return updateSite(site, name, type, enabled, weatherPlace, timezone, operationState);
    }

    private SiteEntity updateSite(SiteEntity site, String name, SiteType type, Boolean enabled, String weatherPlace,
                                  String timezone, SiteOperationState operationState) {
        SiteOperationState previous = site.getOperationState();
        site.setName(name);
        site.setType(type);
        if (operationState != null) {
            site.setOperationState(operationState);
        }
        site.setEnabled(enabled);
        site.setWeatherPlace(normalizeWeatherPlace(weatherPlace));
        site.setTimezone(normalizeTimezone(timezone));
        saveSite(site, previous);
        siteWeatherService.fetchForecastForSite(site);
        return site;
    }

    public record PlannerState(Long siteId, SiteOperationState operationState, boolean configured,
                               boolean enabled, boolean activeControlEnabled, boolean activationDeferred) { }

    public PlannerState plannerState(Long accountId, Long siteId) {
        if (accountId == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        if (siteId == null || siteId <= 0) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid site");
        var site = siteRepository.findByIdAndAccountId(siteId, accountId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Site unavailable"));
        var settings = settingsRepository.findByAccountIdAndSiteId(accountId, siteId).orElse(null);
        return new PlannerState(siteId, site.getOperationState(), settings != null,
                settings != null && settings.isEnabled(), settings != null && settings.isActiveControlEnabled(),
                settings != null && settings.getLastAutomationError() != null);
    }

    public PlannerState setOperationState(Long accountId, Long siteId, SiteOperationState state) {
        if (state != SiteOperationState.NORMAL && state != SiteOperationState.AWAY) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose NORMAL or AWAY");
        }
        demoAccountGuard.assertWritable(accountId);
        SiteEntity site = siteRepository.findByIdAndAccountId(siteId, accountId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Site unavailable"));
        SiteOperationState previous = site.getOperationState();
        site.setOperationState(state);
        saveSite(site, previous);
        return plannerState(accountId, siteId);
    }

    private void saveSite(SiteEntity site, SiteOperationState previous) {
        SiteOperationState state = site.getOperationState();
        if (state == previous || (state != SiteOperationState.AWAY && previous != SiteOperationState.AWAY)) {
            siteRepository.save(site);
            return;
        }
        Instant now = Instant.now();
        Long settingsId = new TransactionTemplate(transactionManager).execute(status -> {
            Long id = heatingPlanner.invalidateForStateChange(site.getAccount().getId(), site.getId(), now);
            siteRepository.save(site);
            return id;
        });
        if (settingsId != null) heatingPlanner.replan(settingsId, now);
    }

    public List<SiteResponse> getAllSites(Long accountId) {
        return siteRepository.findByAccountId(accountId)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    public List<String> getSupportedWeatherPlaces() {
        return finnishWeatherPlaceService.getSupportedPlaces();
    }

    public SiteWeatherForecastResponse getSiteWeatherForecast(Long accountId, Long siteId) {
        SiteEntity site = siteRepository.findByIdAndAccountId(siteId, accountId)
                .orElseThrow(() -> new IllegalArgumentException("Site not found"));
        return fmiWeatherService.getForecastForSite(site);
    }

    public SiteWeatherForecastResponse getStoredSiteWeatherForecast(Long accountId, Long siteId, Instant start, Instant end) {
        SiteEntity site = siteRepository.findByIdAndAccountId(siteId, accountId)
                .orElseThrow(() -> new IllegalArgumentException("Site not found"));
        return siteWeatherService.getStoredForecastForSite(site, start, end);
    }

    private SiteResponse toResponse(SiteEntity site) {
        return SiteResponse.builder()
                .id(site.getId())
                .name(site.getName())
                .type(site.getType())
                .operationState(site.getOperationState())
                .enabled(site.getEnabled())
                .weatherPlace(site.getWeatherPlace())
                .timezone(site.getTimezone())
                .createdAt(site.getCreatedAt())
                .updatedAt(site.getUpdatedAt())
                .build();
    }

    private String normalizeWeatherPlace(String weatherPlace) {
        if (weatherPlace == null) {
            return null;
        }
        String trimmed = weatherPlace.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        return finnishWeatherPlaceService.findSupportedPlace(trimmed)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Weather place must be selected from the supported Finnish city list. Other European cities are not supported yet."
                ));
    }

    private String normalizeTimezone(String timezone) {
        if (timezone == null || timezone.isBlank()) {
            return "Europe/Helsinki";
        }
        return ZoneId.of(timezone.trim()).getId();
    }

}
