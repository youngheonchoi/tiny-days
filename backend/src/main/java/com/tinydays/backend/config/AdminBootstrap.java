package com.tinydays.backend.config;

import com.tinydays.backend.service.admin.AdminAccountService;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

@Component
public class AdminBootstrap implements ApplicationRunner {
    private final AdminAccountService service;
    private final String loginId, password, name;

    public AdminBootstrap(AdminAccountService service,
                          @Value("${app.admin.bootstrap.login-id:}") String loginId,
                          @Value("${app.admin.bootstrap.password:}") String password,
                          @Value("${app.admin.bootstrap.name:관리자}") String name) {
        this.service = service;
        this.loginId = loginId;
        this.password = password;
        this.name = name;
    }

    @Override
    public void run(ApplicationArguments args) {
        service.bootstrap(loginId, password, name);
    }
}
