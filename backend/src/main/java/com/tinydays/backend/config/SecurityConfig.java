package com.tinydays.backend.config;

import com.tinydays.backend.mapper.admin.AdminAccountRepository;
import com.tinydays.backend.security.AdminSessionFilter;
import com.tinydays.backend.service.admin.AdminAccountService;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.userdetails.*;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.AuthorizationFilter;

@Configuration
public class SecurityConfig {
    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }

    @Bean
    UserDetailsService adminUserDetailsService(AdminAccountRepository repository) {
        return loginId -> {
            String normalized = AdminAccountService.normalize(loginId);
            return repository.findByLoginId(normalized)
                    .map(admin -> User.withUsername(admin.getLoginId()).password(admin.getPasswordHash())
                            .roles("ADMIN").disabled(!admin.isActive()).build())
                    .orElseThrow(() -> new UsernameNotFoundException("관리자 계정을 확인해주세요."));
        };
    }

    @Bean
    @org.springframework.core.annotation.Order(3)
    SecurityFilterChain securityFilterChain(HttpSecurity http, UserDetailsService adminUserDetailsService,
                                            PasswordEncoder encoder, AdminAccountRepository repository, AdminAccountService service) throws Exception {
        var provider = new DaoAuthenticationProvider(adminUserDetailsService);
        provider.setPasswordEncoder(encoder);
        http.authenticationProvider(provider)
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/", "/privacy", "/terms", "/website/website.css",
                                "/website/images/logo.png", "/website/images/morning.png",
                                "/website/images/shelter.png", "/website/images/sprout.png",
                                "/website/downloads/Tiny-Days-Setup.exe",
                                "/admin/login", "/css/admin.css", "/js/admin.js", "/error").permitAll()
                        .requestMatchers("/admin", "/admin/**").hasRole("ADMIN")
                        .anyRequest().denyAll())
                .formLogin(login -> login.loginPage("/admin/login").loginProcessingUrl("/admin/login")
                        .usernameParameter("loginId").successHandler((request, response, authentication) -> {
                            service.recordLogin(authentication.getName());
                            response.sendRedirect(request.getContextPath() + "/admin");
                        }).failureUrl("/admin/login?error"))
                .logout(logout -> logout.logoutUrl("/admin/logout").logoutSuccessUrl("/admin/login?logout")
                        .invalidateHttpSession(true).deleteCookies("TINY_DAYS_ADMIN_SESSION"))
                .addFilterBefore(new AdminSessionFilter(repository), AuthorizationFilter.class);
        // CSRF protection remains enabled for login, logout and every modifying action.
        return http.build();
    }
}
