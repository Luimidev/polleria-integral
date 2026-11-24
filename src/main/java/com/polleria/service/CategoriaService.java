package com.polleria.service;

import com.polleria.dto.request.CategoriaRequest;
import com.polleria.dto.response.CategoriaResponse;
import com.polleria.exception.ConflictException;
import com.polleria.exception.ResourceNotFoundException;
import com.polleria.mapper.CatalogoMapper;
import com.polleria.model.Categoria;
import com.polleria.repository.CategoriaRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class CategoriaService {

    private final CategoriaRepository categoriaRepository;
    private final CatalogoMapper catalogoMapper;

    public CategoriaService(CategoriaRepository categoriaRepository, CatalogoMapper catalogoMapper) {
        this.categoriaRepository = categoriaRepository;
        this.catalogoMapper = catalogoMapper;
    }

    @Transactional(readOnly = true)
    public List<CategoriaResponse> listarActivas() {
        return categoriaRepository.findByActivaTrueOrderByOrdenVisualAscNombreAsc().stream()
                .map(catalogoMapper::toCategoriaResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<CategoriaResponse> listarTodas() {
        return categoriaRepository.findAllByOrderByOrdenVisualAscNombreAsc().stream()
                .map(catalogoMapper::toCategoriaResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public CategoriaResponse obtenerPorId(Long id) {
        return catalogoMapper.toCategoriaResponse(buscarEntidadPorId(id));
    }

    @Transactional
    public CategoriaResponse crear(CategoriaRequest request) {
        String nombreLimpio = request.nombre().trim();
        if (categoriaRepository.existsByNombreIgnoreCase(nombreLimpio)) {
            throw new ConflictException("Ya existe una categoría con el nombre: " + nombreLimpio);
        }

        Categoria categoria = new Categoria();
        categoria.setNombre(nombreLimpio);
        categoria.setDescripcion(limpiarTextoOpcional(request.descripcion()));
        categoria.setOrdenVisual(request.ordenVisual() != null ? request.ordenVisual() : 1);
        categoria.setActiva(request.activa() != null ? request.activa() : true);

        return catalogoMapper.toCategoriaResponse(categoriaRepository.save(categoria));
    }

    @Transactional
    public CategoriaResponse actualizar(Long id, CategoriaRequest request) {
        Categoria categoria = buscarEntidadPorId(id);
        String nombreLimpio = request.nombre().trim();

        if (!categoria.getNombre().equalsIgnoreCase(nombreLimpio)
                && categoriaRepository.existsByNombreIgnoreCase(nombreLimpio)) {
            throw new ConflictException("Ya existe otra categoría con el nombre: " + nombreLimpio);
        }

        categoria.setNombre(nombreLimpio);
        categoria.setDescripcion(limpiarTextoOpcional(request.descripcion()));
        if (request.ordenVisual() != null) {
            categoria.setOrdenVisual(request.ordenVisual());
        }
        if (request.activa() != null) {
            categoria.setActiva(request.activa());
        }

        return catalogoMapper.toCategoriaResponse(categoriaRepository.save(categoria));
    }

    @Transactional
    public CategoriaResponse cambiarEstado(Long id, boolean activa) {
        Categoria categoria = buscarEntidadPorId(id);
        categoria.setActiva(activa);
        return catalogoMapper.toCategoriaResponse(categoriaRepository.save(categoria));
    }

    private Categoria buscarEntidadPorId(Long id) {
        return categoriaRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Categoría no encontrada con ID: " + id));
    }

    private String limpiarTextoOpcional(String valor) {
        if (valor == null || valor.isBlank()) {
            return null;
        }
        return valor.trim();
    }
}

