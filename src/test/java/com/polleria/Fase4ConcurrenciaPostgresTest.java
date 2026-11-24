package com.polleria;

import com.polleria.dto.request.CambioEstadoPedidoRequest;
import com.polleria.dto.request.CambioEstadoReservaRequest;
import com.polleria.dto.request.DetallePedidoRequest;
import com.polleria.dto.request.PedidoRequest;
import com.polleria.dto.request.ReservaRequest;
import com.polleria.dto.response.PedidoResponse;
import com.polleria.enums.EstadoMesa;
import com.polleria.enums.EstadoPedido;
import com.polleria.enums.EstadoReserva;
import com.polleria.enums.NombreRol;
import com.polleria.enums.TipoPedido;
import com.polleria.model.Categoria;
import com.polleria.model.Mesa;
import com.polleria.model.Producto;
import com.polleria.model.Promocion;
import com.polleria.model.PromocionProducto;
import com.polleria.model.Rol;
import com.polleria.model.Usuario;
import com.polleria.repository.ProductoRepository;
import com.polleria.security.CustomUserDetails;
import com.polleria.service.PedidoService;
import com.polleria.service.ProductoService;
import com.polleria.service.ReservaService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Pruebas de concurrencia REAL contra un clúster PostgreSQL temporal y aislado.
 *
 * <p>Seguridad: la clase solo se habilita si {@code TEST_PG_URL} apunta EXACTAMENTE al clúster aislado
 * ({@code 127.0.0.1|localhost:55432/polleria_test}, creado por {@code scripts/pg-aislado.ps1}). Con
 * cualquier otro valor (por ejemplo la base de desarrollo en el puerto 5432) la clase se omite y no
 * llega a abrirse ninguna conexión. Además se verifica el puerto y la base reales antes de sembrar datos.
 * El esquema se crea con Hibernate {@code create-drop} únicamente en ese clúster descartable.
 *
 * <p>Limitación: las carreras son probabilísticas. Un resultado verde NO es una prueba de ausencia de
 * deadlocks; la garantía formal es el invariante de orden de bloqueos verificado en las pruebas unitarias.
 * Estas pruebas son una guarda de regresión y pueden dar falsos negativos.
 */
@Tag("concurrency")
@EnabledIfEnvironmentVariable(
        named = "TEST_PG_URL",
        matches = "jdbc:postgresql://(127\\.0\\.0\\.1|localhost):55432/polleria_test",
        disabledReason = "Requiere el clúster aislado: ejecutar scripts/pg-aislado.ps1 iniciar y definir TEST_PG_URL"
)
@SpringBootTest
class Fase4ConcurrenciaPostgresTest {

