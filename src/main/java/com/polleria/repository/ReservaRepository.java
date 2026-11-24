package com.polleria.repository;

import com.polleria.enums.EstadoReserva;
import com.polleria.model.Reserva;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface ReservaRepository extends JpaRepository<Reserva, Long> {

    boolean existsByCodigoReservaIgnoreCase(String codigoReserva);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM Reserva r WHERE r.id = :id")
    Optional<Reserva> findByIdForUpdate(@Param("id") Long id);

    @Query("SELECT r.mesa.id FROM Reserva r WHERE r.id = :id")
    Optional<Long> findMesaIdById(@Param("id") Long id);

    @EntityGraph(attributePaths = {"cliente", "cliente.rol", "mesa"})
    Optional<Reserva> findWithDetallesById(Long id);

    @EntityGraph(attributePaths = {"cliente", "cliente.rol", "mesa"})
    List<Reserva> findByClienteIdOrderByFechaHoraReservaDesc(Long clienteId);

    @EntityGraph(attributePaths = {"cliente", "cliente.rol", "mesa"})
    List<Reserva> findByEstadoOrderByFechaHoraReservaAsc(EstadoReserva estado);

    @EntityGraph(attributePaths = {"cliente", "cliente.rol", "mesa"})
    List<Reserva> findAllByOrderByFechaHoraReservaDesc();

    @Query("""
            SELECT r FROM Reserva r
            WHERE r.mesa.id = :mesaId
              AND r.estado IN :estadosActivos
              AND r.fechaHoraReserva BETWEEN :desde AND :hasta
            """)
    List<Reserva> findReservasEnRangoPorMesa(
            @Param("mesaId") Long mesaId,
            @Param("estadosActivos") List<EstadoReserva> estadosActivos,
            @Param("desde") OffsetDateTime desde,
            @Param("hasta") OffsetDateTime hasta
    );
}

