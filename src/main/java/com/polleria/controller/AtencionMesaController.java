package com.polleria.controller;

import com.polleria.dto.request.*;
import com.polleria.dto.response.*;
import com.polleria.service.AtencionMesaService;
import jakarta.validation.Valid;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/atenciones")
@PreAuthorize("hasAnyRole('ADMIN','MOZO','CAJERO')")
public class AtencionMesaController {
    private final AtencionMesaService servicio;
    public AtencionMesaController(AtencionMesaService servicio) { this.servicio = servicio; }
    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN','MOZO')")
    public ResponseEntity<ApiResponse<AtencionMesaResponse>> abrir(@Valid @RequestBody AbrirAtencionRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(servicio.abrir(request)));
    }
    @GetMapping("/mesa/{mesaId}/vigente")
    public ApiResponse<AtencionMesaResponse> vigente(@PathVariable Long mesaId) { return ApiResponse.ok(servicio.vigente(mesaId)); }
    @GetMapping("/{id}")
    public ApiResponse<AtencionMesaResponse> consultar(@PathVariable Long id) { return ApiResponse.ok(servicio.consultar(id)); }
    @GetMapping("/{id}/cuenta")
    public ApiResponse<AtencionMesaResponse> cuenta(@PathVariable Long id) { return ApiResponse.ok(servicio.consultar(id)); }
    @PostMapping("/{id}/solicitar-cuenta")
    @PreAuthorize("hasAnyRole('ADMIN','MOZO')")
    public ApiResponse<AtencionMesaResponse> solicitar(@PathVariable Long id) { return ApiResponse.ok(servicio.solicitarCuenta(id)); }
    @PostMapping("/{id}/reabrir")
    @PreAuthorize("hasAnyRole('ADMIN','MOZO')")
    public ApiResponse<AtencionMesaResponse> reabrir(@PathVariable Long id, @Valid @RequestBody ReabrirAtencionRequest request) {
        return ApiResponse.ok(servicio.reabrir(id, request.motivo()));
    }
    @PostMapping("/{id}/cancelar")
    @PreAuthorize("hasAnyRole('ADMIN','MOZO')")
    public ApiResponse<AtencionMesaResponse> cancelar(@PathVariable Long id) { return ApiResponse.ok(servicio.cancelar(id)); }
    @PostMapping("/{id}/cerrar")
    @PreAuthorize("hasRole('CAJERO')")
    public ApiResponse<AtencionMesaResponse> cerrar(@PathVariable Long id) { return ApiResponse.ok(servicio.cerrar(id)); }
}
