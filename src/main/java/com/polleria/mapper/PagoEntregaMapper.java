package com.polleria.mapper;

import com.polleria.dto.response.EntregaResponse;
import com.polleria.dto.response.PagoResponse;
import com.polleria.model.Entrega;
import com.polleria.model.Pago;
import com.polleria.model.Pedido;
import com.polleria.model.Usuario;
import org.springframework.stereotype.Component;

@Component
public class PagoEntregaMapper {

    public PagoResponse toPagoResponse(Pago pago) {
        if (pago == null) {
            return null;
        }
        Pedido pedido = pago.getPedido();
        Usuario cajero = pago.getCajeroUsuario();
        String nombreCajero = cajero != null
                ? (cajero.getNombres() + " " + cajero.getApellidos()).trim()
                : null;

        return new PagoResponse(
                pago.getId(),
                pedido != null ? pedido.getId() : null,
                pedido != null ? pedido.getNumeroPedido() : null,
                cajero != null ? cajero.getId() : null,
                nombreCajero,
                pago.getMetodoPago(),
                pago.getEstado(),
                pago.getMonto(),
                pago.getMontoRecibido(),
                pago.getVuelto(),
                pago.getReferenciaTransaccion(),
                pago.getFechaPago()
        );
    }

    public EntregaResponse toEntregaResponse(Entrega entrega) {
        if (entrega == null) {
            return null;
        }
        Pedido pedido = entrega.getPedido();
        Usuario repartidor = entrega.getRepartidor();
        String nombreRepartidor = repartidor != null
                ? (repartidor.getNombres() + " " + repartidor.getApellidos()).trim()
                : null;

        return new EntregaResponse(
                entrega.getId(),
                pedido != null ? pedido.getId() : null,
                pedido != null ? pedido.getNumeroPedido() : null,
                repartidor != null ? repartidor.getId() : null,
                nombreRepartidor,
                entrega.getDireccionEntrega(),
                entrega.getReferenciaDireccion(),
                entrega.getTelefonoDestinatario(),
                entrega.getEstadoEntrega(),
                entrega.getHoraAsignacion(),
                entrega.getHoraSalida(),
                entrega.getHoraEntregaReal(),
                entrega.getObservacionesEntrega()
        );
    }
}

