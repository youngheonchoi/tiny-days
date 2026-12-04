package com.tinydays.backend.controller.admin;

import com.tinydays.backend.mapper.admin.AdminAccountRepository;

import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@ControllerAdvice(basePackageClasses = AdminPageController.class)
public class AdminViewAdvice {
    private final AdminAccountRepository repository;

    public AdminViewAdvice(AdminAccountRepository repository) {
        this.repository = repository;
    }

    @ModelAttribute("currentAdmin")
    Map<String, String> currentAdmin(Authentication authentication) {
        if (authentication == null) return Map.of("name", "", "loginId", "");
        return repository.findByLoginId(authentication.getName())
                .map(admin -> Map.of("name", admin.getDisplayName(), "loginId", admin.getLoginId()))
                .orElse(Map.of("name", "", "loginId", ""));
    }
}
