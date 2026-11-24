package com.polleria.mapper;

import com.polleria.dto.response.DetallePedidoResponse;
import com.polleria.dto.response.HistorialPedidoResponse;
import com.polleria.dto.response.PagoResponse;
import com.polleria.dto.response.PedidoResponse;
import com.polleria.enums.EstadoPago;
import com.polleria.model.DetallePedido;
import com.polleria.model.HistorialPedido;
import com.polleria.model.Mesa;
import com.polleria.model.Pago;
import com.polleria.model.Pedido;
import com.polleria.model.Producto;
import com.polleria.model.Promocion;
import com.polleria.model.Reserva;
import com.polleria.model.Usuario;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.List;

@Component
public class PedidoMapper {

    private final PagoEntregaMapper pagoEntregaMapper;

    public PedidoMapper(PagoEntregaMapper pagoEntregaMapper) {
        this.pagoEntregaMapper = pagoEntregaMapper;
    }

    public DetallePedidoResponse toDetallePedidoResponse(DetallePedido detalle) {
        if (detalle == null) {
            return null;
        }
        Producto prod = detalle.getProducto();
        Promocion promo = detalle.getPromocion();

        return new DetallePedidoResponse(
                detalle.getId(),
                prod != null ? prod.getId() : null,
                prod != null ? prod.getCodigo() : null,
                promo != null ? promo.getId() : null,
                promo != null ? promo.getCodigo() : null,
                detalle.getDescripcionItem(),
                detalle.getCantidad(),
                detalle.getPrecioUnitario(),
                detalle.getSubtotal(),
                detalle.getNotasCocina()
        );
    }

    public HistorialPedidoResponse toHistorialPedidoResponse(HistorialPedido historial) {
        if (historial == null) {
            return null;
        }
        Usuario responsable = historial.getUsuarioResponsable();
        String nombreResponsable = responsable != null
                ? (responsable.getNombres() + " " + responsable.getApellidos()).trim()
                : "Sistema";

        return new HistorialPedidoResponse(
                historial.getId(),
                historial.getEstadoAnterior(),
                historial.getEstadoNuevo(),
                responsable != null ? responsable.getId() : null,
                nombreResponsable,
                historial.getComentario(),
                historial.getFechaCambio()
        );
    }

    public PedidoResponse toPedidoResponse(Pedido pedido) {
        if (pedido == null) {
            return null;
        }
        List<DetallePedido> detalles = pedido.getDetalles() != null ? pedido.getDetalles() : Collections.emptyList();
        List<Pago> pagos = pedido.getPagos() != null ? pedido.getPagos() : Collections.emptyList();
        List<HistorialPedido> historial = pedido.getHistorial() != null ? pedido.getHistorial() : Collections.emptyList();

        return toPedidoResponse(pedido, detalles, pagos, historial);
    }

    public PedidoResponse toPedidoResponse(
            Pedido pedido,
            List<DetallePedido> detalles,
            List<Pago> pagos,
            List<HistorialPedido> historial) {
        if (pedido == null) {
            return null;
        }
        Usuario cliente = pedido.getCliente();
        Usuario mozo = pedido.getMozo();
        Mesa mesa = pedido.getMesa();
        Reserva reserva = pedido.getReserva();

        String nombreCliente = cliente != null
                ? (cliente.getNombres() + " " + cliente.getApellidos()).trim()
                : pedido.getNombreClienteEventual();

        String nombreMozo = mozo != null
                ? (mozo.getNombres() + " " + mozo.getApellidos()).trim()
                : null;

        List<DetallePedidoResponse> detallesDto = detalles != null
                ? detalles.stream().map(this::toDetallePedidoResponse).toList()
                : Collections.emptyList();

        List<PagoResponse> pagosDto = pagos != null
                ? pagos.stream().map(pagoEntregaMapper::toPagoResponse).toList()
                : Collections.emptyList();

        List<HistorialPedidoResponse> historialDto = historial != null
                ? historial.stream().map(this::toHistorialPedidoResponse).toList()
                : Collections.emptyList();

        BigDecimal totalPagado = pagos != null
                ? pagos.stream()
                        .filter(p -> p.getEstado() == EstadoPago.COMPLETADO && p.getMonto() != null)
                        .map(Pago::getMonto)
                        .reduce(BigDecimal.ZERO, BigDecimal::add)
                : BigDecimal.ZERO;

        boolean pagadoCompletamente = pedido.getTotal() != null
                && totalPagado.compareTo(pedido.getTotal()) >= 0
                && pedido.getTotal().compareTo(BigDecimal.ZERO) > 0;

        return new PedidoResponse(
                pedido.getId(),
                pedido.getNumeroPedido(),
                pedido.getTipoPedido(),
                pedido.getEstado(),
                cliente != null ? cliente.getId() : null,
                nombreCliente,
                cliente != null ? cliente.getTelefono() : null,
                pedido.getNombreClienteEventual(),
                mozo != null ? mozo.getId() : null,
                nombreMozo,
                mesa != null ? mesa.getId() : null,
                mesa != null ? mesa.getNumero() : null,
                reserva != null ? reserva.getId() : null,
                reserva != null ? reserva.getCodigoReserva() : null,
                pedido.getSubtotal(),
                pedido.getDescuento(),
                pedido.getCostoEnvio(),
                pedido.getTotal(),
                pagadoCompletamente,
                pedido.getObservacionesGenerales(),
                pedido.getCreadoEn(),
                pedido.getActualizadoEn(),
                detallesDto,
                pagosDto,
                historialDto,
                pagoEntregaMapper.toEntregaResponse(pedido.getEntrega()),
                pedido.getAtencion() != null ? pedido.getAtencion().getId() : null
        );
    }
}

