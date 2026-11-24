package com.polleria.dto.request;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record ProductoRequest(
        @NotNull(message = "La categoría es obligatoria")
        Long categoriaId,

        @NotBlank(message = "El código del producto es obligatorio")
        @Size(max = 30, message = "El código no puede exceder 30 caracteres")
        String codigo,

        @NotBlank(message = "El nombre del producto es obligatorio")
        @Size(max = 120, message = "El nombre no puede exceder 120 caracteres")
        String nombre,

        @Size(max = 2000, message = "La descripción no puede exceder 2000 caracteres")
        String descripcion,

        @NotNull(message = "El precio es obligatorio")
        @DecimalMin(value = "0.00", inclusive = true, message = "El precio no puede ser negativo")
        BigDecimal precio,

        @NotNull(message = "El stock diario es obligatorio")
        @Min(value = 0, message = "El stock diario no puede ser negativo")
        Integer stockDiario,

        @Min(value = 1, message = "El tiempo de preparación debe ser de al menos 1 minuto")
        Integer tiempoPreparacionMin,

        @Size(max = 500, message = "La URL de la imagen no puede exceder 500 caracteres")
        String imagenUrl,

        Boolean disponible
) {
}

