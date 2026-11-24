package com.polleria.dto.response;

import java.math.BigDecimal;

public record DetallePedidoResponse(
        Long id,
        Long productoId,
        String productoCodigo,
        Long promocionId,
        String promocionCodigo,
        String descripcionItem,
        Integer cantidad,
        BigDecimal precioUnitario,
        BigDecimal subtotal,
        String notasCocina
) {
}

