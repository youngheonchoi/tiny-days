package com.tinydays.backend.security;

import com.tinydays.backend.service.auth.ClientAccountService;
import jakarta.servlet.*;
import jakarta.servlet.http.*;

import java.io.IOException;
import java.util.List;

import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.web.server.ResponseStatusException;

public class ClientSessionFilter extends OncePerRequestFilter {
    private final ClientAccountService accounts;

    public ClientSessionFilter(ClientAccountService accounts) {
        this.accounts = accounts;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain) throws ServletException, IOException {
        String header = req.getHeader("Authorization");
        if (header != null) {
            try {
                if (!header.startsWith("Bearer "))
                    throw new ResponseStatusException(org.springframework.http.HttpStatus.UNAUTHORIZED);
                var id = accounts.authenticate(header.substring(7));
                SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(id, null, List.of(new SimpleGrantedAuthority("ROLE_MEMBER"))));
            } catch (ResponseStatusException e) {
                res.setStatus(401);
                return;
            }
        }
        chain.doFilter(req, res);
    }
}
