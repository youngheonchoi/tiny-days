package com.tinydays.backend.controller.auth;

import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.ResponseEntity;

import java.util.Map;

@RestControllerAdvice(assignableTypes = {com.tinydays.backend.controller.coupon.ClientCouponController.class, com.tinydays.backend.controller.farm.ClientAnimalBasketController.class, ClientAuthController.class, AccountOverviewController.class, AccountWithdrawalController.class, com.tinydays.backend.controller.world.ClientWorldController.class, com.tinydays.backend.controller.animal.ClientAnimalShelterController.class, com.tinydays.backend.controller.animal.ClientShelterIntakeController.class, com.tinydays.backend.controller.animal.ClientOwnedAnimalController.class})
public class ClientApiErrors {
    @ExceptionHandler(ResponseStatusException.class)
    ResponseEntity<Map<String, String>> error(ResponseStatusException e) {
        String reason = e.getReason();
        if (reason == null) reason = e.getStatusCode().value() == 401 ? "다시 로그인해주세요." : "요청을 처리하지 못했어요. 다시 시도해주세요.";
        return ResponseEntity.status(e.getStatusCode()).headers(e.getHeaders()).body(Map.of("message", reason));
    }
}
