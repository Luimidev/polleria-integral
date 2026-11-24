package com.polleria.repository;

import com.polleria.enums.EstadoPago;
import com.polleria.model.Pago;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import com.polleria.enums.MetodoPago;

import java.util.List;
import java.util.UUID;

@Repository
public interface PagoRepository extends JpaRepository<Pago, Long> {

    // Cerrojos transaccionales separados para operacion (35) y referencia externa (36).
    @Query(value="select 1 from pg_advisory_xact_lock(:espacio, hashtext(:clave))", nativeQuery=true)
    Integer bloquearClave(@Param("espacio") int espacio, @Param("clave") String clave);

    @EntityGraph(attributePaths={"pedido", "pedido.atencion", "cajeroUsuario"})
    List<Pago> findByOperacionIdOrderByIdAsc(UUID operacionId);

    @Query("""
        select (count(p)>0) from Pago p where p.pedido.tipoPedido=com.polleria.enums.TipoPedido.SALON
        and p.metodoPago=:metodo and upper(trim(p.referenciaTransaccion))=:referencia
        """)
    boolean existsReferenciaSalon(@Param("metodo") MetodoPago metodo, @Param("referencia") String referencia);

    @EntityGraph(attributePaths = {"pedido", "cajeroUsuario"})
    List<Pago> findByPedidoIdOrderByFechaPagoDesc(Long pedidoId);

    List<Pago> findByPedidoIdAndEstado(Long pedidoId, EstadoPago estado);

    @EntityGraph(attributePaths = {"pedido", "cajeroUsuario"})
    List<Pago> findAllByOrderByFechaPagoDesc();
}

