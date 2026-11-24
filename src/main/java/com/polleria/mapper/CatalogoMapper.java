package com.polleria.mapper;

import com.polleria.dto.response.CategoriaResponse;
import com.polleria.dto.response.ProductoResponse;
import com.polleria.dto.response.PromocionProductoResponse;
import com.polleria.dto.response.PromocionResponse;
import com.polleria.model.Categoria;
import com.polleria.model.Producto;
import com.polleria.model.Promocion;
import com.polleria.model.PromocionProducto;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collections;
import java.util.List;

@Component
public class CatalogoMapper {

    public CategoriaResponse toCategoriaResponse(Categoria categoria) {
        if (categoria == null) {
            return null;
        }
        return new CategoriaResponse(
                categoria.getId(),
                categoria.getNombre(),
                categoria.getDescripcion(),
                categoria.getOrdenVisual(),
                categoria.getActiva(),
                categoria.getCreadoEn()
        );
    }

    public ProductoResponse toProductoResponse(Producto producto) {
        if (producto == null) {
            return null;
        }
        Categoria categoria = producto.getCategoria();
        return new ProductoResponse(
                producto.getId(),
                categoria != null ? categoria.getId() : null,
                categoria != null ? categoria.getNombre() : null,
                producto.getCodigo(),
                producto.getNombre(),
                producto.getDescripcion(),
                producto.getPrecio(),
                producto.getStockDiario(),
                producto.getTiempoPreparacionMin(),
                producto.getImagenUrl(),
                producto.getDisponible(),
                producto.getCreadoEn(),
                producto.getActualizadoEn()
        );
    }

    public PromocionProductoResponse toPromocionProductoResponse(PromocionProducto item) {
        if (item == null) {
            return null;
        }
        Producto producto = item.getProducto();
        return new PromocionProductoResponse(
                item.getId(),
                producto != null ? producto.getId() : null,
                producto != null ? producto.getCodigo() : null,
                producto != null ? producto.getNombre() : null,
                producto != null ? producto.getPrecio() : BigDecimal.ZERO,
                item.getCantidad()
        );
    }

    public PromocionResponse toPromocionResponse(Promocion promocion) {
        if (promocion == null) {
            return null;
        }
        List<PromocionProductoResponse> items = promocion.getItemsPromocion() == null
                ? Collections.emptyList()
                : promocion.getItemsPromocion().stream()
                .map(this::toPromocionProductoResponse)
                .toList();

        BigDecimal precioRegular = items.stream()
                .map(i -> i.productoPrecioUnitario().multiply(BigDecimal.valueOf(i.cantidad())))
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal ahorro = precioRegular.subtract(promocion.getPrecioPromocional());
        if (ahorro.compareTo(BigDecimal.ZERO) < 0) {
            ahorro = BigDecimal.ZERO;
        }

        LocalDate hoy = LocalDate.now();
        boolean vigenteHoy = Boolean.TRUE.equals(promocion.getActiva())
                && promocion.getFechaInicio() != null
                && promocion.getFechaFin() != null
                && !hoy.isBefore(promocion.getFechaInicio())
                && !hoy.isAfter(promocion.getFechaFin());

        return new PromocionResponse(
                promocion.getId(),
                promocion.getCodigo(),
                promocion.getNombre(),
                promocion.getDescripcion(),
                promocion.getPrecioPromocional(),
                precioRegular,
                ahorro,
                promocion.getFechaInicio(),
                promocion.getFechaFin(),
                promocion.getImagenUrl(),
                promocion.getActiva(),
                vigenteHoy,
                promocion.getCreadoEn(),
                items
        );
    }
}

