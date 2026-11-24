package com.polleria.dto.response;

import com.polleria.enums.NombreRol;

public record RolResponse(
        Long id,
        NombreRol nombre,
        String descripcion
) {
}

