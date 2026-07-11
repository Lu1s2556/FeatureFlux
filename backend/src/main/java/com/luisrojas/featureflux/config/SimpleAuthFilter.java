package com.luisrojas.featureflux.config;

import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;

import java.io.IOException;

/**
 * 👱‍♀️ Ponytail mode: Minimum viable authentication. 
 * Sin Spring Security ni JWTs complejos. Un simple filtro para proteger index.html y la API.
 */
@Component
public class SimpleAuthFilter implements Filter {

    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        
        HttpServletRequest req = (HttpServletRequest) request;
        HttpServletResponse res = (HttpServletResponse) response;
        String path = req.getRequestURI();

        // Permitir assets estáticos públicos y el endpoint de login
        if (path.contains("login.html") || path.endsWith(".css") || path.equals("/api/auth/login") || path.equals("/error")) {
            chain.doFilter(request, response);
            return;
        }

        // Chequear autenticación (usando la sesión básica de Servlet)
        if (req.getSession().getAttribute("authenticated") == null) {
            // Redirigir al login si intenta entrar por navegador a HTML o raíz
            if (path.endsWith(".html") || path.equals("/") || path.startsWith("/dashboard")) {
                res.sendRedirect("/dashboard/login.html");
            } else {
                res.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            }
            return;
        }

        chain.doFilter(request, response);
    }
}
