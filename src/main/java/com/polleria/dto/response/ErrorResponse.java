package com.polleria.dto.response;

import java.time.OffsetDateTime;
import java.util.Map;

public record ErrorResponse(
        int codigoEstado,
        String error,
        String mensaje,
        String ruta,
        OffsetDateTime timestamp,
        Map<String, String> erroresValidacion
) {
    public static ErrorResponse of(int codigoEstado, String error, String mensaje, String ruta) {
        return new ErrorResponse(codigoEstado, error, mensaje, ruta, OffsetDateTime.now(), null);
    }

    public static ErrorResponse ofValidation(int codigoEstado, String error, String mensaje, String ruta, Map<String, String> erroresValidacion) {
        return new ErrorResponse(codigoEstado, error, mensaje, ruta, OffsetDateTime.now(), erroresValidacion);
    }
}

