package com.polleria.dto.response;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

public record PromocionResponse(
        Long id,
        String codigo,
        String nombre,
        String descripcion,
        BigDecimal precioPromocional,
        BigDecimal precioRegularReferencial,
        BigDecimal ahorroEstimado,
        LocalDate fechaInicio,
        LocalDate fechaFin,
        String imagenUrl,
        Boolean activa,
        Boolean vigenteHoy,
        OffsetDateTime creadoEn,
        List<PromocionProductoResponse> items
) {
}

