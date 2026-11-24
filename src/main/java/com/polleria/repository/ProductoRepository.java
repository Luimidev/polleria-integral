package com.polleria.repository;

import com.polleria.model.Producto;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

@Repository
public interface ProductoRepository extends JpaRepository<Producto, Long> {

    @EntityGraph(attributePaths = "categoria")
    Optional<Producto> findWithCategoriaById(Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM Producto p WHERE p.id = :id")
    Optional<Producto> findByIdForUpdate(@Param("id") Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM Producto p WHERE p.id IN :ids ORDER BY p.id ASC")
    List<Producto> findAllByIdInForUpdateOrderByIdAsc(@Param("ids") Collection<Long> ids);

    /**
     * Normaliza la colección solicitada (sin duplicados y en orden ascendente de ID)
     * antes de adquirir {@link LockModeType#PESSIMISTIC_WRITE} por lote sin {@code JOIN FETCH}.
     */
    default List<Producto> findAllByIdsForUpdateAsc(Collection<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        List<Long> idsOrdenados = ids.stream()
                .map(id -> Objects.requireNonNull(id, "El ID de producto a bloquear no puede ser nulo"))
                .distinct()
                .sorted()
                .toList();
        return findAllByIdInForUpdateOrderByIdAsc(idsOrdenados);
    }

    @EntityGraph(attributePaths = "categoria")
    List<Producto> findByDisponibleTrueAndCategoriaActivaTrueOrderByCategoriaOrdenVisualAscNombreAsc();

    @EntityGraph(attributePaths = "categoria")
    List<Producto> findByCategoriaIdAndDisponibleTrueOrderByNombreAsc(Long categoriaId);

    @EntityGraph(attributePaths = "categoria")
    List<Producto> findAllByOrderByCategoriaOrdenVisualAscNombreAsc();

    Optional<Producto> findByCodigoIgnoreCase(String codigo);

    boolean existsByCodigoIgnoreCase(String codigo);

    boolean existsByCategoriaId(Long categoriaId);
}

