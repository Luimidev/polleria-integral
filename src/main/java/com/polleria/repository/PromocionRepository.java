package com.polleria.repository;

import com.polleria.model.Promocion;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Repository
public interface PromocionRepository extends JpaRepository<Promocion, Long> {

    @Query("""
            SELECT DISTINCT p FROM Promocion p
            LEFT JOIN FETCH p.itemsPromocion ip
            LEFT JOIN FETCH ip.producto prod
            LEFT JOIN FETCH prod.categoria
            WHERE p.activa = true
              AND :fechaActual BETWEEN p.fechaInicio AND p.fechaFin
            ORDER BY p.precioPromocional ASC, p.nombre ASC
            """)
    List<Promocion> findPromocionesVigentes(@Param("fechaActual") LocalDate fechaActual);

    @Query("""
            SELECT DISTINCT p FROM Promocion p
            LEFT JOIN FETCH p.itemsPromocion ip
            LEFT JOIN FETCH ip.producto prod
            LEFT JOIN FETCH prod.categoria
            ORDER BY p.creadoEn DESC
            """)
    List<Promocion> findAllWithItems();

    @Query("""
            SELECT p FROM Promocion p
            LEFT JOIN FETCH p.itemsPromocion ip
            LEFT JOIN FETCH ip.producto prod
            LEFT JOIN FETCH prod.categoria
            WHERE p.id = :id
            """)
    Optional<Promocion> findWithItemsById(@Param("id") Long id);

    boolean existsByCodigoIgnoreCase(String codigo);
}

