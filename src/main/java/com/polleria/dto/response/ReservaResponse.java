package com.polleria.dto.response;

import com.polleria.enums.EstadoReserva;

import java.time.OffsetDateTime;

public record ReservaResponse(
        Long id,
        String codigoReserva,
        Long clienteId,
        String clienteNombreCompleto,
        String clienteTelefono,
        Long mesaId,
        String mesaNumero,
        Integer mesaCapacidad,
        String mesaUbicacion,
        OffsetDateTime fechaHoraReserva,
        Integer duracionEstimadaMin,
        Integer cantidadPersonas,
        EstadoReserva estado,
        String observaciones,
        OffsetDateTime creadoEn,
        OffsetDateTime actualizadoEn
) {
}

