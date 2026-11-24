package com.polleria.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record PromocionRequest(
        @NotBlank(message = "El código de la promoción es obligatorio")
        @Size(max = 30, message = "El código no puede exceder 30 caracteres")
        String codigo,

        @NotBlank(message = "El nombre de la promoción es obligatorio")
        @Size(max = 120, message = "El nombre no puede exceder 120 caracteres")
        String nombre,

        @NotBlank(message = "La descripción de la promoción es obligatoria")
        @Size(max = 2000, message = "La descripción no puede exceder 2000 caracteres")
        String descripcion,

        @NotNull(message = "El precio promocional es obligatorio")
        @DecimalMin(value = "0.01", message = "El precio promocional debe ser mayor a cero")
        BigDecimal precioPromocional,

        @NotNull(message = "La fecha de inicio es obligatoria")
        LocalDate fechaInicio,

        @NotNull(message = "La fecha de fin es obligatoria")
        LocalDate fechaFin,

        @Size(max = 500, message = "La URL de la imagen no puede exceder 500 caracteres")
        String imagenUrl,

        Boolean activa,

        @NotEmpty(message = "La promoción debe incluir al menos un producto")
        @Valid
        List<PromocionProductoItemRequest> items
) {
}

