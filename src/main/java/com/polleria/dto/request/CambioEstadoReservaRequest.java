package com.polleria.dto.request;

import com.polleria.enums.EstadoReserva;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CambioEstadoReservaRequest(
        @NotNull(message = "El nuevo estado de la reserva es obligatorio")
        EstadoReserva estado,

        @Size(max = 300, message = "Las observaciones no pueden exceder los 300 caracteres")
        String observaciones
) {
}

