package com.polleria.dto.request;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record DetallePedidoRequest(
        Long productoId,

        Long promocionId,

        @NotNull(message = "La cantidad del ítem es obligatoria")
        @Min(value = 1, message = "La cantidad debe ser al menos 1 unidad")
        Integer cantidad,

        @Size(max = 250, message = "Las notas de cocina no pueden exceder los 250 caracteres")
        String notasCocina
) {
}

