package com.polleria.dto.request;

import com.polleria.enums.EstadoMesa;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record MesaRequest(
        @NotBlank(message = "El número o código de mesa es obligatorio")
        @Size(max = 15, message = "El número de mesa no puede superar los 15 caracteres")
        String numero,

        @NotNull(message = "La capacidad de la mesa es obligatoria")
        @Min(value = 1, message = "La capacidad debe ser de al menos 1 persona")
        Integer capacidad,

        @Size(max = 50, message = "La ubicación no puede superar los 50 caracteres")
        String ubicacion,

        EstadoMesa estado,

        Boolean activa
) {
}

