package com.polleria.dto.response;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

public record ProductoResponse(
        Long id,
        Long categoriaId,
        String categoriaNombre,
        String codigo,
        String nombre,
        String descripcion,
        BigDecimal precio,
        Integer stockDiario,
        Integer tiempoPreparacionMin,
        String imagenUrl,
        Boolean disponible,
        OffsetDateTime creadoEn,
        OffsetDateTime actualizadoEn
) {
}

