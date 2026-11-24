package com.polleria.dto.response;

import com.polleria.enums.EstadoPedido;
import com.polleria.enums.TipoPedido;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

public record PedidoResponse(
        Long id,
        String numeroPedido,
        TipoPedido tipoPedido,
        EstadoPedido estado,
        Long clienteId,
        String clienteNombreCompleto,
        String clienteTelefono,
        String nombreClienteEventual,
        Long mozoId,
        String mozoNombreCompleto,
        Long mesaId,
        String mesaNumero,
        Long reservaId,
        String codigoReserva,
        BigDecimal subtotal,
        BigDecimal descuento,
        BigDecimal costoEnvio,
        BigDecimal total,
        Boolean pagadoCompletamente,
        String observacionesGenerales,
        OffsetDateTime creadoEn,
        OffsetDateTime actualizadoEn,
        List<DetallePedidoResponse> detalles,
        List<PagoResponse> pagos,
        List<HistorialPedidoResponse> historial,
        EntregaResponse entrega,
        Long atencionId
) {
}

