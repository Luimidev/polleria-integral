package com.polleria.dto.request;

import com.polleria.enums.EstadoPedido;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CambioEstadoPedidoRequest(
        @NotNull(message = "El nuevo estado del pedido es obligatorio")
        EstadoPedido estadoNuevo,

        @Size(max = 255, message = "El comentario no puede superar los 255 caracteres")
        String comentario
) {
}

