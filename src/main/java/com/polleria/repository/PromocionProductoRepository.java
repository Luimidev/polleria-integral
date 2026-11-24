package com.polleria.repository;

import com.polleria.model.PromocionProducto;
import com.polleria.repository.projection.ProductoCantidadProjection;
import com.polleria.repository.projection.PromocionComponenteProjection;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

@Repository
public interface PromocionProductoRepository extends JpaRepository<PromocionProducto, Long> {

    @EntityGraph(attributePaths = "producto")
    List<PromocionProducto> findByPromocionId(Long promocionId);

    @Query("""
            SELECT new com.polleria.repository.projection.ProductoCantidadProjection(
                pp.producto.id,
                pp.cantidad
            )
            FROM PromocionProducto pp
            WHERE pp.promocion.id = :promocionId
            ORDER BY pp.producto.id ASC
            """)
    List<ProductoCantidadProjection> findProductosCantidadByPromocionId(@Param("promocionId") Long promocionId);

    @Query("""
            SELECT new com.polleria.repository.projection.PromocionComponenteProjection(
                pp.promocion.id,
                pp.producto.id,
                pp.cantidad
            )
            FROM PromocionProducto pp
            WHERE pp.promocion.id IN :promocionIds
            ORDER BY pp.promocion.id ASC, pp.producto.id ASC
            """)
    List<PromocionComponenteProjection> findComponentesByPromocionIdIn(
            @Param("promocionIds") Collection<Long> promocionIds
    );

    void deleteByPromocionId(Long promocionId);
}

