package com.polleria.repository;

import com.polleria.model.DetallePedido;
import com.polleria.repository.projection.DetalleDemandaProjection;
import com.polleria.repository.projection.ProductoCantidadProjection;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface DetallePedidoRepository extends JpaRepository<DetallePedido, Long> {

    @EntityGraph(attributePaths = {"producto", "promocion"})
    List<DetallePedido> findByPedidoIdOrderByIdAsc(Long pedidoId);

    @Query("""
            SELECT new com.polleria.repository.projection.DetalleDemandaProjection(
                d.producto.id,
                d.promocion.id,
                d.cantidad
            )
            FROM DetallePedido d
            WHERE d.pedido.id = :pedidoId
            ORDER BY d.id ASC
            """)
    List<DetalleDemandaProjection> findDemandaByPedidoId(@Param("pedidoId") Long pedidoId);

    @Query("""
            SELECT new com.polleria.repository.projection.ProductoCantidadProjection(
                d.producto.id,
                d.cantidad
            )
            FROM DetallePedido d
            WHERE d.pedido.id = :pedidoId
              AND d.producto IS NOT NULL
            ORDER BY d.producto.id ASC
            """)
    List<ProductoCantidadProjection> findDemandaProductosDirectosByPedidoId(@Param("pedidoId") Long pedidoId);
}

