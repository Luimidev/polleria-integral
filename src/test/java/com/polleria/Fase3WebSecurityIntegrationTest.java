package com.polleria;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.polleria.dto.request.CategoriaRequest;
import com.polleria.dto.request.LoginRequest;
import com.polleria.enums.NombreRol;
import com.polleria.model.Categoria;
import com.polleria.model.Producto;
import com.polleria.model.Promocion;
import com.polleria.model.Rol;
import com.polleria.model.Usuario;
import com.polleria.repository.CategoriaRepository;
import com.polleria.repository.DetallePedidoRepository;
import com.polleria.repository.HistorialPedidoRepository;
import com.polleria.repository.MesaRepository;
import com.polleria.repository.PagoRepository;
import com.polleria.repository.PedidoRepository;
import com.polleria.repository.ProductoRepository;
import com.polleria.repository.PromocionProductoRepository;
import com.polleria.repository.PromocionRepository;
import com.polleria.repository.ReservaRepository;
import com.polleria.repository.RolRepository;
import com.polleria.repository.UsuarioRepository;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@Tag("unit")
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "spring.autoconfigure.exclude="
                        + "org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration,"
                        + "org.springframework.boot.autoconfigure.orm.jpa.HibernateJpaAutoConfiguration,"
                        + "org.springframework.boot.autoconfigure.data.jpa.JpaRepositoriesAutoConfiguration"
        }
)
@AutoConfigureMockMvc
class Fase3WebSecurityIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @MockitoBean
    private RolRepository rolRepository;

    @MockitoBean
    private UsuarioRepository usuarioRepository;

    @MockitoBean
    private CategoriaRepository categoriaRepository;

    @MockitoBean
    private ProductoRepository productoRepository;

    @MockitoBean
    private PromocionRepository promocionRepository;

    @MockitoBean
    private PromocionProductoRepository promocionProductoRepository;

    @MockitoBean
    private MesaRepository mesaRepository;

    @MockitoBean
    private ReservaRepository reservaRepository;

    @MockitoBean
    private PedidoRepository pedidoRepository;

    @MockitoBean
    private DetallePedidoRepository detallePedidoRepository;

    @MockitoBean
    private HistorialPedidoRepository historialPedidoRepository;

    @MockitoBean
    private PagoRepository pagoRepository;

    @Test
    void verificaEndpointsPublicosConDatosSinDatosYCuandoFallaLaBaseDeDatos() throws Exception {
        // 1. Endpoint CSRF público emite cookie XSRF-TOKEN y JSON
        mockMvc.perform(get("/api/auth/csrf"))
                .andExpect(status().isOk())
                .andExpect(cookie().exists("XSRF-TOKEN"))
                .andExpect(jsonPath("$.exito").value(true))
                .andExpect(jsonPath("$.datos.headerName").value("X-XSRF-TOKEN"));

        // 2. Caso sin datos (listas vacías)
        when(categoriaRepository.findByActivaTrueOrderByOrdenVisualAscNombreAsc())
                .thenReturn(Collections.emptyList());
        when(productoRepository.findByDisponibleTrueAndCategoriaActivaTrueOrderByCategoriaOrdenVisualAscNombreAsc())
                .thenReturn(Collections.emptyList());
        when(promocionRepository.findPromocionesVigentes(any(LocalDate.class)))
                .thenReturn(Collections.emptyList());

        mockMvc.perform(get("/api/categorias/activas"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.exito").value(true))
                .andExpect(jsonPath("$.datos").isArray())
                .andExpect(jsonPath("$.datos").isEmpty());

        mockMvc.perform(get("/api/productos/disponibles"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.exito").value(true))
                .andExpect(jsonPath("$.datos").isArray())
                .andExpect(jsonPath("$.datos").isEmpty());

        mockMvc.perform(get("/api/promociones/vigentes"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.exito").value(true))
                .andExpect(jsonPath("$.datos").isArray())
                .andExpect(jsonPath("$.datos").isEmpty());

        // 3. Caso con datos reales simulados
        Categoria cat = new Categoria();
        cat.setId(1L);
        cat.setNombre("Pollos a la Brasa");
        cat.setOrdenVisual(1);
        cat.setActiva(true);
        cat.prePersist();

        Producto prod = new Producto();
        prod.setId(10L);
        prod.setCategoria(cat);
        prod.setCodigo("POL-ENT-01");
        prod.setNombre("1 Pollo a la Brasa Clásico");
        prod.setPrecio(new BigDecimal("68.00"));
        prod.setStockDiario(25);
        prod.setDisponible(true);
        prod.prePersist();

        Promocion promo = new Promocion();
        promo.setId(5L);
        promo.setCodigo("PROMO-FAM-01");
        promo.setNombre("Combo Familiar");
        promo.setDescripcion("1 Pollo + Gaseosa");
        promo.setPrecioPromocional(new BigDecimal("72.90"));
        promo.setFechaInicio(LocalDate.now().minusDays(1));
        promo.setFechaFin(LocalDate.now().plusDays(15));
        promo.setActiva(true);
        promo.prePersist();

        when(categoriaRepository.findByActivaTrueOrderByOrdenVisualAscNombreAsc())
                .thenReturn(List.of(cat));
        when(productoRepository.findByDisponibleTrueAndCategoriaActivaTrueOrderByCategoriaOrdenVisualAscNombreAsc())
                .thenReturn(List.of(prod));
        when(promocionRepository.findPromocionesVigentes(any(LocalDate.class)))
                .thenReturn(List.of(promo));

        mockMvc.perform(get("/api/categorias/activas"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.datos[0].nombre").value("Pollos a la Brasa"));

        mockMvc.perform(get("/api/productos/disponibles"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.datos[0].codigo").value("POL-ENT-01"));

        mockMvc.perform(get("/api/promociones/vigentes"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.datos[0].codigo").value("PROMO-FAM-01"));

        // 4. Caso en que la base de datos no está disponible (503 Service Unavailable)
        when(categoriaRepository.findByActivaTrueOrderByOrdenVisualAscNombreAsc())
                .thenThrow(new DataAccessResourceFailureException("PostgreSQL connection refused"));

        mockMvc.perform(get("/api/categorias/activas"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.codigoEstado").value(503))
                .andExpect(jsonPath("$.error").value("Base de datos no disponible"));
    }

    @Test
    void verificaAutenticacionSesionHttpCsrfLogoutYControlDeAccesoPorRol() throws Exception {
        Rol rolCliente = new Rol(NombreRol.CLIENTE, "Cliente");
        rolCliente.setId(5L);
        Usuario cliente = new Usuario();
        cliente.setId(50L);
        cliente.setRol(rolCliente);
        cliente.setNombres("Lucía");
        cliente.setApellidos("Salazar");
        cliente.setEmail("cliente1@correo.com");
        cliente.setPasswordHash(passwordEncoder.encode("password"));
        cliente.setActivo(true);

        Rol rolAdmin = new Rol(NombreRol.ADMIN, "Administrador");
        rolAdmin.setId(1L);
        Usuario admin = new Usuario();
        admin.setId(1L);
        admin.setRol(rolAdmin);
        admin.setNombres("Carlos");
        admin.setApellidos("Mendoza");
        admin.setEmail("admin@polleria.com");
        admin.setPasswordHash(passwordEncoder.encode("password"));
        admin.setActivo(true);

        when(usuarioRepository.findByEmailIgnoreCase("cliente1@correo.com")).thenReturn(Optional.of(cliente));
        when(usuarioRepository.findByEmailIgnoreCase("admin@polleria.com")).thenReturn(Optional.of(admin));

        // 1. Acceso sin sesión a /api/auth/me o a recursos administrativos -> 401 Unauthorized
        mockMvc.perform(get("/api/auth/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.codigoEstado").value(401));

        mockMvc.perform(get("/api/usuarios"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/categorias"))
                .andExpect(status().isUnauthorized());

        // Obtener cookie real XSRF-TOKEN desde /api/auth/csrf (tal como hace api-client.js)
        MvcResult csrfInicialResult = mockMvc.perform(get("/api/auth/csrf"))
                .andExpect(status().isOk())
                .andExpect(cookie().exists("XSRF-TOKEN"))
                .andReturn();
        Cookie xsrfCookie = csrfInicialResult.getResponse().getCookie("XSRF-TOKEN");
        assertThat(xsrfCookie).isNotNull();

        // 2. Intento de POST /api/auth/login SIN token CSRF -> 403 Forbidden
        String loginClienteJson = objectMapper.writeValueAsString(new LoginRequest("cliente1@correo.com", "password"));
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginClienteJson))
                .andExpect(status().isForbidden());

        // 3. Login válido como CLIENTE con cookie y cabecera X-XSRF-TOKEN reales -> 200 OK y sesión HTTP persistida
        MvcResult loginResult = mockMvc.perform(post("/api/auth/login")
                        .cookie(xsrfCookie)
                        .header("X-XSRF-TOKEN", xsrfCookie.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginClienteJson))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.exito").value(true))
                .andExpect(jsonPath("$.datos.rol").value("CLIENTE"))
                .andReturn();

        MockHttpSession sesionCliente = (MockHttpSession) loginResult.getRequest().getSession(false);
        assertThat(sesionCliente).isNotNull();

        // 4. Consulta de /api/auth/me con la sesión activa del CLIENTE -> 200 OK
        mockMvc.perform(get("/api/auth/me").session(sesionCliente))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.datos.email").value("cliente1@correo.com"))
                .andExpect(jsonPath("$.datos.rol").value("CLIENTE"));

        // 5. Bloqueo de rol: CLIENTE intenta consultar o modificar recursos administrativos -> 403 Forbidden
        mockMvc.perform(get("/api/usuarios").session(sesionCliente))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.codigoEstado").value(403));

        mockMvc.perform(get("/api/categorias").session(sesionCliente))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/categorias/1").session(sesionCliente))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/productos").session(sesionCliente))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/promociones").session(sesionCliente))
                .andExpect(status().isForbidden());

        String nuevaCatJson = objectMapper.writeValueAsString(
                new CategoriaRequest("Nueva Categoría", "Descripción", 5, true)
        );
        mockMvc.perform(post("/api/categorias")
                        .session(sesionCliente)
                        .cookie(xsrfCookie)
                        .header("X-XSRF-TOKEN", xsrfCookie.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(nuevaCatJson))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.codigoEstado").value(403));

        // 6. Logout invalida la sesión HTTP y posterior /api/auth/me devuelve 401
        mockMvc.perform(post("/api/auth/logout")
                        .session(sesionCliente)
                        .cookie(xsrfCookie)
                        .header("X-XSRF-TOKEN", xsrfCookie.getValue()))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/auth/me").session(sesionCliente))
                .andExpect(status().isUnauthorized());

        // 7. Login como ADMIN y acceso exitoso a recursos administrativos con CSRF real por cookie/header
        String loginAdminJson = objectMapper.writeValueAsString(new LoginRequest("admin@polleria.com", "password"));
        MvcResult adminLoginResult = mockMvc.perform(post("/api/auth/login")
                        .cookie(xsrfCookie)
                        .header("X-XSRF-TOKEN", xsrfCookie.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginAdminJson))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.datos.rol").value("ADMIN"))
                .andReturn();

        MockHttpSession sesionAdmin = (MockHttpSession) adminLoginResult.getRequest().getSession(false);
        assertThat(sesionAdmin).isNotNull();

        when(usuarioRepository.findAllByOrderByCreadoEnDesc()).thenReturn(List.of(admin, cliente));
        mockMvc.perform(get("/api/usuarios").session(sesionAdmin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.datos.length()").value(2));

        when(categoriaRepository.existsByNombreIgnoreCase("Nueva Categoría")).thenReturn(false);
        when(categoriaRepository.save(any(Categoria.class))).thenAnswer(inv -> {
            Categoria c = inv.getArgument(0);
            c.setId(99L);
            c.prePersist();
            return c;
        });

        mockMvc.perform(post("/api/categorias")
                        .session(sesionAdmin)
                        .cookie(xsrfCookie)
                        .header("X-XSRF-TOKEN", xsrfCookie.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(nuevaCatJson))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.datos.id").value(99));
    }

    @Test
    void verificaVistasEstaticasRealesIndexYLogin() throws Exception {
        String htmlIndex = mockMvc.perform(get("/index.html"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_HTML))
                .andReturn()
                .getResponse()
                .getContentAsString();

        assertThat(htmlIndex)
                .contains("/api/categorias/activas")
                .contains("/api/productos/disponibles")
                .contains("/api/promociones/vigentes")
                .contains("alerta-error-api")
                .contains("btn-reintentar-catalogo");

        String htmlLogin = mockMvc.perform(get("/login.html"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_HTML))
                .andReturn()
                .getResponse()
                .getContentAsString();

        assertThat(htmlLogin)
                .contains("/api/auth/login")
                .contains("/api/auth/registro-cliente")
                .contains("/api/auth/csrf")
                .contains("['localhost', '127.0.0.1'].includes(window.location.hostname)")
                .doesNotContain("value=\"password\"");
    }

    @Test
    void verificaEndpointsYVistasEstaticasDeFase4() throws Exception {
        // 1. Endpoint público de consulta de mesas disponibles -> 200 OK
        when(mesaRepository.findByActivaTrueAndEstadoOrderByNumeroAsc(any())).thenReturn(Collections.emptyList());
        mockMvc.perform(get("/api/mesas/disponibles"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.exito").value(true));

        // 2. Endpoints protegidos de mesas activas, pedidos, reservas y pagos sin sesión -> 401 Unauthorized
        mockMvc.perform(get("/api/mesas/activas"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/pedidos/mis-pedidos"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/reservas/mis-reservas"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/pagos"))
                .andExpect(status().isUnauthorized());

        // 3. Vistas estáticas de Fase 4 (/cliente/index.html, /cliente/app.js, /mozo/index.html, /mozo/app.js)
        String htmlCliente = mockMvc.perform(get("/cliente/index.html"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_HTML))
                .andReturn().getResponse().getContentAsString();
        assertThat(htmlCliente).contains("/cliente/app.js");

        String jsCliente = mockMvc.perform(get("/cliente/app.js"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(jsCliente)
                .contains("/api/pedidos")
                .contains("/api/reservas")
                .contains("/api/pagos");

        String htmlMozo = mockMvc.perform(get("/mozo/index.html"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_HTML))
                .andReturn().getResponse().getContentAsString();
        assertThat(htmlMozo).contains("/mozo/app.js");

        String jsMozo = mockMvc.perform(get("/mozo/app.js"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(jsMozo)
                .contains("/api/mesas/activas")
                .contains("/api/pedidos")
                .contains("/api/pagos")
                .contains("/api/reservas");
    }
}
