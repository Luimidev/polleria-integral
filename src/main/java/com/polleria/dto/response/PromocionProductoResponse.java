package com.polleria.dto.response;

import java.math.BigDecimal;

public record PromocionProductoResponse(
        Long id,
        Long productoId,
        String productoCodigo,
        String productoNombre,
        BigDecimal productoPrecioUnitario,
        Integer cantidad
) {
}

