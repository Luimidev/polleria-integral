package com.polleria.dto.response;

import com.polleria.enums.EstadoEntrega;

import java.time.OffsetDateTime;

public record EntregaResponse(
        Long id,
        Long pedidoId,
        String numeroPedido,
        Long repartidorId,
        String repartidorNombreCompleto,
        String direccionEntrega,
        String referenciaDireccion,
        String telefonoDestinatario,
        EstadoEntrega estadoEntrega,
        OffsetDateTime horaAsignacion,
        OffsetDateTime horaSalida,
        OffsetDateTime horaEntregaReal,
        String observacionesEntrega
) {
}

