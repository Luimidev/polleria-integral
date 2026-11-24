package com.polleria;

import com.polleria.service.CategoriaService;
import com.polleria.service.ProductoService;
import com.polleria.service.PromocionService;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@Tag("integration")
@EnabledIfEnvironmentVariable(
        named = "DB_PASSWORD",
        matches = ".+",
        disabledReason = "Requiere la variable de entorno DB_PASSWORD para conectarse a PostgreSQL local (polleria_integral)"
)
@SpringBootTest
class PolleriaIntegralApplicationTests {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private CategoriaService categoriaService;

    @Autowired
    private ProductoService productoService;

    @Autowired
    private PromocionService promocionService;

    @Test
    void contextLoadsAndPostgresSchemaAndCatalogQueriesWorkReadOnly() {
        List<String> tablasEsperadas = List.of(
                "roles",
                "usuarios",
                "categorias",
                "productos",
                "promociones",
                "promocion_productos",
                "mesas",
                "reservas",
                "pedidos",
                "detalles_pedido",
                "pagos",
                "entregas",
                "historial_pedidos",
                "notificaciones"
        );

        List<String> tablasActuales = jdbcTemplate.queryForList(
                "SELECT table_name FROM information_schema.tables WHERE table_schema = 'public'",
                String.class
        );

        assertThat(tablasActuales).containsAll(tablasEsperadas);

        // Verificar que las consultas JPA reales del catálogo funcionan (con o sin datos semilla)
        assertThat(categoriaService.listarActivas()).isNotNull();
        assertThat(productoService.listarDisponibles(null)).isNotNull();
        assertThat(promocionService.listarVigentes()).isNotNull();

        Integer existeAdmin = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM usuarios WHERE email = 'admin@polleria.com'",
                Integer.class
        );
        if (existeAdmin != null && existeAdmin > 0) {
            String adminHash = jdbcTemplate.queryForObject(
                    "SELECT password_hash FROM usuarios WHERE email = 'admin@polleria.com'",
                    String.class
            );
            assertThat(passwordEncoder.matches("password", adminHash)).isTrue();
        }
    }
}
