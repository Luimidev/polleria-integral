package com.polleria.dto.response;

import java.time.OffsetDateTime;

public record CategoriaResponse(
        Long id,
        String nombre,
        String descripcion,
        Integer ordenVisual,
        Boolean activa,
        OffsetDateTime creadoEn
) {
}

