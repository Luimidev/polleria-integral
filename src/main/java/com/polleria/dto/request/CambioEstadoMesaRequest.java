package com.polleria.dto.request;

import com.polleria.enums.EstadoMesa;
import jakarta.validation.constraints.NotNull;

public record CambioEstadoMesaRequest(
        @NotNull(message = "El nuevo estado de la mesa es obligatorio")
        EstadoMesa estado
) {
}

