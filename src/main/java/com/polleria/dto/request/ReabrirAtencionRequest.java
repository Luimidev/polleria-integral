package com.polleria.dto.request;
import jakarta.validation.constraints.*;
public record ReabrirAtencionRequest(@NotBlank @Size(max = 250) String motivo) {}