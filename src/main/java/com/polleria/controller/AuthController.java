package com.polleria.controller;

import com.polleria.dto.request.LoginRequest;
import com.polleria.dto.request.RegistroClienteRequest;
import com.polleria.dto.response.ApiResponse;
import com.polleria.dto.response.AuthResponse;
import com.polleria.service.AuthService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @GetMapping("/csrf")
    public ResponseEntity<ApiResponse<Map<String, String>>> obtenerTokenCsrf(CsrfToken csrfToken) {
        String token = csrfToken != null ? csrfToken.getToken() : "";
        String headerName = csrfToken != null ? csrfToken.getHeaderName() : "X-XSRF-TOKEN";
        return ResponseEntity.ok(ApiResponse.ok(
                "Token CSRF generado",
                Map.of("token", token, "headerName", headerName)
        ));
    }

    @PostMapping("/login")
    public ResponseEntity<ApiResponse<AuthResponse>> login(
            @Valid @RequestBody LoginRequest request,
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse) {
        AuthResponse auth = authService.login(request, httpRequest, httpResponse);
        return ResponseEntity.ok(ApiResponse.ok("Inicio de sesión exitoso", auth));
    }

    @PostMapping("/registro-cliente")
    public ResponseEntity<ApiResponse<AuthResponse>> registrarCliente(
            @Valid @RequestBody RegistroClienteRequest request,
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse) {
        AuthResponse auth = authService.registrarCliente(request, httpRequest, httpResponse);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Cuenta de cliente creada exitosamente", auth));
    }

    @GetMapping("/me")
    public ResponseEntity<ApiResponse<AuthResponse>> obtenerSesionActual() {
        try {
            AuthResponse auth = authService.obtenerSesionActual();
            return ResponseEntity.ok(ApiResponse.ok("Sesión activa", auth));
        } catch (Exception ex) {
            throw new AuthenticationCredentialsNotFoundException("No hay una sesión autenticada activa.");
        }
    }

    @PostMapping("/logout")
    public ResponseEntity<ApiResponse<Void>> logout(
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse) {
        authService.logout(httpRequest, httpResponse);
        return ResponseEntity.ok(ApiResponse.ok("Sesión cerrada correctamente", null));
    }
}

