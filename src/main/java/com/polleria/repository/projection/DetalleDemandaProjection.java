package com.polleria.repository.projection;

/**
 * Proyección escalar inmutable de una línea de {@code detalles_pedido} (producto directo
 * o promoción, mutuamente excluyentes según {@code chk_detalles_origen_exclusivo}),
 * evitando hidratar entidades {@code Producto} o {@code Promocion} antes de adquirir bloqueos.
 */
public record DetalleDemandaProjection(Long productoId, Long promocionId, Integer cantidad) {
}

