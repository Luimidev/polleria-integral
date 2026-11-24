package com.polleria.controller;

import com.polleria.dto.request.CambioEstadoMesaRequest;
import com.polleria.dto.request.MesaRequest;
import com.polleria.dto.response.ApiResponse;
import com.polleria.dto.response.MesaResponse;
import com.polleria.service.MesaService;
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
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/mesas")
public class MesaController {

    private final MesaService mesaService;

    public MesaController(MesaService mesaService) {
        this.mesaService = mesaService;
    }

    @GetMapping("/disponibles")
    public ResponseEntity<ApiResponse<List<MesaResponse>>> listarDisponibles() {
        return ResponseEntity.ok(ApiResponse.ok(mesaService.listarDisponibles()));
    }

    @GetMapping("/activas")
    @PreAuthorize("hasAnyRole('ADMIN', 'MOZO', 'CLIENTE', 'CAJERO')")
    public ResponseEntity<ApiResponse<List<MesaResponse>>> listarActivas() {
        return ResponseEntity.ok(ApiResponse.ok(mesaService.listarActivas()));
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'MOZO')")
    public ResponseEntity<ApiResponse<List<MesaResponse>>> listarTodas() {
        return ResponseEntity.ok(ApiResponse.ok(mesaService.listarTodas()));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'MOZO')")
    public ResponseEntity<ApiResponse<MesaResponse>> obtenerPorId(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.ok(mesaService.obtenerPorId(id)));
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<MesaResponse>> crear(@Valid @RequestBody MesaRequest request) {
        MesaResponse creada = mesaService.crear(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Mesa creada exitosamente", creada));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<MesaResponse>> actualizar(
            @PathVariable Long id,
            @Valid @RequestBody MesaRequest request) {
        MesaResponse actualizada = mesaService.actualizar(id, request);
        return ResponseEntity.ok(ApiResponse.ok("Mesa actualizada exitosamente", actualizada));
    }

    @PatchMapping("/{id}/estado")
    @PreAuthorize("hasAnyRole('ADMIN', 'MOZO')")
    public ResponseEntity<ApiResponse<MesaResponse>> cambiarEstado(
            @PathVariable Long id,
            @Valid @RequestBody CambioEstadoMesaRequest request) {
        MesaResponse actualizada = mesaService.cambiarEstado(id, request.estado());
        return ResponseEntity.ok(ApiResponse.ok("Estado de la mesa actualizado", actualizada));
    }
}

