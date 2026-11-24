package com.polleria.dto.response;

import com.polleria.enums.EstadoPago;
import com.polleria.enums.MetodoPago;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

public record PagoResponse(
        Long id,
        Long pedidoId,
        String numeroPedido,
        Long cajeroUsuarioId,
        String cajeroNombreCompleto,
        MetodoPago metodoPago,
        EstadoPago estado,
        BigDecimal monto,
        BigDecimal montoRecibido,
        BigDecimal vuelto,
        String referenciaTransaccion,
        OffsetDateTime fechaPago
) {
}

