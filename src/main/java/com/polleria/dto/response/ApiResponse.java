package com.polleria.dto.response;

import java.time.OffsetDateTime;

public record ApiResponse<T>(
        boolean exito,
        String mensaje,
        T datos,
        OffsetDateTime timestamp
) {
    public static <T> ApiResponse<T> ok(String mensaje, T datos) {
        return new ApiResponse<>(true, mensaje, datos, OffsetDateTime.now());
    }

    public static <T> ApiResponse<T> ok(T datos) {
        return new ApiResponse<>(true, "Operación exitosa", datos, OffsetDateTime.now());
    }
}

