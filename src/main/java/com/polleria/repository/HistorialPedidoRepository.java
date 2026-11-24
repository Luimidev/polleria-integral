package com.polleria.repository;

import com.polleria.model.HistorialPedido;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface HistorialPedidoRepository extends JpaRepository<HistorialPedido, Long> {

    @EntityGraph(attributePaths = {"usuarioResponsable"})
    List<HistorialPedido> findByPedidoIdOrderByFechaCambioAsc(Long pedidoId);
}

