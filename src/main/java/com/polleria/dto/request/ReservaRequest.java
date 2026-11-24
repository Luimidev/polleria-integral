package com.polleria.dto.request;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.OffsetDateTime;

public record ReservaRequest(
        Long clienteId,

        @NotNull(message = "Debe seleccionar una mesa para la reserva")
        Long mesaId,

        @NotNull(message = "La fecha y hora de la reserva son obligatorias")
        OffsetDateTime fechaHoraReserva,

        @Min(value = 30, message = "La duración estimada debe ser de al menos 30 minutos")
        Integer duracionEstimadaMin,

        @NotNull(message = "La cantidad de personas es obligatoria")
        @Min(value = 1, message = "La reserva debe ser para al menos 1 persona")
        Integer cantidadPersonas,

        @Size(max = 300, message = "Las observaciones no pueden exceder los 300 caracteres")
        String observaciones
) {
}

