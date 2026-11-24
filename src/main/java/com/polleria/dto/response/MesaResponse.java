package com.polleria.dto.response;

import com.polleria.enums.EstadoMesa;

public record MesaResponse(
        Long id,
        String numero,
        Integer capacidad,
        String ubicacion,
        EstadoMesa estado,
        Boolean activa
) {
}

