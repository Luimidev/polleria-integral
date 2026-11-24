package com.polleria.dto.response;
import com.polleria.enums.EstadoAtencion;
import com.polleria.enums.EstadoPedido;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

public record AtencionMesaResponse(Long id, Long mesaId, String mesaNumero, Long mozoId,
        Long reservaId, EstadoAtencion estado, OffsetDateTime abiertaEn,
        OffsetDateTime cuentaSolicitadaEn, OffsetDateTime reabiertaEn, String motivoReapertura,
        OffsetDateTime finalizadaEn, BigDecimal consumo, BigDecimal pagosCompletados,
        BigDecimal saldoPendiente, List<PedidoCuenta> pedidos) {
    public record PedidoCuenta(Long id, String numeroPedido, EstadoPedido estado,
            BigDecimal total, BigDecimal pagado, BigDecimal saldo) {}
}