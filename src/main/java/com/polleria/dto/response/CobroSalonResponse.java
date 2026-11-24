package com.polleria.dto.response;

import com.polleria.enums.MetodoPago;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record CobroSalonResponse(UUID operacionId, Long atencionId, MetodoPago metodoPago,
        BigDecimal monto, BigDecimal montoRecibido, BigDecimal vuelto,
        List<PagoResponse> pagos, AtencionMesaResponse cuenta) {}
