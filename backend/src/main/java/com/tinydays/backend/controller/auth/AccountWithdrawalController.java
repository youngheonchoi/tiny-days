package com.tinydays.backend.controller.auth;

import com.tinydays.backend.service.auth.AccountWithdrawalService;

import java.util.UUID;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
public class AccountWithdrawalController {
    private final AccountWithdrawalService service;

    public AccountWithdrawalController(AccountWithdrawalService service) {
        this.service = service;
    }

    public record Request(String confirmation) {
    }

    @PostMapping("/api/client/me/withdraw")
    public ResponseEntity<Void> withdraw(Authentication authentication, @RequestBody Request request) {
        // The service deletes agreements, walks and coupon receipts under the authenticated member lock.
        service.withdraw((UUID) authentication.getPrincipal(), request.confirmation());
        return ResponseEntity.noContent().build();
    }
}
