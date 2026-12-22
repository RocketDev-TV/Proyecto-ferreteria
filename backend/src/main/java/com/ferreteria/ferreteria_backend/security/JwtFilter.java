package com.ferreteria.ferreteria_backend.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

@Component
public class JwtFilter extends OncePerRequestFilter {

    @Autowired
    private JwtUtil jwtUtil;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {

        String authHeader = request.getHeader("Authorization");

        if (authHeader != null && authHeader.startsWith("Bearer ")) {
            String token = authHeader.substring(7).trim();
            try {
                Claims claims = jwtUtil.extraerClaims(token);
                String username = claims.getSubject();
                String rol = claims.get("rol", String.class);

                if (username != null
                        && rol != null
                        && !rol.isBlank()
                        && SecurityContextHolder.getContext().getAuthentication() == null) {

                    String rolNormalizado = rol.trim().toUpperCase();
                    if (rolNormalizado.startsWith("ROLE_")) {
                        rolNormalizado = rolNormalizado.substring(5);
                    }

                    var authorities = List.of(new SimpleGrantedAuthority("ROLE_" + rolNormalizado));
                    UsernamePasswordAuthenticationToken authToken =
                            new UsernamePasswordAuthenticationToken(username, null, authorities);
                    SecurityContextHolder.getContext().setAuthentication(authToken);
                }
            } catch (ExpiredJwtException e) {
                request.setAttribute("jwtError", "Tu sesión expiró. Inicia sesión nuevamente.");
            } catch (JwtException | IllegalArgumentException e) {
                request.setAttribute("jwtError", "Token de autenticación inválido.");
            }
        }

        chain.doFilter(request, response);
    }
}