package com.polleria.dto.request;
import jakarta.validation.constraints.NotNull;
public record AbrirAtencionRequest(@NotNull Long mesaId, Long mozoId, Long reservaId) {}