package com.polleria.repository;

import com.polleria.enums.EstadoAtencion;
import com.polleria.model.AtencionMesa;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import java.util.*;

public interface AtencionMesaRepository extends JpaRepository<AtencionMesa, Long> {
    List<EstadoAtencion> ACTIVAS = List.of(EstadoAtencion.ABIERTA, EstadoAtencion.CUENTA_SOLICITADA);
    boolean existsByMesaIdAndEstadoIn(Long mesaId, Collection<EstadoAtencion> estados);
    Optional<AtencionMesa> findByMesaIdAndEstadoIn(Long mesaId, Collection<EstadoAtencion> estados);
    @Query("select a.mesa.id from AtencionMesa a where a.id = :id")
    Optional<Long> findMesaId(@Param("id") Long id);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from AtencionMesa a where a.id = :id")
    Optional<AtencionMesa> findForUpdate(@Param("id") Long id);
}