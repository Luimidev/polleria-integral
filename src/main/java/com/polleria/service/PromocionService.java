package com.polleria.service;

import com.polleria.dto.request.PromocionProductoItemRequest;
import com.polleria.dto.request.PromocionRequest;
import com.polleria.dto.response.PromocionResponse;
import com.polleria.exception.BusinessRuleException;
import com.polleria.exception.ConflictException;
import com.polleria.exception.ResourceNotFoundException;
import com.polleria.mapper.CatalogoMapper;
import com.polleria.model.Producto;
import com.polleria.model.Promocion;
import com.polleria.model.PromocionProducto;
import com.polleria.repository.ProductoRepository;
import com.polleria.repository.PromocionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Service
public class PromocionService {

    private final PromocionRepository promocionRepository;
    private final ProductoRepository productoRepository;
    private final CatalogoMapper catalogoMapper;

    public PromocionService(
            PromocionRepository promocionRepository,
            ProductoRepository productoRepository,
            CatalogoMapper catalogoMapper) {
        this.promocionRepository = promocionRepository;
        this.productoRepository = productoRepository;
        this.catalogoMapper = catalogoMapper;
    }

    @Transactional(readOnly = true)
    public List<PromocionResponse> listarVigentes() {
        return promocionRepository.findPromocionesVigentes(LocalDate.now()).stream()
                .map(catalogoMapper::toPromocionResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<PromocionResponse> listarTodas() {
        return promocionRepository.findAllWithItems().stream()
                .map(catalogoMapper::toPromocionResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public PromocionResponse obtenerPorId(Long id) {
        Promocion promocion = promocionRepository.findWithItemsById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Promoción no encontrada con ID: " + id));
        return catalogoMapper.toPromocionResponse(promocion);
    }

    @Transactional
    public PromocionResponse crear(PromocionRequest request) {
        validarFechasPromocion(request.fechaInicio(), request.fechaFin());

        String codigoLimpio = request.codigo().trim().toUpperCase();
        if (promocionRepository.existsByCodigoIgnoreCase(codigoLimpio)) {
            throw new ConflictException("Ya existe una promoción con el código: " + codigoLimpio);
        }

        Promocion promocion = new Promocion();
        promocion.setCodigo(codigoLimpio);
        promocion.setNombre(request.nombre().trim());
        promocion.setDescripcion(request.descripcion().trim());
        promocion.setPrecioPromocional(request.precioPromocional());
        promocion.setFechaInicio(request.fechaInicio());
        promocion.setFechaFin(request.fechaFin());
        promocion.setImagenUrl(limpiarTextoOpcional(request.imagenUrl()));
        promocion.setActiva(request.activa() != null ? request.activa() : true);

        asignarItemsAPromocion(promocion, request.items());

        Promocion guardada = promocionRepository.save(promocion);
        return catalogoMapper.toPromocionResponse(guardada);
    }

    @Transactional
    public PromocionResponse actualizar(Long id, PromocionRequest request) {
        validarFechasPromocion(request.fechaInicio(), request.fechaFin());

        Promocion promocion = promocionRepository.findWithItemsById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Promoción no encontrada con ID: " + id));

        String codigoLimpio = request.codigo().trim().toUpperCase();
        if (!promocion.getCodigo().equalsIgnoreCase(codigoLimpio)
                && promocionRepository.existsByCodigoIgnoreCase(codigoLimpio)) {
            throw new ConflictException("Ya existe otra promoción con el código: " + codigoLimpio);
        }

        promocion.setCodigo(codigoLimpio);
        promocion.setNombre(request.nombre().trim());
        promocion.setDescripcion(request.descripcion().trim());
        promocion.setPrecioPromocional(request.precioPromocional());
        promocion.setFechaInicio(request.fechaInicio());
        promocion.setFechaFin(request.fechaFin());
        promocion.setImagenUrl(limpiarTextoOpcional(request.imagenUrl()));
        if (request.activa() != null) {
            promocion.setActiva(request.activa());
        }

        promocion.getItemsPromocion().clear();
        asignarItemsAPromocion(promocion, request.items());

        Promocion actualizada = promocionRepository.save(promocion);
        return catalogoMapper.toPromocionResponse(actualizada);
    }

    @Transactional
    public PromocionResponse cambiarEstado(Long id, boolean activa) {
        Promocion promocion = promocionRepository.findWithItemsById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Promoción no encontrada con ID: " + id));
        promocion.setActiva(activa);
        return catalogoMapper.toPromocionResponse(promocionRepository.save(promocion));
    }

    private void validarFechasPromocion(LocalDate inicio, LocalDate fin) {
        if (inicio != null && fin != null && fin.isBefore(inicio)) {
            throw new BusinessRuleException("La fecha de fin de la promoción no puede ser anterior a la fecha de inicio.");
        }
    }

    private void asignarItemsAPromocion(Promocion promocion, List<PromocionProductoItemRequest> items) {
        Set<Long> productosUnicos = new HashSet<>();
        for (PromocionProductoItemRequest itemReq : items) {
            if (!productosUnicos.add(itemReq.productoId())) {
                throw new BusinessRuleException("No se puede repetir el mismo producto dentro de una promoción.");
            }
            Producto producto = productoRepository.findWithCategoriaById(itemReq.productoId())
                    .orElseThrow(() -> new ResourceNotFoundException("Producto no encontrado con ID: " + itemReq.productoId()));
            PromocionProducto pp = new PromocionProducto(promocion, producto, itemReq.cantidad());
            promocion.agregarProducto(pp);
        }
    }

    private String limpiarTextoOpcional(String valor) {
        if (valor == null || valor.isBlank()) {
            return null;
        }
        return valor.trim();
    }
}

