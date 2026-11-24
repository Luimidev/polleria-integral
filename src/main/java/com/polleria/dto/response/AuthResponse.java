package com.polleria.dto.response;

import com.polleria.enums.NombreRol;

public record AuthResponse(
        Long id,
        String nombres,
        String apellidos,
        String nombreCompleto,
        String email,
        String telefono,
        String direccion,
        NombreRol rol,
        String rutaDestino
) {
}