    @DynamicPropertySource
    static void propiedades(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> System.getenv("TEST_PG_URL"));
        registry.add("spring.datasource.username", () -> System.getenv().getOrDefault("TEST_PG_USER", "polleria_test"));
        registry.add("spring.datasource.password", () -> "");
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "create-drop");
        registry.add("spring.datasource.hikari.maximum-pool-size", () -> "40");
    }

    @Autowired
    private PedidoService pedidoService;
    @Autowired
    private ReservaService reservaService;
    @Autowired
    private ProductoService productoService;
    @Autowired
    private ProductoRepository productoRepository;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private PlatformTransactionManager transactionManager;
    @PersistenceContext
    private EntityManager em;

    private static ExecutorService pool;
    private static Usuario admin;
    private static Long categoriaId;
    private TransactionTemplate tx;

    // ---------------------------------------------------------------------------------------------
    // Infraestructura
    // ---------------------------------------------------------------------------------------------

    @BeforeAll
    static void crearPool() {
        pool = Executors.newFixedThreadPool(16);
    }

    @AfterAll
    static void cerrarPool() {
        pool.shutdownNow();
    }

    private void prepararSiHaceFalta() {
        if (tx == null) {
            tx = new TransactionTemplate(transactionManager);
        }
        // Salvaguarda adicional: nunca sembrar datos si no es el clúster aislado.
        Integer puerto = jdbc.queryForObject("SELECT inet_server_port()", Integer.class);
        String base = jdbc.queryForObject("SELECT current_database()", String.class);
        assertThat(puerto).as("puerto del servidor").isEqualTo(55432);
        assertThat(base).as("base de datos").isEqualTo("polleria_test");
        if (admin == null) {
            admin = tx.execute(s -> {
                Rol rol = new Rol(NombreRol.ADMIN, "Administrador de pruebas");
                em.persist(rol);
                Usuario u = new Usuario();
                u.setRol(rol);
                u.setNombres("Admin");
                u.setApellidos("Concurrencia");
                u.setEmail("admin-" + UUID.randomUUID() + "@test.local");
                u.setTelefono("999999999");
                u.setPasswordHash("no-se-usa");
                u.setActivo(true);
                em.persist(u);
                return u;
            });
            categoriaId = tx.execute(s -> {
                Categoria c = new Categoria();
                c.setNombre("Categoria de pruebas");
                c.setOrdenVisual(1);
                c.setActiva(true);
                em.persist(c);
                return c.getId();
            });
        }
    }

    private void autenticar() {
        CustomUserDetails detalles = new CustomUserDetails(admin);
        SecurityContext contexto = SecurityContextHolder.createEmptyContext();
        contexto.setAuthentication(new UsernamePasswordAuthenticationToken(detalles, null, detalles.getAuthorities()));
        SecurityContextHolder.setContext(contexto);
    }

    private record Resultado(Object valor, Throwable error) {
        boolean ok() {
            return error == null;
        }

        boolean esDeadlock() {
            for (Throwable t = error; t != null; t = t.getCause()) {
                if (t instanceof SQLException sql && "40P01".equals(sql.getSQLState())) {
                    return true;
                }
                if (t.getMessage() != null && t.getMessage().toLowerCase().contains("deadlock detected")) {
                    return true;
                }
                if (t.getCause() == t) {
                    break;
                }
            }
            return false;
        }

        String resumen() {
            return ok() ? "OK" : error.getClass().getSimpleName() + ": " + error.getMessage();
        }
    }

    /** Ejecuta todas las tareas a la vez (barrera) con el usuario administrador autenticado en cada hilo. */
    private <T> List<Resultado> enParalelo(List<Callable<T>> tareas) throws Exception {
        CyclicBarrier barrera = new CyclicBarrier(tareas.size());
        List<Future<Resultado>> futuros = new ArrayList<>();
        for (Callable<T> tarea : tareas) {
            futuros.add(pool.submit(() -> {
                autenticar();
                try {
                    barrera.await(30, TimeUnit.SECONDS);
                    return new Resultado(tarea.call(), null);
                } catch (Throwable t) {
                    return new Resultado(null, t);
                } finally {
                    SecurityContextHolder.clearContext();
                }
            }));
        }
        List<Resultado> resultados = new ArrayList<>();
        for (Future<Resultado> f : futuros) {
            resultados.add(f.get(120, TimeUnit.SECONDS));
        }
        return resultados;
    }

    private Long nuevoProducto(int stock) {
        return tx.execute(s -> {
            Producto p = new Producto();
            p.setCategoria(em.getReference(Categoria.class, categoriaId));
            p.setCodigo("P" + UUID.randomUUID().toString().substring(0, 8).toUpperCase());
            p.setNombre("Producto " + UUID.randomUUID().toString().substring(0, 6));
            p.setPrecio(new BigDecimal("10.00"));
            p.setStockDiario(stock);
            p.setDisponible(true);
            em.persist(p);
            return p.getId();
        });
    }

    private Long nuevaMesa() {
        return tx.execute(s -> {
            Mesa m = new Mesa();
            m.setNumero("M" + UUID.randomUUID().toString().substring(0, 8).toUpperCase());
            m.setCapacidad(6);
            m.setEstado(EstadoMesa.DISPONIBLE);
            m.setActiva(true);
            em.persist(m);
            return m.getId();
        });
    }

    private Long nuevaPromocion(Long productoId, int cantidadPorUnidad) {
        return tx.execute(s -> {
            Promocion promo = new Promocion();
            promo.setCodigo("PR" + UUID.randomUUID().toString().substring(0, 8).toUpperCase());
            promo.setNombre("Promo de pruebas");
            promo.setDescripcion("Promocion para pruebas de concurrencia");
            promo.setPrecioPromocional(new BigDecimal("15.00"));
            promo.setFechaInicio(LocalDate.now().minusDays(1));
            promo.setFechaFin(LocalDate.now().plusDays(30));
            promo.setActiva(true);
            promo.agregarProducto(new PromocionProducto(promo, em.getReference(Producto.class, productoId), cantidadPorUnidad));
            em.persist(promo);
            return promo.getId();
        });
    }

    private int stock(Long productoId) {
        return jdbc.queryForObject("SELECT stock_diario FROM productos WHERE id = ?", Integer.class, productoId);
    }

    private String estadoMesa(Long mesaId) {
        return jdbc.queryForObject("SELECT estado FROM mesas WHERE id = ?", String.class, mesaId);
    }

    private static DetallePedidoRequest linea(Long productoId, int cantidad) {
        return new DetallePedidoRequest(productoId, null, cantidad, null);
    }

    private static PedidoRequest pedidoSalon(Long mesaId, DetallePedidoRequest... items) {
        return new PedidoRequest(TipoPedido.SALON, null, null, mesaId, null, null, null, null, null, null, null, List.of(items));
    }

    private static PedidoRequest pedidoRecojo(DetallePedidoRequest... items) {
        return new PedidoRequest(TipoPedido.RECOJO_TIENDA, null, "Cliente concurrente", null, null, null, null, null, null, null, null,
                List.of(items));
    }

    private Long crearPedidoComoAdmin(PedidoRequest request) {
        autenticar();
        try {
            PedidoResponse r = pedidoService.crear(request);
            return r.id();
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    private static long contar(List<Resultado> resultados, java.util.function.Predicate<Resultado> filtro) {
        return resultados.stream().filter(filtro).count();
    }

    // ---------------------------------------------------------------------------------------------
    // Escenarios
    // ---------------------------------------------------------------------------------------------

    /** AB-BA entre productos: [A,B] contra [B,A]. Debe terminar sin deadlock y con stock exacto. */
    @Test
    @Timeout(300)
    void productosEnOrdenCruzadoNoProducenDeadlock() throws Exception {
        prepararSiHaceFalta();
        Long a = nuevoProducto(100_000);
        Long b = nuevoProducto(100_000);
        int iteraciones = 150;
        int deadlocks = 0;
        int exitos = 0;
        List<String> otros = new ArrayList<>();

        for (int i = 0; i < iteraciones; i++) {
            List<Resultado> rs = enParalelo(List.<Callable<Long>>of(
                    () -> pedidoService.crear(pedidoRecojo(linea(a, 1), linea(b, 1))).id(),
                    () -> pedidoService.crear(pedidoRecojo(linea(b, 1), linea(a, 1))).id()
            ));
            for (Resultado r : rs) {
                if (r.ok()) {
                    exitos++;
                } else if (r.esDeadlock()) {
                    deadlocks++;
                } else {
                    otros.add(r.resumen());
                }
            }
        }
        System.out.printf("[CONC] cruzado: iteraciones=%d exitos=%d deadlocks=%d otros=%d%n", iteraciones, exitos, deadlocks, otros.size());

        assertThat(otros).as("errores inesperados").isEmpty();
        assertThat(deadlocks).as("transacciones abortadas por deadlock (40P01)").isZero();
        assertThat(stock(a)).as("stock A").isEqualTo(100_000 - exitos);
        assertThat(stock(b)).as("stock B").isEqualTo(100_000 - exitos);
    }

    /**
     * Cancelar un pedido de salón mientras se crea otro en la misma mesa y con el mismo producto.
     * Antes: ciclo Mesa/Producto (deadlock) y liberación de mesa con pedido activo.
     */
    @Test
    @Timeout(600)
    void cancelarYCrearEnLaMismaMesaYProductoNoProducenDeadlockNiEstadoIncoherente() throws Exception {
        prepararSiHaceFalta();
        int iteraciones = 120;
        int deadlocks = 0;
        int incoherentes = 0;
        int stockIncorrecto = 0;
        List<String> otros = new ArrayList<>();

        for (int i = 0; i < iteraciones; i++) {
            Long mesa = nuevaMesa();
            Long x = nuevoProducto(1_000);
            Long p1 = crearPedidoComoAdmin(pedidoSalon(mesa, linea(x, 1)));   // stock 999, mesa OCUPADA

            List<Resultado> rs = enParalelo(List.<Callable<Object>>of(
                    () -> pedidoService.cambiarEstado(p1, new CambioEstadoPedidoRequest(EstadoPedido.CANCELADO, "carrera")),
                    () -> pedidoService.crear(pedidoSalon(mesa, linea(x, 1)))
            ));
            Resultado cancelar = rs.get(0);
            Resultado crear = rs.get(1);
            for (Resultado r : rs) {
                if (!r.ok()) {
                    if (r.esDeadlock()) {
                        deadlocks++;
                    } else {
                        otros.add(r.resumen());
                    }
                }
            }
            if (crear.ok() && !"OCUPADA".equals(estadoMesa(mesa))) {
                incoherentes++;   // existe un pedido activo y la mesa no está OCUPADA
            }
            if (!cancelar.ok() || !crear.ok()) {
                continue; // el fallo ya se contabilizó (deadlock u otro error); el stock esperado no está definido
            }
            // 1000 - 1 (pedido P1) + 1 (reposición al cancelar P1) - 1 (pedido P2) = 999
            if (stock(x) != 999) {
                stockIncorrecto++;
            }
        }
        System.out.printf("[CONC] cancelar+crear: iteraciones=%d deadlocks=%d mesaIncoherente=%d stockIncorrecto=%d otros=%d%n",
                iteraciones, deadlocks, incoherentes, stockIncorrecto, otros.size());

        assertThat(otros).as("errores inesperados").isEmpty();
        assertThat(deadlocks).as("transacciones abortadas por deadlock (40P01)").isZero();
        assertThat(incoherentes).as("mesa liberada con un pedido activo").isZero();
        assertThat(stockIncorrecto).as("stock distinto del esperado").isZero();
    }

    /**
     * Frescura bajo bloqueo (cancelación). B retiene el bloqueo del producto 700 ms y descuenta 1; la
     * cancelación (que repone 10) espera ese bloqueo. Esperado: 100 - 10 (pedido) - 1 (B) + 10 = 99.
     * Si la cancelación usara el stock leído ANTES de esperar (obsoleto) el resultado sería 100.
     */
    @Test
    @Timeout(120)
    void cancelacionNoPisaUnDescuentoConcurrenteDeStock() throws Exception {
        prepararSiHaceFalta();
        Long x = nuevoProducto(100);
        Long pedido = crearPedidoComoAdmin(pedidoRecojo(linea(x, 10)));
        assertThat(stock(x)).isEqualTo(90);

        CountDownLatch bloqueado = new CountDownLatch(1);
        Future<?> retenedor = retenerProductoYDescontarUno(x, bloqueado);
        assertThat(bloqueado.await(20, TimeUnit.SECONDS)).isTrue();

        List<Resultado> rs = enParalelo(List.<Callable<Object>>of(
                () -> pedidoService.cambiarEstado(pedido, new CambioEstadoPedidoRequest(EstadoPedido.CANCELADO, "cancelacion"))
        ));
        retenedor.get(30, TimeUnit.SECONDS);

        System.out.println("[CONC] cancelacion vs descuento: resultado=" + rs.get(0).resumen() + " stockFinal=" + stock(x));
        assertThat(rs.get(0).ok()).as(rs.get(0).resumen()).isTrue();
        assertThat(stock(x)).as("stock final (esperado 99; 100 indica lectura obsoleta que pisó el descuento de B)").isEqualTo(99);
    }

    /**
     * Frescura bajo bloqueo (creación con promoción). La promoción necesita 2 unidades de X por cada una vendida.
     * B retiene el bloqueo y descuenta 1. Esperado: 50 - 1 (B) - 2 (pedido) = 47; obsoleto daría 48.
     */
    @Test
    @Timeout(120)
    void crearConPromocionNoPisaUnDescuentoConcurrenteDeStock() throws Exception {
        prepararSiHaceFalta();
        Long x = nuevoProducto(50);
        Long promo = nuevaPromocion(x, 2);

        CountDownLatch bloqueado = new CountDownLatch(1);
        Future<?> retenedor = retenerProductoYDescontarUno(x, bloqueado);
        assertThat(bloqueado.await(20, TimeUnit.SECONDS)).isTrue();

        List<Resultado> rs = enParalelo(List.<Callable<Object>>of(
                () -> pedidoService.crear(pedidoRecojo(new DetallePedidoRequest(null, promo, 1, null)))
        ));
        retenedor.get(30, TimeUnit.SECONDS);

        System.out.println("[CONC] promocion vs descuento: resultado=" + rs.get(0).resumen() + " stockFinal=" + stock(x));
        assertThat(rs.get(0).ok()).as(rs.get(0).resumen()).isTrue();
        assertThat(stock(x)).as("stock final (esperado 47; 48 indica lectura obsoleta que pisó el descuento de B)").isEqualTo(47);
    }

    /** Dos cancelaciones simultáneas del mismo pedido: una sola gana y el stock se repone una vez. */
    @Test
    @Timeout(300)
    void dobleCancelacionSimultaneaRestauraElStockUnaSolaVez() throws Exception {
        prepararSiHaceFalta();
        int iteraciones = 40;
        int incorrectos = 0;
        List<String> otros = new ArrayList<>();
        for (int i = 0; i < iteraciones; i++) {
            Long x = nuevoProducto(100);
            Long pedido = crearPedidoComoAdmin(pedidoRecojo(linea(x, 10)));
            List<Resultado> rs = enParalelo(List.<Callable<Object>>of(
                    () -> pedidoService.cambiarEstado(pedido, new CambioEstadoPedidoRequest(EstadoPedido.CANCELADO, "a")),
                    () -> pedidoService.cambiarEstado(pedido, new CambioEstadoPedidoRequest(EstadoPedido.CANCELADO, "b"))
            ));
            long ganadoras = contar(rs, Resultado::ok);
            for (Resultado r : rs) {
                if (!r.ok() && (r.esDeadlock() || !r.resumen().contains("BusinessRuleException"))) {
                    otros.add(r.resumen());
                }
            }
            if (ganadoras != 1 || stock(x) != 100) {
                incorrectos++;
            }
        }
        System.out.printf("[CONC] doble cancelacion: iteraciones=%d incorrectos=%d otros=%d%n", iteraciones, incorrectos, otros.size());
        assertThat(otros).as("errores inesperados").isEmpty();
        assertThat(incorrectos).as("iteraciones con más de una cancelación o stock distinto de 100").isZero();
    }

    /** Varias reservas simultáneas de la misma mesa y horario: solo una puede ganar. */
    @Test
    @Timeout(120)
    void reservasSimultaneasDeLaMismaMesaSoloUnaGana() throws Exception {
        prepararSiHaceFalta();
        for (int i = 0; i < 10; i++) {
            Long mesa = nuevaMesa();
            OffsetDateTime inicio = OffsetDateTime.now().plusDays(1).withHour(20).withMinute(0).withSecond(0).withNano(0);
            List<Callable<Object>> tareas = new ArrayList<>();
            for (int k = 0; k < 6; k++) {
                tareas.add(() -> reservaService.crear(new ReservaRequest(null, mesa, inicio, 60, 2, "concurrente")));
            }
            List<Resultado> rs = enParalelo(tareas);
            assertThat(contar(rs, Resultado::ok)).as("reservas aceptadas en la iteración " + i).isEqualTo(1);
            assertThat(contar(rs, Resultado::esDeadlock)).as("deadlocks").isZero();
        }
    }

    /** Confirmar y cancelar a la vez la misma reserva: sin deadlock y con un estado final válido. */
    @Test
    @Timeout(300)
    void cambiosDeEstadoSimultaneosDeUnaReservaNoProducenDeadlock() throws Exception {
        prepararSiHaceFalta();
        int deadlocks = 0;
        List<String> otros = new ArrayList<>();
        for (int i = 0; i < 60; i++) {
            Long mesa = nuevaMesa();
            OffsetDateTime inicio = OffsetDateTime.now().plusHours(1).withNano(0);
            autenticar();
            Long reserva;
            try {
                reserva = reservaService.crear(new ReservaRequest(null, mesa, inicio, 60, 2, "x")).id();
            } finally {
                SecurityContextHolder.clearContext();
            }
            List<Resultado> rs = enParalelo(List.<Callable<Object>>of(
                    () -> reservaService.cambiarEstado(reserva, new CambioEstadoReservaRequest(EstadoReserva.CANCELADA, "c")),
                    () -> reservaService.cambiarEstado(reserva, new CambioEstadoReservaRequest(EstadoReserva.COMPLETADA, "k"))
            ));
            for (Resultado r : rs) {
                if (!r.ok()) {
                    if (r.esDeadlock()) {
                        deadlocks++;
                    } else if (!r.resumen().contains("BusinessRuleException")) {
                        otros.add(r.resumen());
                    }
                }
            }
        }
        System.out.printf("[CONC] reserva cambiarEstado: deadlocks=%d otros=%d%n", deadlocks, otros.size());
        assertThat(otros).as("errores inesperados").isEmpty();
        assertThat(deadlocks).as("transacciones abortadas por deadlock (40P01)").isZero();
    }

    // ---------------------------------------------------------------------------------------------

    /** Retiene el bloqueo de fila del producto 700 ms y luego descuenta una unidad (simula otra venta). */
    private Future<?> retenerProductoYDescontarUno(Long productoId, CountDownLatch bloqueado) {
        return pool.submit(() -> tx.executeWithoutResult(s -> {
            Producto p = productoRepository.findByIdForUpdate(productoId).orElseThrow();
            bloqueado.countDown();
            try {
                Thread.sleep(700);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            p.setStockDiario(p.getStockDiario() - 1);
            productoRepository.save(p);
        }));
    }
}
