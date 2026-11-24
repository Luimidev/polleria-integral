package com.polleria.repository.projection;

/**
 * Proyección escalar inmutable de un componente de {@code promocion_productos}
 * para resolver por lote los productos requeridos por una o varias promociones
 * sin hidratar entidades {@code Producto} en la caché L1 de JPA.
 */
public record PromocionComponenteProjection(Long promocionId, Long productoId, Integer cantidad) {
}

