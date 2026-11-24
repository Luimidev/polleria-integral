package com.polleria.controller;

import com.polleria.dto.request.PromocionRequest;
import com.polleria.dto.response.ApiResponse;
import com.polleria.dto.response.PromocionResponse;
import com.polleria.service.PromocionService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/promociones")
public class PromocionController {

    private final PromocionService promocionService;

    public PromocionController(PromocionService promocionService) {
        this.promocionService = promocionService;
    }

    @GetMapping("/vigentes")
    public ResponseEntity<ApiResponse<List<PromocionResponse>>> listarVigentes() {
        return ResponseEntity.ok(ApiResponse.ok(promocionService.listarVigentes()));
    }

    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<List<PromocionResponse>>> listarTodas() {
        return ResponseEntity.ok(ApiResponse.ok(promocionService.listarTodas()));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<PromocionResponse>> obtenerPorId(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.ok(promocionService.obtenerPorId(id)));
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<PromocionResponse>> crear(
            @Valid @RequestBody PromocionRequest request) {
        PromocionResponse creada = promocionService.crear(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Promoción creada exitosamente", creada));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<PromocionResponse>> actualizar(
            @PathVariable Long id,
            @Valid @RequestBody PromocionRequest request) {
        PromocionResponse actualizada = promocionService.actualizar(id, request);
        return ResponseEntity.ok(ApiResponse.ok("Promoción actualizada exitosamente", actualizada));
    }

    @PatchMapping("/{id}/estado")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<PromocionResponse>> cambiarEstado(
            @PathVariable Long id,
            @RequestParam("activa") boolean activa) {
        PromocionResponse actualizada = promocionService.cambiarEstado(id, activa);
        return ResponseEntity.ok(ApiResponse.ok("Estado de la promoción actualizado", actualizada));
    }
}

