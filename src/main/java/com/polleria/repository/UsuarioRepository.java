package com.polleria.repository;

import com.polleria.enums.NombreRol;
import com.polleria.model.Usuario;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface UsuarioRepository extends JpaRepository<Usuario, Long> {

    @EntityGraph(attributePaths = "rol")
    Optional<Usuario> findWithRolById(Long id);

    @EntityGraph(attributePaths = "rol")
    Optional<Usuario> findByEmailIgnoreCase(String email);

    boolean existsByEmailIgnoreCase(String email);

    boolean existsByDni(String dni);

    @EntityGraph(attributePaths = "rol")
    List<Usuario> findByRolNombreOrderByApellidosAscNombresAsc(NombreRol nombreRol);

    @EntityGraph(attributePaths = "rol")
    List<Usuario> findAllByOrderByCreadoEnDesc();
}

