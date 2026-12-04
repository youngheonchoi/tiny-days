package com.tinydays.backend.security;

import com.tinydays.backend.mapper.admin.AdminAccountRepository;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.*;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

public class AdminSessionFilter extends OncePerRequestFilter {
    private final AdminAccountRepository repository;

    public AdminSessionFilter(AdminAccountRepository repository) {
        this.repository = repository;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if ((path.equals("/admin") || path.startsWith("/admin/")) && authentication != null && authentication.isAuthenticated()
                && authentication.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN"))
                && !repository.existsByLoginIdAndActiveTrue(authentication.getName())) {
            var session = request.getSession(false);
            if (session != null) session.invalidate();
            SecurityContextHolder.clearContext();
            response.sendRedirect(request.getContextPath() + "/admin/login?expired");
            return;
        }
        chain.doFilter(request, response);
    }
}
