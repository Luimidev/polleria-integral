package com.polleria.dto.request;

import jakarta.validation.constraints.NotNull;

public record CambioEstadoUsuarioRequest(
        @NotNull(message = "El estado activo es obligatorio")
        Boolean activo
) {
}

