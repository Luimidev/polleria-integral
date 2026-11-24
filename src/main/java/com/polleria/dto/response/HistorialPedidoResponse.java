package com.polleria.dto.response;

import com.polleria.enums.EstadoPedido;

import java.time.OffsetDateTime;

public record HistorialPedidoResponse(
        Long id,
        EstadoPedido estadoAnterior,
        EstadoPedido estadoNuevo,
        Long usuarioResponsableId,
        String usuarioResponsableNombre,
        String comentario,
        OffsetDateTime fechaCambio
) {
}

