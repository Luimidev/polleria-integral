package com.polleria.repository;

import com.polleria.enums.EstadoPedido;
import com.polleria.enums.TipoPedido;
import com.polleria.model.Pedido;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface PedidoRepository extends JpaRepository<Pedido, Long> {

    List<Pedido> findByAtencionIdOrderByIdAsc(Long atencionId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Pedido p where p.atencion.id = :id order by p.id")
    List<Pedido> findByAtencionForUpdate(@Param("id") Long id);

    @Query("select p.atencion.id from Pedido p where p.id = :id and p.atencion is not null")
    Optional<Long> findAtencionId(@Param("id") Long id);

    @Query("""
        select (count(p) > 0) from Pedido p where p.mesa.id = :mesaId
        and p.tipoPedido = com.polleria.enums.TipoPedido.SALON and p.atencion is null
        and (p.estado not in (com.polleria.enums.EstadoPedido.ENTREGADO, com.polleria.enums.EstadoPedido.CANCELADO)
          or (p.estado = com.polleria.enums.EstadoPedido.ENTREGADO and p.total <>
            (select coalesce(sum(pg.monto),0) from Pago pg where pg.pedido = p and pg.estado = com.polleria.enums.EstadoPago.COMPLETADO))
          or (p.estado = com.polleria.enums.EstadoPedido.CANCELADO and exists
            (select pg.id from Pago pg where pg.pedido = p and pg.estado = com.polleria.enums.EstadoPago.COMPLETADO)))
        """)
    boolean existsSalonLegadoPendiente(@Param("mesaId") Long mesaId);

    /**
     * Estados reales en los que un pedido mantiene ocupada operativamente una mesa de salón.
     * Excluye {@link EstadoPedido#EN_CAMINO} (exclusivo de DELIVERY) y los estados finales
     * {@link EstadoPedido#ENTREGADO} y {@link EstadoPedido#CANCELADO}.
     */
    List<EstadoPedido> ESTADOS_ACTIVOS_MESA = List.of(
            EstadoPedido.PENDIENTE,
            EstadoPedido.CONFIRMADO,
            EstadoPedido.EN_PREPARACION,
            EstadoPedido.LISTO
    );

    boolean existsByNumeroPedidoIgnoreCase(String numeroPedido);

    @EntityGraph(attributePaths = {"cliente", "mozo", "mesa", "reserva", "entrega", "entrega.repartidor"})
    Optional<Pedido> findWithRelacionesById(Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM Pedido p WHERE p.id = :id")
    Optional<Pedido> findByIdForUpdate(@Param("id") Long id);

    @Query("SELECT p.mesa.id FROM Pedido p WHERE p.id = :id")
    Optional<Long> findMesaIdById(@Param("id") Long id);

    @Query("""
            SELECT (COUNT(p.id) > 0) FROM Pedido p
            WHERE p.mesa.id = :mesaId
              AND p.id <> :pedidoExcluidoId
              AND p.estado IN :estadosActivos
            """)
    boolean existsOtroPedidoActivoEnMesa(
            @Param("mesaId") Long mesaId,
            @Param("pedidoExcluidoId") Long pedidoExcluidoId,
            @Param("estadosActivos") Collection<EstadoPedido> estadosActivos
    );

    @Query("""
            SELECT (COUNT(p.id) > 0) FROM Pedido p
            WHERE p.mesa.id = :mesaId
              AND p.estado IN :estadosActivos
            """)
    boolean existsPedidoActivoEnMesa(
            @Param("mesaId") Long mesaId,
            @Param("estadosActivos") Collection<EstadoPedido> estadosActivos
    );

    @EntityGraph(attributePaths = {"cliente", "mozo", "mesa", "reserva", "entrega", "entrega.repartidor"})
    List<Pedido> findByClienteIdOrderByCreadoEnDesc(Long clienteId);

    @EntityGraph(attributePaths = {"cliente", "mozo", "mesa", "reserva", "entrega", "entrega.repartidor"})
    List<Pedido> findByMesaIdAndEstadoInOrderByCreadoEnDesc(Long mesaId, List<EstadoPedido> estados);

    @EntityGraph(attributePaths = {"cliente", "mozo", "mesa", "reserva", "entrega", "entrega.repartidor"})
    List<Pedido> findByEstadoOrderByCreadoEnDesc(EstadoPedido estado);

    @EntityGraph(attributePaths = {"cliente", "mozo", "mesa", "reserva", "entrega", "entrega.repartidor"})
    List<Pedido> findByTipoPedidoOrderByCreadoEnDesc(TipoPedido tipoPedido);

    @EntityGraph(attributePaths = {"cliente", "mozo", "mesa", "reserva", "entrega", "entrega.repartidor"})
    List<Pedido> findByEstadoAndTipoPedidoOrderByCreadoEnDesc(EstadoPedido estado, TipoPedido tipoPedido);

    @EntityGraph(attributePaths = {"cliente", "mozo", "mesa", "reserva", "entrega", "entrega.repartidor"})
    List<Pedido> findAllByOrderByCreadoEnDesc();
}

