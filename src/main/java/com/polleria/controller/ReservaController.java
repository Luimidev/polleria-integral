package com.polleria.controller;

import com.polleria.dto.request.CambioEstadoReservaRequest;
import com.polleria.dto.request.ReservaRequest;
import com.polleria.dto.response.ApiResponse;
import com.polleria.dto.response.ReservaResponse;
import com.polleria.enums.EstadoReserva;
import com.polleria.service.ReservaService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/reservas")
public class ReservaController {

    private final ReservaService reservaService;

    public ReservaController(ReservaService reservaService) {
        this.reservaService = reservaService;
    }

    @GetMapping("/mis-reservas")
    @PreAuthorize("hasAnyRole('CLIENTE', 'MOZO', 'ADMIN')")
    public ResponseEntity<ApiResponse<List<ReservaResponse>>> listarMisReservas() {
        return ResponseEntity.ok(ApiResponse.ok(reservaService.listarMisReservas()));
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'MOZO')")
    public ResponseEntity<ApiResponse<List<ReservaResponse>>> listarTodas(
            @RequestParam(name = "estado", required = false) EstadoReserva estado) {
        return ResponseEntity.ok(ApiResponse.ok(reservaService.listarTodas(estado)));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'MOZO', 'CLIENTE')")
    public ResponseEntity<ApiResponse<ReservaResponse>> obtenerPorId(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.ok(reservaService.obtenerPorId(id)));
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('CLIENTE', 'MOZO', 'ADMIN')")
    public ResponseEntity<ApiResponse<ReservaResponse>> crear(
            @Valid @RequestBody ReservaRequest request) {
        ReservaResponse creada = reservaService.crear(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Reserva registrada exitosamente", creada));
    }

    @PatchMapping("/{id}/estado")
    @PreAuthorize("hasAnyRole('ADMIN', 'MOZO', 'CLIENTE')")
    public ResponseEntity<ApiResponse<ReservaResponse>> cambiarEstado(
            @PathVariable Long id,
            @Valid @RequestBody CambioEstadoReservaRequest request) {
        ReservaResponse actualizada = reservaService.cambiarEstado(id, request);
        return ResponseEntity.ok(ApiResponse.ok("Estado de la reserva actualizado", actualizada));
    }
}

