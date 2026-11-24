package com.polleria.repository.projection;

/**
 * Proyección escalar inmutable de un par (productoId, cantidad) para calcular
 * demanda de stock sin hidratar entidades {@code Producto} en la caché L1 de JPA.
 */
public record ProductoCantidadProjection(Long productoId, Integer cantidad) {
}

