package com.polleria.service;

import com.polleria.dto.request.ProductoRequest;
import com.polleria.dto.response.ProductoResponse;
import com.polleria.exception.BusinessRuleException;
import com.polleria.exception.ConflictException;
import com.polleria.exception.ResourceNotFoundException;
import com.polleria.mapper.CatalogoMapper;
import com.polleria.model.Categoria;
import com.polleria.model.Producto;
import com.polleria.repository.CategoriaRepository;
import com.polleria.repository.ProductoRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class ProductoService {

    private final ProductoRepository productoRepository;
    private final CategoriaRepository categoriaRepository;
    private final CatalogoMapper catalogoMapper;

    public ProductoService(
            ProductoRepository productoRepository,
            CategoriaRepository categoriaRepository,
            CatalogoMapper catalogoMapper) {
        this.productoRepository = productoRepository;
        this.categoriaRepository = categoriaRepository;
        this.catalogoMapper = catalogoMapper;
    }

    @Transactional(readOnly = true)
    public List<ProductoResponse> listarDisponibles(Long categoriaId) {
        List<Producto> productos = (categoriaId != null)
                ? productoRepository.findByCategoriaIdAndDisponibleTrueOrderByNombreAsc(categoriaId)
                : productoRepository.findByDisponibleTrueAndCategoriaActivaTrueOrderByCategoriaOrdenVisualAscNombreAsc();
        return productos.stream()
                .map(catalogoMapper::toProductoResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<ProductoResponse> listarTodos() {
        return productoRepository.findAllByOrderByCategoriaOrdenVisualAscNombreAsc().stream()
                .map(catalogoMapper::toProductoResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public ProductoResponse obtenerPorId(Long id) {
        return catalogoMapper.toProductoResponse(buscarEntidadPorId(id));
    }

    @Transactional
    public ProductoResponse crear(ProductoRequest request) {
        String codigoLimpio = request.codigo().trim().toUpperCase();
        if (productoRepository.existsByCodigoIgnoreCase(codigoLimpio)) {
            throw new ConflictException("Ya existe un producto con el código: " + codigoLimpio);
        }

        Categoria categoria = categoriaRepository.findById(request.categoriaId())
                .orElseThrow(() -> new ResourceNotFoundException("Categoría no encontrada con ID: " + request.categoriaId()));

        Producto producto = new Producto();
        producto.setCategoria(categoria);
        producto.setCodigo(codigoLimpio);
        producto.setNombre(request.nombre().trim());
        producto.setDescripcion(limpiarTextoOpcional(request.descripcion()));
        producto.setPrecio(request.precio());
        producto.setStockDiario(request.stockDiario());
        producto.setTiempoPreparacionMin(request.tiempoPreparacionMin() != null ? request.tiempoPreparacionMin() : 15);
        producto.setImagenUrl(limpiarTextoOpcional(request.imagenUrl()));
        producto.setDisponible(request.disponible() != null ? request.disponible() : true);

        return catalogoMapper.toProductoResponse(productoRepository.save(producto));
    }

    @Transactional
    public ProductoResponse actualizar(Long id, ProductoRequest request) {
        Producto producto = buscarEntidadParaEscritura(id);
        String codigoLimpio = request.codigo().trim().toUpperCase();

        if (!producto.getCodigo().equalsIgnoreCase(codigoLimpio)
                && productoRepository.existsByCodigoIgnoreCase(codigoLimpio)) {
            throw new ConflictException("Ya existe otro producto con el código: " + codigoLimpio);
        }

        Categoria categoria = categoriaRepository.findById(request.categoriaId())
                .orElseThrow(() -> new ResourceNotFoundException("Categoría no encontrada con ID: " + request.categoriaId()));

        producto.setCategoria(categoria);
        producto.setCodigo(codigoLimpio);
        producto.setNombre(request.nombre().trim());
        producto.setDescripcion(limpiarTextoOpcional(request.descripcion()));
        producto.setPrecio(request.precio());
        producto.setStockDiario(request.stockDiario());
        if (request.tiempoPreparacionMin() != null) {
            producto.setTiempoPreparacionMin(request.tiempoPreparacionMin());
        }
        producto.setImagenUrl(limpiarTextoOpcional(request.imagenUrl()));
        if (request.disponible() != null) {
            producto.setDisponible(request.disponible());
        }

        return catalogoMapper.toProductoResponse(productoRepository.save(producto));
    }

    @Transactional
    public ProductoResponse actualizarStock(Long id, Integer nuevoStock, Boolean disponible) {
        if (nuevoStock == null || nuevoStock < 0) {
            throw new BusinessRuleException("El stock diario debe ser mayor o igual a cero.");
        }
        Producto producto = buscarEntidadParaEscritura(id);
        producto.setStockDiario(nuevoStock);
        if (disponible != null) {
            producto.setDisponible(disponible);
        }
        return catalogoMapper.toProductoResponse(productoRepository.save(producto));
    }

    private Producto buscarEntidadPorId(Long id) {
        return productoRepository.findWithCategoriaById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Producto no encontrado con ID: " + id));
    }

    private Producto buscarEntidadParaEscritura(Long id) {
        return productoRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("Producto no encontrado con ID: " + id));
    }

    private String limpiarTextoOpcional(String valor) {
        if (valor == null || valor.isBlank()) {
            return null;
        }
        return valor.trim();
    }
}

