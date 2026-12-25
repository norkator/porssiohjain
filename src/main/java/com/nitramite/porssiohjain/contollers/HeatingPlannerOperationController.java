/*
 * Pörssiohjain - Energy usage optimization platform
 * Copyright (C) 2026 Martin Kankaanranta / Nitramite Tmi
 * See LICENSE for details.
 */
package com.nitramite.porssiohjain.contollers;

import com.nitramite.porssiohjain.auth.AuthContext;
import com.nitramite.porssiohjain.auth.RequireAuth;
import com.nitramite.porssiohjain.services.SiteService;
import com.nitramite.porssiohjain.entity.enums.SiteOperationState;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/heating-planner/operation-state")
@RequireAuth
@RequiredArgsConstructor
public class HeatingPlannerOperationController {
    private final AuthContext auth;
    private final SiteService service;

    @GetMapping
    public SiteService.PlannerState get(@RequestParam Long siteId) {
        return service.plannerState(auth.getAccountId(), siteId);
    }

    @PutMapping
    public SiteService.PlannerState set(@RequestParam Long siteId, @RequestBody Update update) {
        return service.setOperationState(auth.getAccountId(), siteId, update.operationState());
    }

    public record Update(SiteOperationState operationState) { }
}
