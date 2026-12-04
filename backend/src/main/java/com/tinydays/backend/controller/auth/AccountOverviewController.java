package com.tinydays.backend.controller.auth;

import com.tinydays.backend.dto.auth.AccountOverviewDtos;

import com.tinydays.backend.service.auth.AccountOverviewService;

import java.util.UUID;

import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
public class AccountOverviewController {
    private final AccountOverviewService service;

    public AccountOverviewController(AccountOverviewService service) {
        this.service = service;
    }

    @GetMapping("/api/client/me/overview")
    public AccountOverviewDtos.Overview overview(Authentication authentication) {
        return service.overview((UUID) authentication.getPrincipal());
    }
}
