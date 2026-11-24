package com.polleria.dto.request;

import com.polleria.enums.MetodoPago;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.util.UUID;

public record CobroSalonRequest(
        @NotNull UUID operacionId,
        @NotNull MetodoPago metodoPago,
        @NotNull @DecimalMin("0.01") @Digits(integer=8,fraction=2) BigDecimal monto,
        @DecimalMin("0.01") @Digits(integer=8,fraction=2) BigDecimal montoRecibido,
        @Size(max=80) String referenciaTransaccion,
        @NotNull @AssertTrue(message="Confirme manualmente la recepcion del pago") Boolean confirmado
) {}
