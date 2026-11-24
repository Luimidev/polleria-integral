package com.polleria.security;

import com.polleria.exception.BusinessRuleException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.util.Optional;

@Component
public class SecurityUtils {

    public Optional<CustomUserDetails> obtenerUsuarioActualOpcional() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            return Optional.empty();
        }
        Object principal = authentication.getPrincipal();
        if (principal instanceof CustomUserDetails userDetails) {
            return Optional.of(userDetails);
        }
        return Optional.empty();
    }

    public CustomUserDetails obtenerUsuarioActual() {
        return obtenerUsuarioActualOpcional()
                .orElseThrow(() -> new BusinessRuleException("No hay una sesión de usuario autenticada activa."));
    }
}

