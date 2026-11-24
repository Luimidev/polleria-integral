package com.polleria.repository;

import com.polleria.enums.EstadoMesa;
import com.polleria.model.Mesa;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface MesaRepository extends JpaRepository<Mesa, Long> {

    boolean existsByNumeroIgnoreCase(String numero);

    Optional<Mesa> findByNumeroIgnoreCase(String numero);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT m FROM Mesa m WHERE m.id = :id")
    Optional<Mesa> findByIdForUpdate(@Param("id") Long id);

    List<Mesa> findByActivaTrueOrderByNumeroAsc();

    List<Mesa> findByActivaTrueAndEstadoOrderByNumeroAsc(EstadoMesa estado);

    List<Mesa> findAllByOrderByNumeroAsc();
}

