package com.polleria.dto.request;

import com.polleria.enums.TipoPedido;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.List;

public record PedidoRequest(
        @NotNull(message = "El tipo de pedido es obligatorio (SALON, RECOJO_TIENDA o DELIVERY)")
        TipoPedido tipoPedido,

        Long clienteId,

        @Size(max = 120, message = "El nombre del cliente eventual no puede superar los 120 caracteres")
        String nombreClienteEventual,

        Long mesaId,

        Long reservaId,

        @DecimalMin(value = "0.00", message = "El descuento no puede ser negativo")
        BigDecimal descuento,

        @DecimalMin(value = "0.00", message = "El costo de envío no puede ser negativo")
        BigDecimal costoEnvio,

        @Size(max = 400, message = "Las observaciones generales no pueden superar los 400 caracteres")
        String observacionesGenerales,

        @Size(max = 250, message = "La dirección de entrega no puede superar los 250 caracteres")
        String direccionEntrega,

        @Size(max = 250, message = "La referencia de dirección no puede superar los 250 caracteres")
        String referenciaDireccion,

        @Size(max = 20, message = "El teléfono del destinatario no puede superar los 20 caracteres")
        String telefonoDestinatario,

        @NotEmpty(message = "El pedido debe incluir al menos un producto o promoción")
        @Valid
        List<DetallePedidoRequest> items,
        Long atencionId
) {
    public PedidoRequest(TipoPedido tipoPedido, Long clienteId, String nombreClienteEventual,
            Long mesaId, Long reservaId, BigDecimal descuento, BigDecimal costoEnvio,
            String observacionesGenerales, String direccionEntrega, String referenciaDireccion,
            String telefonoDestinatario, List<DetallePedidoRequest> items) {
        this(tipoPedido, clienteId, nombreClienteEventual, mesaId, reservaId, descuento, costoEnvio,
            observacionesGenerales, direccionEntrega, referenciaDireccion, telefonoDestinatario, items, null);
    }
}

