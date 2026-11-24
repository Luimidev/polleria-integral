package com.polleria.dto.request;

import com.polleria.enums.NombreRol;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record UsuarioRequest(
        @NotNull(message = "El rol del usuario es obligatorio")
        NombreRol rol,

        @NotBlank(message = "Los nombres son obligatorios")
        @Size(max = 80, message = "Los nombres no pueden exceder 80 caracteres")
        String nombres,

        @NotBlank(message = "Los apellidos son obligatorios")
        @Size(max = 80, message = "Los apellidos no pueden exceder 80 caracteres")
        String apellidos,

        @Size(min = 8, max = 15, message = "El documento debe tener entre 8 y 15 caracteres")
        String dni,

        @NotBlank(message = "El correo electrónico es obligatorio")
        @Email(message = "El formato del correo electrónico no es válido")
        @Size(max = 120, message = "El correo no puede exceder 120 caracteres")
        String email,

        @NotBlank(message = "El teléfono es obligatorio")
        @Pattern(regexp = "^[0-9+\\-\\s]{7,20}$", message = "El teléfono debe contener entre 7 y 20 dígitos válidos")
        String telefono,

        @Size(max = 250, message = "La dirección no puede exceder 250 caracteres")
        String direccion,

        @Size(min = 6, max = 100, message = "La contraseña debe tener al menos 6 caracteres")
        String password,

        Boolean activo
) {
}

