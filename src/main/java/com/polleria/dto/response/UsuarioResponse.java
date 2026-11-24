package com.polleria.dto.response;

import com.polleria.enums.NombreRol;

import java.time.OffsetDateTime;

public record UsuarioResponse(
        Long id,
        NombreRol rol,
        String nombres,
        String apellidos,
        String nombreCompleto,
        String dni,
        String email,
        String telefono,
        String direccion,
        Boolean activo,
        OffsetDateTime creadoEn,
        OffsetDateTime actualizadoEn
) {
}

