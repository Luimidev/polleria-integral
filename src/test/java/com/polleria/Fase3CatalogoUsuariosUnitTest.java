package com.polleria;

import com.polleria.dto.request.CategoriaRequest;
import com.polleria.dto.request.LoginRequest;
import com.polleria.dto.request.ProductoRequest;
import com.polleria.dto.request.PromocionProductoItemRequest;
import com.polleria.dto.request.PromocionRequest;
import com.polleria.dto.request.RegistroClienteRequest;
import com.polleria.dto.request.UsuarioRequest;
import com.polleria.dto.response.AuthResponse;
import com.polleria.dto.response.CategoriaResponse;
import com.polleria.dto.response.ProductoResponse;
import com.polleria.dto.response.PromocionResponse;
import com.polleria.dto.response.UsuarioResponse;
import com.polleria.enums.NombreRol;
import com.polleria.exception.BusinessRuleException;
import com.polleria.exception.ConflictException;
import com.polleria.mapper.CatalogoMapper;
import com.polleria.mapper.UsuarioMapper;
import com.polleria.model.Categoria;
import com.polleria.model.Producto;
import com.polleria.model.Promocion;
import com.polleria.model.Rol;
import com.polleria.model.Usuario;
import com.polleria.repository.CategoriaRepository;
import com.polleria.repository.ProductoRepository;
import com.polleria.repository.PromocionRepository;
import com.polleria.repository.RolRepository;
import com.polleria.repository.UsuarioRepository;
import com.polleria.security.CustomUserDetails;
import com.polleria.security.SecurityUtils;
import com.polleria.service.AuthService;
import com.polleria.service.CategoriaService;
import com.polleria.service.ProductoService;
import com.polleria.service.PromocionService;
import com.polleria.service.UsuarioService;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@Tag("unit")
class Fase3CatalogoUsuariosUnitTest {

    private final CatalogoMapper catalogoMapper = new CatalogoMapper();
    private final UsuarioMapper usuarioMapper = new UsuarioMapper();
    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    @Test
    void categoriaServiceCreaYValidaDuplicados() {
        CategoriaRepository categoriaRepository = mock(CategoriaRepository.class);
        CategoriaService categoriaService = new CategoriaService(categoriaRepository, catalogoMapper);

        when(categoriaRepository.existsByNombreIgnoreCase("Pollos a la Brasa")).thenReturn(false);
        when(categoriaRepository.save(any(Categoria.class))).thenAnswer(inv -> {
            Categoria cat = inv.getArgument(0);
            cat.setId(1L);
            cat.prePersist();
            return cat;
        });

        CategoriaResponse creada = categoriaService.crear(
                new CategoriaRequest("Pollos a la Brasa", "Clásicos al carbón", 1, true)
        );

        assertThat(creada.id()).isEqualTo(1L);
        assertThat(creada.nombre()).isEqualTo("Pollos a la Brasa");
        assertThat(creada.activa()).isTrue();

        when(categoriaRepository.existsByNombreIgnoreCase("Pollos a la Brasa")).thenReturn(true);
        assertThatThrownBy(() -> categoriaService.crear(
                new CategoriaRequest("Pollos a la Brasa", "Duplicado", 2, true)
        )).isInstanceOf(ConflictException.class);
    }

