package com.polleria.dto.request;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record PromocionProductoItemRequest(
        @NotNull(message = "El identificador del producto es obligatorio")
        Long productoId,

        @NotNull(message = "La cantidad del producto en la promoción es obligatoria")
        @Min(value = 1, message = "La cantidad mínima es 1")
        Integer cantidad
) {
}

