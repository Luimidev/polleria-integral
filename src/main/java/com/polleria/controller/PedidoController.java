package com.polleria.controller;

import com.polleria.dto.request.CambioEstadoPedidoRequest;
import com.polleria.dto.request.PedidoRequest;
import com.polleria.dto.response.ApiResponse;
import com.polleria.dto.response.HistorialPedidoResponse;
import com.polleria.dto.response.PedidoResponse;
import com.polleria.enums.EstadoPedido;
import com.polleria.enums.TipoPedido;
import com.polleria.service.PedidoService;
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
@RequestMapping("/api/pedidos")
public class PedidoController {

    private final PedidoService pedidoService;

    public PedidoController(PedidoService pedidoService) {
        this.pedidoService = pedidoService;
    }

    @GetMapping("/mis-pedidos")
    @PreAuthorize("hasAnyRole('CLIENTE', 'MOZO', 'ADMIN')")
    public ResponseEntity<ApiResponse<List<PedidoResponse>>> listarMisPedidos() {
        return ResponseEntity.ok(ApiResponse.ok(pedidoService.listarMisPedidos()));
    }

    @GetMapping("/mesa/{mesaId}/activos")
    @PreAuthorize("hasAnyRole('ADMIN', 'MOZO')")
    public ResponseEntity<ApiResponse<List<PedidoResponse>>> listarActivosPorMesa(
            @PathVariable Long mesaId) {
        return ResponseEntity.ok(ApiResponse.ok(pedidoService.listarActivosPorMesa(mesaId)));
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'MOZO', 'COCINERO', 'REPARTIDOR')")
    public ResponseEntity<ApiResponse<List<PedidoResponse>>> listarPedidos(
            @RequestParam(name = "estado", required = false) EstadoPedido estado,
            @RequestParam(name = "tipoPedido", required = false) TipoPedido tipoPedido) {
        return ResponseEntity.ok(ApiResponse.ok(pedidoService.listarPedidos(estado, tipoPedido)));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'MOZO', 'COCINERO', 'REPARTIDOR', 'CLIENTE')")
    public ResponseEntity<ApiResponse<PedidoResponse>> obtenerPorId(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.ok(pedidoService.obtenerPorId(id)));
    }

    @GetMapping("/{id}/historial")
    @PreAuthorize("hasAnyRole('ADMIN', 'MOZO', 'COCINERO', 'REPARTIDOR', 'CLIENTE')")
    public ResponseEntity<ApiResponse<List<HistorialPedidoResponse>>> listarHistorialPorPedido(
            @PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.ok(pedidoService.listarHistorialPorPedido(id)));
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('CLIENTE', 'MOZO', 'ADMIN')")
    public ResponseEntity<ApiResponse<PedidoResponse>> crear(
            @Valid @RequestBody PedidoRequest request) {
        PedidoResponse creado = pedidoService.crear(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Pedido registrado exitosamente", creado));
    }

    @PatchMapping("/{id}/estado")
    @PreAuthorize("hasAnyRole('ADMIN', 'MOZO', 'COCINERO', 'REPARTIDOR', 'CLIENTE')")
    public ResponseEntity<ApiResponse<PedidoResponse>> cambiarEstado(
            @PathVariable Long id,
            @Valid @RequestBody CambioEstadoPedidoRequest request) {
        PedidoResponse actualizado = pedidoService.cambiarEstado(id, request);
        return ResponseEntity.ok(ApiResponse.ok("Estado del pedido actualizado", actualizado));
    }
}