    @Test
    void productoServiceCreaActualizaStockYValidaReglas() {
        ProductoRepository productoRepository = mock(ProductoRepository.class);
        CategoriaRepository categoriaRepository = mock(CategoriaRepository.class);
        ProductoService productoService = new ProductoService(productoRepository, categoriaRepository, catalogoMapper);

        Categoria cat = new Categoria();
        cat.setId(1L);
        cat.setNombre("Pollos a la Brasa");
        cat.setActiva(true);

        when(productoRepository.existsByCodigoIgnoreCase("POL-ENT-01")).thenReturn(false);
        when(categoriaRepository.findById(1L)).thenReturn(Optional.of(cat));
        when(productoRepository.save(any(Producto.class))).thenAnswer(inv -> {
            Producto p = inv.getArgument(0);
            p.setId(10L);
            p.prePersist();
            return p;
        });

        ProductoResponse creado = productoService.crear(new ProductoRequest(
                1L, "pol-ent-01", "1 Pollo a la Brasa Clásico",
                "Con papas y ensalada", new BigDecimal("68.00"), 40, 20, null, true
        ));

        assertThat(creado.id()).isEqualTo(10L);
        assertThat(creado.codigo()).isEqualTo("POL-ENT-01");
        assertThat(creado.precio()).isEqualByComparingTo("68.00");
        assertThat(creado.stockDiario()).isEqualTo(40);

        Producto existente = new Producto();
        existente.setId(10L);
        existente.setCategoria(cat);
        existente.setCodigo("POL-ENT-01");
        existente.setNombre("1 Pollo a la Brasa Clásico");
        existente.setPrecio(new BigDecimal("68.00"));
        existente.setStockDiario(40);
        existente.setDisponible(true);

        when(productoRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(existente));

        ProductoResponse stockActualizado = productoService.actualizarStock(10L, 15, true);
        assertThat(stockActualizado.stockDiario()).isEqualTo(15);

        assertThatThrownBy(() -> productoService.actualizarStock(10L, -5, true))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void promocionServiceCalculaAhorroYValidaFechas() {
        PromocionRepository promocionRepository = mock(PromocionRepository.class);
        ProductoRepository productoRepository = mock(ProductoRepository.class);
        PromocionService promocionService = new PromocionService(promocionRepository, productoRepository, catalogoMapper);

        Categoria cat = new Categoria();
        cat.setId(1L);
        cat.setNombre("Pollos a la Brasa");

        Producto pollo = new Producto();
        pollo.setId(1L);
        pollo.setCategoria(cat);
        pollo.setCodigo("POL-ENT-01");
        pollo.setNombre("1 Pollo a la Brasa Clásico");
        pollo.setPrecio(new BigDecimal("68.00"));

        Producto gaseosa = new Producto();
        gaseosa.setId(7L);
        gaseosa.setCategoria(cat);
        gaseosa.setCodigo("BEB-INK-15");
        gaseosa.setNombre("Inca Kola 1.5 L");
        gaseosa.setPrecio(new BigDecimal("12.00"));

        when(promocionRepository.existsByCodigoIgnoreCase("PROMO-FAM-01")).thenReturn(false);
        when(productoRepository.findWithCategoriaById(1L)).thenReturn(Optional.of(pollo));
        when(productoRepository.findWithCategoriaById(7L)).thenReturn(Optional.of(gaseosa));
        when(promocionRepository.save(any(Promocion.class))).thenAnswer(inv -> {
            Promocion promo = inv.getArgument(0);
            promo.setId(5L);
            promo.prePersist();
            return promo;
        });

        PromocionRequest requestValida = new PromocionRequest(
                "promo-fam-01",
                "Combo Familiar",
                "1 Pollo + Gaseosa 1.5L",
                new BigDecimal("72.90"),
                LocalDate.now().minusDays(1),
                LocalDate.now().plusDays(30),
                null,
                true,
                List.of(
                        new PromocionProductoItemRequest(1L, 1),
                        new PromocionProductoItemRequest(7L, 1)
                )
        );

        PromocionResponse respuesta = promocionService.crear(requestValida);
        assertThat(respuesta.id()).isEqualTo(5L);
        assertThat(respuesta.codigo()).isEqualTo("PROMO-FAM-01");
        assertThat(respuesta.precioRegularReferencial()).isEqualByComparingTo("80.00");
        assertThat(respuesta.ahorroEstimado()).isEqualByComparingTo("7.10");
        assertThat(respuesta.vigenteHoy()).isTrue();
        assertThat(respuesta.items()).hasSize(2);

        PromocionRequest fechasInvalidas = new PromocionRequest(
                "PROMO-ERR",
                "Promo Inválida",
                "Fechas invertidas",
                new BigDecimal("50.00"),
                LocalDate.now().plusDays(10),
                LocalDate.now().minusDays(1),
                null,
                true,
                List.of(new PromocionProductoItemRequest(1L, 1))
        );

        assertThatThrownBy(() -> promocionService.crear(fechasInvalidas))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void usuarioServiceYAuthServiceGestionanUsuariosYSesionHttp() {
        UsuarioRepository usuarioRepository = mock(UsuarioRepository.class);
        RolRepository rolRepository = mock(RolRepository.class);
        SecurityUtils securityUtils = new SecurityUtils();

        UsuarioService usuarioService = new UsuarioService(
                usuarioRepository, rolRepository, passwordEncoder, usuarioMapper, securityUtils
        );

        Rol rolMozo = new Rol(NombreRol.MOZO, "Personal de salón");
        rolMozo.setId(2L);

        when(usuarioRepository.existsByEmailIgnoreCase("mozo.nuevo@polleria.com")).thenReturn(false);
        when(usuarioRepository.existsByDni("71234567")).thenReturn(false);
        when(rolRepository.findByNombre(NombreRol.MOZO)).thenReturn(Optional.of(rolMozo));
        when(usuarioRepository.save(any(Usuario.class))).thenAnswer(inv -> {
            Usuario u = inv.getArgument(0);
            u.setId(20L);
            u.prePersist();
            return u;
        });

        UsuarioResponse usuarioCreado = usuarioService.crearUsuario(new UsuarioRequest(
                NombreRol.MOZO, "Luis", "Paredes", "71234567",
                "Mozo.Nuevo@polleria.com", "987654321", "Av. Arequipa 120", "secret123", true
        ));

        assertThat(usuarioCreado.id()).isEqualTo(20L);
        assertThat(usuarioCreado.email()).isEqualTo("mozo.nuevo@polleria.com");
        assertThat(usuarioCreado.rol()).isEqualTo(NombreRol.MOZO);

        // Prueba de AuthService (login y registro de cliente con persistencia en sesión HTTP)
        AuthenticationManager authManager = mock(AuthenticationManager.class);
        HttpSessionSecurityContextRepository contextRepo = new HttpSessionSecurityContextRepository();
        AuthService authService = new AuthService(
                authManager, contextRepo, usuarioRepository, rolRepository, passwordEncoder, usuarioMapper, securityUtils
        );

        Rol rolAdmin = new Rol(NombreRol.ADMIN, "Administrador");
        rolAdmin.setId(1L);
        Usuario adminEntity = new Usuario();
        adminEntity.setId(1L);
        adminEntity.setRol(rolAdmin);
        adminEntity.setNombres("Carlos");
        adminEntity.setApellidos("Mendoza");
        adminEntity.setEmail("admin@polleria.com");
        adminEntity.setPasswordHash(passwordEncoder.encode("password"));
        adminEntity.setActivo(true);

        CustomUserDetails adminPrincipal = new CustomUserDetails(adminEntity);
        when(authManager.authenticate(any())).thenReturn(
                new UsernamePasswordAuthenticationToken(adminPrincipal, null, adminPrincipal.getAuthorities())
        );

        MockHttpServletRequest httpReq = new MockHttpServletRequest("POST", "/api/auth/login");
        MockHttpServletResponse httpRes = new MockHttpServletResponse();

        AuthResponse authAdmin = authService.login(
                new LoginRequest("admin@polleria.com", "password"), httpReq, httpRes
        );

        assertThat(authAdmin.rol()).isEqualTo(NombreRol.ADMIN);
        assertThat(authAdmin.rutaDestino()).isEqualTo("/admin/index.html");

        // Verificar que la sesión actual quedó autenticada en SecurityContextHolder
        AuthResponse sesionActual = authService.obtenerSesionActual();
        assertThat(sesionActual.email()).isEqualTo("admin@polleria.com");

        // Verificar bloqueo de auto-desactivación del propio usuario en sesión
        assertThatThrownBy(() -> usuarioService.cambiarEstado(1L, false))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("propia cuenta");

        // Verificar cierre de sesión
        authService.logout(httpReq, httpRes);
        assertThatThrownBy(authService::obtenerSesionActual)
                .isInstanceOf(BusinessRuleException.class);

        // Verificar registro de nuevo cliente
        Rol rolCliente = new Rol(NombreRol.CLIENTE, "Cliente");
        rolCliente.setId(5L);
        when(rolRepository.findByNombre(NombreRol.CLIENTE)).thenReturn(Optional.of(rolCliente));
        when(usuarioRepository.existsByEmailIgnoreCase("cliente.nuevo@correo.com")).thenReturn(false);

        MockHttpServletRequest regReq = new MockHttpServletRequest("POST", "/api/auth/registro-cliente");
        MockHttpServletResponse regRes = new MockHttpServletResponse();

        AuthResponse clienteRegistrado = authService.registrarCliente(
                new RegistroClienteRequest(
                        "Lucía", "Salazar", "76543210",
                        "cliente.nuevo@correo.com", "999111222", "Jr. Los Olivos 321", "clave123"
                ),
                regReq, regRes
        );

        assertThat(clienteRegistrado.rol()).isEqualTo(NombreRol.CLIENTE);
        assertThat(clienteRegistrado.rutaDestino()).isEqualTo("/cliente/index.html");
        authService.logout(regReq, regRes);
    }
}
