package com.polleria;

import com.polleria.dto.response.ApiResponse;
import com.polleria.dto.response.ErrorResponse;
import com.polleria.enums.EstadoPedido;
import com.polleria.enums.NombreRol;
import com.polleria.exception.BusinessRuleException;
import com.polleria.exception.ConflictException;
import com.polleria.exception.GlobalExceptionHandler;
import com.polleria.exception.ResourceNotFoundException;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import static org.assertj.core.api.Assertions.assertThat;

@Tag("unit")
class BaseTecnicaUnitTest {

    private final GlobalExceptionHandler exceptionHandler = new GlobalExceptionHandler();

    @Test
    void verificaRespuestaEstandarYExcepcionesPersonalizadas() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/productos/999");

        ResponseEntity<ErrorResponse> notFound = exceptionHandler.handleResourceNotFound(
                new ResourceNotFoundException("Producto no encontrado"), request);
        assertThat(notFound.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(notFound.getBody()).isNotNull();
        assertThat(notFound.getBody().codigoEstado()).isEqualTo(404);
        assertThat(notFound.getBody().mensaje()).isEqualTo("Producto no encontrado");

        ResponseEntity<ErrorResponse> badRequest = exceptionHandler.handleBusinessRule(
                new BusinessRuleException("Stock insuficiente"), request);
        assertThat(badRequest.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);

        ResponseEntity<ErrorResponse> conflict = exceptionHandler.handleConflict(
                new ConflictException("El código ya existe"), request);
        assertThat(conflict.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);

        ApiResponse<String> okResponse = ApiResponse.ok("Catálogo cargado", "OK");
        assertThat(okResponse.exito()).isTrue();
        assertThat(okResponse.datos()).isEqualTo("OK");
    }

    @Test
    void verificaEnumsYHashBCryptSemilla() {
        assertThat(NombreRol.values()).containsExactly(
                NombreRol.ADMIN, NombreRol.MOZO, NombreRol.COCINERO, NombreRol.REPARTIDOR, NombreRol.CLIENTE
        );
        assertThat(EstadoPedido.values()).contains(EstadoPedido.PENDIENTE, EstadoPedido.EN_PREPARACION, EstadoPedido.ENTREGADO);

        BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
        String seedHash = "$2a$10$pE84Ny3gIHUbcz2Eh.q3ZOPbRSMQ9giay0OHwPdCq9WQOcCpSV6LG";
        assertThat(encoder.matches("password", seedHash)).isTrue();
    }

    @Test
    void verificaLas14EntidadesJpaEnModelYRelacionesSinRecursion() throws Exception {
        java.util.Map<Class<?>, String> entidadesYTablas = java.util.Map.ofEntries(
                java.util.Map.entry(com.polleria.model.Rol.class, "roles"),
                java.util.Map.entry(com.polleria.model.Usuario.class, "usuarios"),
                java.util.Map.entry(com.polleria.model.Categoria.class, "categorias"),
                java.util.Map.entry(com.polleria.model.Producto.class, "productos"),
                java.util.Map.entry(com.polleria.model.Promocion.class, "promociones"),
                java.util.Map.entry(com.polleria.model.PromocionProducto.class, "promocion_productos"),
                java.util.Map.entry(com.polleria.model.Mesa.class, "mesas"),
                java.util.Map.entry(com.polleria.model.Reserva.class, "reservas"),
                java.util.Map.entry(com.polleria.model.Pedido.class, "pedidos"),
                java.util.Map.entry(com.polleria.model.DetallePedido.class, "detalles_pedido"),
                java.util.Map.entry(com.polleria.model.Pago.class, "pagos"),
                java.util.Map.entry(com.polleria.model.Entrega.class, "entregas"),
                java.util.Map.entry(com.polleria.model.HistorialPedido.class, "historial_pedidos"),
                java.util.Map.entry(com.polleria.model.Notificacion.class, "notificaciones")
        );

        assertThat(entidadesYTablas).hasSize(14);

        for (var entry : entidadesYTablas.entrySet()) {
            Class<?> clazz = entry.getKey();
            assertThat(clazz.getPackageName()).isEqualTo("com.polleria.model");
            assertThat(clazz.isAnnotationPresent(jakarta.persistence.Entity.class)).isTrue();
            jakarta.persistence.Table table = clazz.getAnnotation(jakarta.persistence.Table.class);
            assertThat(table).isNotNull();
            assertThat(table.name()).isEqualTo(entry.getValue());
        }

        com.polleria.model.Pedido pedido = new com.polleria.model.Pedido();
        pedido.setId(1L);
        pedido.setNumeroPedido("PED-20261018-0001");
        pedido.setTipoPedido(com.polleria.enums.TipoPedido.SALON);
        pedido.setSubtotal(new java.math.BigDecimal("68.00"));
        pedido.setTotal(new java.math.BigDecimal("68.00"));
        pedido.prePersist();

        com.polleria.model.DetallePedido detalle = new com.polleria.model.DetallePedido();
        detalle.setId(10L);
        detalle.setDescripcionItem("1 Pollo a la Brasa Clásico");
        detalle.setCantidad(1);
        detalle.setPrecioUnitario(new java.math.BigDecimal("68.00"));
        detalle.setSubtotal(new java.math.BigDecimal("68.00"));
        pedido.agregarDetalle(detalle);

        assertThat(detalle.getPedido()).isSameAs(pedido);
        assertThat(pedido.getDetalles()).containsExactly(detalle);

        com.fasterxml.jackson.databind.ObjectMapper mapper = new com.fasterxml.jackson.databind.ObjectMapper()
                .findAndRegisterModules();
        String jsonPedido = mapper.writeValueAsString(pedido);
        String jsonDetalle = mapper.writeValueAsString(detalle);
        assertThat(jsonPedido).contains("PED-20261018-0001");
        assertThat(jsonDetalle).contains("1 Pollo a la Brasa Clásico");

        // Validar metamodelo JPA completo en Hibernate 6 con PostgreSQLDialect sin requerir conexión activa
        org.hibernate.boot.registry.StandardServiceRegistry registry = new org.hibernate.boot.registry.StandardServiceRegistryBuilder()
                .applySetting("hibernate.dialect", "org.hibernate.dialect.PostgreSQLDialect")
                .applySetting("hibernate.temp.use_jdbc_metadata_defaults", "false")
                .build();
        try {
            org.hibernate.boot.MetadataSources metadataSources = new org.hibernate.boot.MetadataSources(registry);
            for (Class<?> entityClass : entidadesYTablas.keySet()) {
                metadataSources.addAnnotatedClass(entityClass);
            }
            org.hibernate.boot.Metadata metadata = metadataSources.buildMetadata();
            assertThat(metadata.getEntityBindings()).hasSize(14);
        } finally {
            org.hibernate.boot.registry.StandardServiceRegistryBuilder.destroy(registry);
        }
    }
}

