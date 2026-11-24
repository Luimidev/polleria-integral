package com.polleria.controller;

import com.polleria.dto.request.PagoRequest;
import com.polleria.dto.response.ApiResponse;
import com.polleria.dto.response.PagoResponse;
import com.polleria.service.PagoService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/pagos")
public class PagoController {

    private final PagoService pagoService;

    public PagoController(PagoService pagoService) {
        this.pagoService = pagoService;
    }

    @GetMapping("/pedido/{pedidoId}")
    @PreAuthorize("hasAnyRole('ADMIN', 'MOZO', 'CLIENTE')")
    public ResponseEntity<ApiResponse<List<PagoResponse>>> listarPorPedido(
            @PathVariable Long pedidoId) {
        return ResponseEntity.ok(ApiResponse.ok(pagoService.listarPorPedido(pedidoId)));
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'MOZO')")
    public ResponseEntity<ApiResponse<List<PagoResponse>>> listarTodos() {
        return ResponseEntity.ok(ApiResponse.ok(pagoService.listarTodos()));
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'MOZO', 'CLIENTE')")
    public ResponseEntity<ApiResponse<PagoResponse>> registrarPago(
            @Valid @RequestBody PagoRequest request) {
        PagoResponse registrado = pagoService.registrarPago(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Pago registrado exitosamente", registrado));
    }
}

