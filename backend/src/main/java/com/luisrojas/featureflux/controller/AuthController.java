package com.luisrojas.featureflux.controller;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Base64;

/**
 * 👱‍♀️ Ponytail mode: Controlador mínimo para login
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    @PostMapping("/login")
    public ResponseEntity<String> login(@RequestHeader(value = "Authorization", required = false) String authHeader, HttpServletRequest request) {
        if (authHeader != null && authHeader.startsWith("Basic ")) {
            try {
                String base64Credentials = authHeader.substring("Basic ".length());
                String credentials = new String(Base64.getDecoder().decode(base64Credentials));
                String[] values = credentials.split(":", 2);
                
                if (values.length == 2) {
                    String username = values[0];
                    String password = values[1];
                    
                    // Credenciales hardcoreadas (admin / admin123)
                    if ("admin".equals(username) && "admin123".equals(password)) {
                        request.getSession().setAttribute("authenticated", true);
                        return ResponseEntity.ok("Logged in");
                    }
                }
            } catch (Exception e) {
                // Ignore decoding errors
            }
        }
        return ResponseEntity.status(401).body("Unauthorized");
    }
    
    @PostMapping("/logout")
    public ResponseEntity<String> logout(HttpServletRequest request) {
        request.getSession().invalidate();
        return ResponseEntity.ok("Logged out");
    }
}
