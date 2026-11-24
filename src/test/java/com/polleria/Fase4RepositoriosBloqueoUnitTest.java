package com.polleria;

import com.polleria.enums.EstadoPedido;
import com.polleria.model.Mesa;
import com.polleria.model.Pedido;
import com.polleria.model.Producto;
import com.polleria.model.Reserva;
import com.polleria.repository.DetallePedidoRepository;
import com.polleria.repository.MesaRepository;
import com.polleria.repository.PedidoRepository;
import com.polleria.repository.ProductoRepository;
import com.polleria.repository.PromocionProductoRepository;
import com.polleria.repository.PromocionRepository;
import com.polleria.repository.ReservaRepository;
import com.polleria.repository.projection.DetalleDemandaProjection;
import com.polleria.repository.projection.ProductoCantidadProjection;
import com.polleria.repository.projection.PromocionComponenteProjection;
import com.polleria.support.LockRecorder;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.LockModeType;
import org.hibernate.Session;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.support.JpaRepositoryFactory;
import org.springframework.orm.jpa.LocalContainerEntityManagerFactoryBean;
import org.springframework.orm.jpa.vendor.HibernateJpaVendorAdapter;

import javax.sql.DataSource;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Pruebas unitarias aisladas (sin PostgreSQL ni red) para los contratos de bloqueo,
 * consultas escalares, proyecciones sin hidratación L1 y {@link LockRecorder} de la Etapa 1.
 */
@Tag("unit")
class Fase4RepositoriosBloqueoUnitTest {

    private static EntityManagerFactory emf;
    private static CapturadorJdbcMemoria jdbcMemoria;

    @BeforeAll
    static void inicializarMetamodeloOfflineSinBaseDeDatos() {
        jdbcMemoria = new CapturadorJdbcMemoria();
        jdbcMemoria.permitirConexionesEnMemoria(false);

        LocalContainerEntityManagerFactoryBean factoryBean = new LocalContainerEntityManagerFactoryBean();
        factoryBean.setDataSource(jdbcMemoria.dataSource());
        factoryBean.setPackagesToScan("com.polleria.model");
        factoryBean.setJpaVendorAdapter(new HibernateJpaVendorAdapter());

        Properties props = new Properties();
        props.setProperty("hibernate.dialect", "org.hibernate.dialect.PostgreSQLDialect");
        props.setProperty("hibernate.boot.allow_jdbc_metadata_access", "false");
        props.setProperty("hibernate.hbm2ddl.auto", "none");
        props.setProperty("hibernate.generate_statistics", "true");
        factoryBean.setJpaProperties(props);
        factoryBean.afterPropertiesSet();

        emf = factoryBean.getObject();
        assertThat(emf).isNotNull();
        assertThat(jdbcMemoria.conexionesSolicitadas())
                .as("El arranque del metamodelo JPA jamás debe abrir conexiones JDBC")
                .isZero();
    }

    @AfterAll
    static void cerrarMetamodelo() {
        if (emf != null) {
            emf.close();
        }
    }

    @Test
    void todosLosRepositoriosCompilanConsultasJpqlEnHibernate6SinTocarJdbc() {
        jdbcMemoria.permitirConexionesEnMemoria(false);
        try (EntityManager em = emf.createEntityManager()) {
            JpaRepositoryFactory factory = new JpaRepositoryFactory(em);
            assertThat(factory.getRepository(MesaRepository.class)).isNotNull();
            assertThat(factory.getRepository(ReservaRepository.class)).isNotNull();
            assertThat(factory.getRepository(PedidoRepository.class)).isNotNull();
            assertThat(factory.getRepository(ProductoRepository.class)).isNotNull();
            assertThat(factory.getRepository(DetallePedidoRepository.class)).isNotNull();
            assertThat(factory.getRepository(PromocionProductoRepository.class)).isNotNull();
            assertThat(factory.getRepository(PromocionRepository.class)).isNotNull();
        }
        assertThat(jdbcMemoria.conexionesSolicitadas()).isZero();
    }

    @Test
    void metodosDeBloqueoDeclaranPessimisticWriteSinEntityGraphYMantienenContratosExistentes() throws Exception {
        verificarMetodoBloqueoSinEntityGraph(MesaRepository.class.getMethod("findByIdForUpdate", Long.class));
        verificarMetodoBloqueoSinEntityGraph(ReservaRepository.class.getMethod("findByIdForUpdate", Long.class));
        verificarMetodoBloqueoSinEntityGraph(PedidoRepository.class.getMethod("findByIdForUpdate", Long.class));
        verificarMetodoBloqueoSinEntityGraph(ProductoRepository.class.getMethod("findByIdForUpdate", Long.class));
        verificarMetodoBloqueoSinEntityGraph(
                ProductoRepository.class.getMethod("findAllByIdInForUpdateOrderByIdAsc", Collection.class)
        );

        // Verificar que los contratos existentes con @EntityGraph sigan intactos
        assertThat(ReservaRepository.class.getMethod("findWithDetallesById", Long.class)
                .getAnnotation(EntityGraph.class)).isNotNull();
        assertThat(PedidoRepository.class.getMethod("findWithRelacionesById", Long.class)
                .getAnnotation(EntityGraph.class)).isNotNull();
        assertThat(ProductoRepository.class.getMethod("findWithCategoriaById", Long.class)
                .getAnnotation(EntityGraph.class)).isNotNull();
        assertThat(DetallePedidoRepository.class.getMethod("findByPedidoIdOrderByIdAsc", Long.class)
                .getAnnotation(EntityGraph.class)).isNotNull();
        assertThat(PromocionProductoRepository.class.getMethod("findByPromocionId", Long.class)
                .getAnnotation(EntityGraph.class)).isNotNull();
    }

    @Test
    void consultasEscalaresDeReservaYPedidoNoHidratanEntidadesEnCacheL1NiEmitenJoins() {
        jdbcMemoria.permitirConexionesEnMemoria(true);
        try (EntityManager em = emf.createEntityManager()) {
            Session session = em.unwrap(Session.class);
            JpaRepositoryFactory factory = new JpaRepositoryFactory(em);
            ReservaRepository reservaRepo = factory.getRepository(ReservaRepository.class);
            PedidoRepository pedidoRepo = factory.getRepository(PedidoRepository.class);

            // 1. ReservaRepository.findMesaIdById -> mesa_id presente y reserva inexistente
            jdbcMemoria.configurarFilaUnica(7L);
            assertThat(reservaRepo.findMesaIdById(100L)).contains(7L);
            assertThat(jdbcMemoria.ultimoSql())
                    .containsIgnoringCase("select")
                    .containsIgnoringCase("mesa_id")
                    .containsIgnoringCase("from reservas")
                    .doesNotContainIgnoringCase("join");
            assertThat(session.getStatistics().getEntityCount())
                    .as("findMesaIdById en ReservaRepository no debe cargar entidades en L1")
                    .isZero();

            jdbcMemoria.configurarResultado(List.of());
            assertThat(reservaRepo.findMesaIdById(999L)).isEmpty();

            // 2. PedidoRepository.findMesaIdById -> SALON (mesa_id=4), DELIVERY (mesa_id=null) e inexistente
            jdbcMemoria.configurarFilaUnica(4L);
            assertThat(pedidoRepo.findMesaIdById(500L)).contains(4L);
            assertThat(jdbcMemoria.ultimoSql())
                    .containsIgnoringCase("mesa_id")
                    .containsIgnoringCase("from pedidos")
                    .doesNotContainIgnoringCase("join");
            assertThat(session.getStatistics().getEntityCount())
                    .as("findMesaIdById en PedidoRepository no debe cargar Pedido ni Mesa en L1")
                    .isZero();

            jdbcMemoria.configurarFilaUnica((Object) null);
            assertThat(pedidoRepo.findMesaIdById(501L)).isEmpty();

            jdbcMemoria.configurarResultado(List.of());
            assertThat(pedidoRepo.findMesaIdById(999L)).isEmpty();

            // 3. Estados activos de mesa y consultas booleanas de pedidos activos sin hidratar entidades
            assertThat(PedidoRepository.ESTADOS_ACTIVOS_MESA).containsExactly(
                    EstadoPedido.PENDIENTE,
                    EstadoPedido.CONFIRMADO,
                    EstadoPedido.EN_PREPARACION,
                    EstadoPedido.LISTO
            );

            jdbcMemoria.configurarFilaUnica(Boolean.TRUE);
            boolean hayOtro = pedidoRepo.existsOtroPedidoActivoEnMesa(
                    4L, 500L, PedidoRepository.ESTADOS_ACTIVOS_MESA
            );
            assertThat(hayOtro).isTrue();
            assertThat(jdbcMemoria.ultimoSql())
                    .containsIgnoringCase("from pedidos")
                    .containsIgnoringCase("mesa_id=?")
                    .containsIgnoringCase("id<>?")
                    .doesNotContainIgnoringCase("join");
            assertThat(session.getStatistics().getEntityCount()).isZero();

            jdbcMemoria.configurarFilaUnica(Boolean.FALSE);
            boolean hayActivo = pedidoRepo.existsPedidoActivoEnMesa(
                    4L, PedidoRepository.ESTADOS_ACTIVOS_MESA
            );
            assertThat(hayActivo).isFalse();
            assertThat(jdbcMemoria.ultimoSql())
                    .containsIgnoringCase("from pedidos")
                    .containsIgnoringCase("mesa_id=?")
                    .doesNotContainIgnoringCase("join");
            assertThat(session.getStatistics().getEntityCount()).isZero();
        }
    }

    @Test
    void bloqueoPorLoteDeProductosYReservaGeneraForNoKeyUpdateOrdenadoSinJoinNiDistinct() {
        jdbcMemoria.permitirConexionesEnMemoria(true);
        try (EntityManager em = emf.createEntityManager()) {
            JpaRepositoryFactory factory = new JpaRepositoryFactory(em);
            ProductoRepository productoRepo = factory.getRepository(ProductoRepository.class);
            ReservaRepository reservaRepo = factory.getRepository(ReservaRepository.class);

            em.getTransaction().begin();
            try {
                // Colección nula o vacía -> cortocircuito en memoria sin disparar SQL
                jdbcMemoria.limpiarHistorialSql();
                assertThat(productoRepo.findAllByIdsForUpdateAsc(null)).isEmpty();
                assertThat(productoRepo.findAllByIdsForUpdateAsc(List.of())).isEmpty();
                assertThat(jdbcMemoria.historialSql()).isEmpty();

                // Elemento nulo en la colección -> fallo rápido explícito
                List<Long> conNulo = new ArrayList<>();
                conNulo.add(10L);
                conNulo.add(null);
                assertThatThrownBy(() -> productoRepo.findAllByIdsForUpdateAsc(conNulo))
                        .isInstanceOf(NullPointerException.class)
                        .hasMessageContaining("no puede ser nulo");

                // Colección desordenada y con duplicados [30, 10, 30, 20] -> 3 parámetros ordenados [10, 20, 30]
                jdbcMemoria.configurarResultado(List.of());
                productoRepo.findAllByIdsForUpdateAsc(List.of(30L, 10L, 30L, 20L));

                String sqlProductos = jdbcMemoria.ultimoSql().toLowerCase();
                assertThat(sqlProductos)
                        .contains("from productos")
                        .contains("in (?,?,?)")
                        .contains("order by")
                        .contains(".id")
                        .contains("for no key update")
                        .doesNotContain("distinct")
                        .doesNotContain("join");
                assertThat(jdbcMemoria.ultimosParametros()).containsExactly(10L, 20L, 30L);

                // ReservaRepository.findByIdForUpdate -> FOR NO KEY UPDATE sin JOIN
                jdbcMemoria.configurarResultado(List.of());
                reservaRepo.findByIdForUpdate(88L);
                String sqlReserva = jdbcMemoria.ultimoSql().toLowerCase();
                assertThat(sqlReserva)
                        .contains("from reservas")
                        .contains("for no key update")
                        .doesNotContain("join");
            } finally {
                em.getTransaction().rollback();
            }
        }
    }

    @Test
    void proyeccionesDeDemandaDeStockResuelvenParesProductoCantidadSinHidratarProductoEnL1() {
        jdbcMemoria.permitirConexionesEnMemoria(true);
        try (EntityManager em = emf.createEntityManager()) {
            Session session = em.unwrap(Session.class);
            JpaRepositoryFactory factory = new JpaRepositoryFactory(em);
            DetallePedidoRepository detalleRepo = factory.getRepository(DetallePedidoRepository.class);
            PromocionProductoRepository promoProdRepo = factory.getRepository(PromocionProductoRepository.class);

            // 1. DetallePedidoRepository.findDemandaByPedidoId -> soporta producto directo y promoción (exclusivos)
            jdbcMemoria.configurarResultado(List.of(
                    new Object[]{10L, null, 2},
                    new Object[]{null, 5L, 3}
            ));
            List<DetalleDemandaProjection> lineas = detalleRepo.findDemandaByPedidoId(600L);
            assertThat(lineas).containsExactly(
                    new DetalleDemandaProjection(10L, null, 2),
                    new DetalleDemandaProjection(null, 5L, 3)
            );
            assertThat(jdbcMemoria.ultimoSql())
                    .containsIgnoringCase("from detalles_pedido")
                    .doesNotContainIgnoringCase("join");
            assertThat(session.getStatistics().getEntityCount())
                    .as("Ninguna entidad Producto ni Promocion debe hidratarse en L1")
                    .isZero();

            // 2. DetallePedidoRepository.findDemandaProductosDirectosByPedidoId
            jdbcMemoria.configurarResultado(List.of(
                    new Object[]{7L, 1},
                    new Object[]{10L, 2}
            ));
            List<ProductoCantidadProjection> directos = detalleRepo.findDemandaProductosDirectosByPedidoId(600L);
            assertThat(directos).containsExactly(
                    new ProductoCantidadProjection(7L, 1),
                    new ProductoCantidadProjection(10L, 2)
            );
            assertThat(jdbcMemoria.ultimoSql())
                    .containsIgnoringCase("from detalles_pedido")
                    .containsIgnoringCase("producto_id is not null")
                    .containsIgnoringCase("order by")
                    .doesNotContainIgnoringCase("join");
            assertThat(session.getStatistics().getEntityCount()).isZero();

            // 3. PromocionProductoRepository.findProductosCantidadByPromocionId
            jdbcMemoria.configurarResultado(List.of(
                    new Object[]{1L, 1},
                    new Object[]{7L, 2}
            ));
            List<ProductoCantidadProjection> dePromo = promoProdRepo.findProductosCantidadByPromocionId(5L);
            assertThat(dePromo).containsExactly(
                    new ProductoCantidadProjection(1L, 1),
                    new ProductoCantidadProjection(7L, 2)
            );
            assertThat(jdbcMemoria.ultimoSql())
                    .containsIgnoringCase("from promocion_productos")
                    .containsIgnoringCase("order by")
                    .doesNotContainIgnoringCase("join");
            assertThat(session.getStatistics().getEntityCount()).isZero();

            // 4. PromocionProductoRepository.findComponentesByPromocionIdIn (lote multi-promoción)
            jdbcMemoria.configurarResultado(List.of(
                    new Object[]{5L, 1L, 1},
                    new Object[]{5L, 7L, 2},
                    new Object[]{6L, 10L, 1}
            ));
            List<PromocionComponenteProjection> lotePromos = promoProdRepo.findComponentesByPromocionIdIn(List.of(5L, 6L));
            assertThat(lotePromos).containsExactly(
                    new PromocionComponenteProjection(5L, 1L, 1),
                    new PromocionComponenteProjection(5L, 7L, 2),
                    new PromocionComponenteProjection(6L, 10L, 1)
            );
            assertThat(jdbcMemoria.ultimoSql())
                    .containsIgnoringCase("from promocion_productos")
                    .containsIgnoringCase("in (?,?)")
                    .containsIgnoringCase("order by")
                    .doesNotContainIgnoringCase("join");
            assertThat(session.getStatistics().getEntityCount()).isZero();
        }
    }

    @Test
    void lockRecorderRegistraSecuenciaRealYValidaJerarquiaMesaReservaPedidoProductoAscendente() {
        Mesa mesa = new Mesa();
        mesa.setId(3L);
        Reserva reserva = new Reserva();
        reserva.setId(40L);
        Pedido pedido = new Pedido();
        pedido.setId(500L);

        Producto p7 = producto(7L);
        Producto p10 = producto(10L);
        Producto p25 = producto(25L);

        LockRecorder recorder = new LockRecorder();
        MesaRepository mesaRepo = recorder.crearProxyMesa(id -> Optional.of(mesa));
        ReservaRepository reservaRepo = recorder.crearProxyReserva(id -> Optional.of(reserva));
        PedidoRepository pedidoRepo = recorder.crearProxyPedido(id -> Optional.of(pedido));
        ProductoRepository productoRepo = recorder.crearProxyProducto(Map.of(7L, p7, 10L, p10, 25L, p25));

        // Secuencia válida M -> R -> P -> X(7, 10, 25) partiendo de entrada desordenada y con duplicados
        mesaRepo.findByIdForUpdate(3L);
        reservaRepo.findByIdForUpdate(40L);
        pedidoRepo.findByIdForUpdate(500L);
        List<Producto> bloqueados = productoRepo.findAllByIdsForUpdateAsc(List.of(25L, 7L, 25L, 10L, 7L));

        assertThat(bloqueados).extracting(Producto::getId).containsExactly(7L, 10L, 25L);
        assertThat(recorder.etiquetas()).containsExactly("M:3", "R:40", "P:500", "X:7", "X:10", "X:25");
        assertThatCode(recorder::verificarOrdenCanonicoSinDuplicados).doesNotThrowAnyException();

        // Detectar inversión de jerarquía (P -> M)
        recorder.limpiar();
        pedidoRepo.findByIdForUpdate(500L);
        mesaRepo.findByIdForUpdate(3L);
        assertThatThrownBy(recorder::verificarOrdenCanonicoSinDuplicados)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Inversión de jerarquía");

        // Detectar bloqueo de productos fuera de orden ascendente (X:25 -> X:7)
        recorder.limpiar();
        productoRepo.findByIdForUpdate(25L);
        productoRepo.findByIdForUpdate(7L);
        assertThatThrownBy(recorder::verificarOrdenCanonicoSinDuplicados)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Orden no ascendente");

        // Detectar doble bloqueo del mismo producto (X:10 -> X:10)
        recorder.limpiar();
        productoRepo.findByIdForUpdate(10L);
        productoRepo.findByIdForUpdate(10L);
        assertThatThrownBy(recorder::verificarOrdenCanonicoSinDuplicados)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Bloqueo duplicado");
    }

    private static void verificarMetodoBloqueoSinEntityGraph(Method metodo) {
        Lock lock = metodo.getAnnotation(Lock.class);
        assertThat(lock)
                .as("El método %s.%s debe tener @Lock", metodo.getDeclaringClass().getSimpleName(), metodo.getName())
                .isNotNull();
        assertThat(lock.value()).isEqualTo(LockModeType.PESSIMISTIC_WRITE);
        assertThat(metodo.getAnnotation(EntityGraph.class))
                .as("El método de bloqueo %s.%s no debe usar @EntityGraph", metodo.getDeclaringClass().getSimpleName(), metodo.getName())
                .isNull();
    }

    private static Producto producto(Long id) {
        Producto p = new Producto();
        p.setId(id);
        p.setCodigo("P-" + id);
        p.setNombre("Producto " + id);
        p.setPrecio(new BigDecimal("20.00"));
        p.setStockDiario(50);
        p.setDisponible(true);
        return p;
    }

    /**
     * Stub JDBC 100 % en memoria mediante proxies dinámicos del JDK.
     * No carga drivers ni abre sockets; captura el SQL exacto generado por Hibernate 6.
     */
    private static final class CapturadorJdbcMemoria {

        private final AtomicBoolean permitido = new AtomicBoolean(false);
        private final List<String> sqlEjecutados = new ArrayList<>();
        private final List<Object> ultimosParametros = new ArrayList<>();
        private List<Object[]> filasResultado = List.of();
        private int conexionesSolicitadas = 0;

        private final DataSource dataSource = (DataSource) Proxy.newProxyInstance(
                CapturadorJdbcMemoria.class.getClassLoader(),
                new Class<?>[]{DataSource.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getConnection" -> {
                        conexionesSolicitadas++;
                        if (!permitido.get()) {
                            throw new AssertionError("No se permite solicitar conexiones JDBC en esta fase");
                        }
                        yield crearConexionEnMemoria();
                    }
                    case "unwrap" -> null;
                    case "isWrapperFor" -> false;
                    case "toString" -> "CapturadorJdbcMemoriaDataSource";
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == args[0];
                    default -> valorPorDefecto(method.getReturnType());
                }
        );

        DataSource dataSource() {
            return dataSource;
        }

        void permitirConexionesEnMemoria(boolean valor) {
            permitido.set(valor);
            conexionesSolicitadas = 0;
        }

        int conexionesSolicitadas() {
            return conexionesSolicitadas;
        }

        void configurarResultado(List<Object[]> filas) {
            this.filasResultado = new ArrayList<>(filas);
        }

        void configurarFilaUnica(Object... columnas) {
            List<Object[]> lista = new ArrayList<>(1);
            lista.add(columnas);
            this.filasResultado = lista;
        }

        void limpiarHistorialSql() {
            sqlEjecutados.clear();
            ultimosParametros.clear();
        }

        List<String> historialSql() {
            return List.copyOf(sqlEjecutados);
        }

        String ultimoSql() {
            return sqlEjecutados.isEmpty() ? "" : sqlEjecutados.get(sqlEjecutados.size() - 1);
        }

        List<Object> ultimosParametros() {
            return List.copyOf(ultimosParametros);
        }

        private Connection crearConexionEnMemoria() {
            AtomicBoolean autoCommit = new AtomicBoolean(true);
            AtomicBoolean cerrada = new AtomicBoolean(false);
            return (Connection) Proxy.newProxyInstance(
                    CapturadorJdbcMemoria.class.getClassLoader(),
                    new Class<?>[]{Connection.class},
                    (proxy, method, args) -> switch (method.getName()) {
                        case "prepareStatement" -> {
                            String sql = (String) args[0];
                            sqlEjecutados.add(sql);
                            ultimosParametros.clear();
                            yield crearPreparedStatementEnMemoria();
                        }
                        case "getAutoCommit" -> autoCommit.get();
                        case "setAutoCommit" -> {
                            autoCommit.set((Boolean) args[0]);
                            yield null;
                        }
                        case "commit", "rollback", "clearWarnings" -> null;
                        case "close" -> {
                            cerrada.set(true);
                            yield null;
                        }
                        case "isClosed" -> cerrada.get();
                        case "isValid" -> !cerrada.get();
                        case "unwrap" -> null;
                        case "isWrapperFor" -> false;
                        case "toString" -> "CapturadorJdbcMemoriaConnection@" + System.identityHashCode(proxy);
                        case "hashCode" -> System.identityHashCode(proxy);
                        case "equals" -> proxy == (args != null && args.length > 0 ? args[0] : null);
                        default -> valorPorDefecto(method.getReturnType());
                    }
            );
        }

        private PreparedStatement crearPreparedStatementEnMemoria() {
            final List<Object> paramsLocales = new ArrayList<>();
            return (PreparedStatement) Proxy.newProxyInstance(
                    CapturadorJdbcMemoria.class.getClassLoader(),
                    new Class<?>[]{PreparedStatement.class},
                    (proxy, method, args) -> {
                        String name = method.getName();
                        if ("equals".equals(name)) {
                            return proxy == (args != null && args.length > 0 ? args[0] : null);
                        }
                        if ("hashCode".equals(name)) {
                            return System.identityHashCode(proxy);
                        }
                        if ("toString".equals(name)) {
                            return "CapturadorJdbcMemoriaPreparedStatement@" + System.identityHashCode(proxy);
                        }
                        if (name.startsWith("set") && args != null && args.length >= 2 && args[0] instanceof Integer idx) {
                            while (paramsLocales.size() < idx) {
                                paramsLocales.add(null);
                            }
                            paramsLocales.set(idx - 1, name.equals("setNull") ? null : args[1]);
                            ultimosParametros.clear();
                            ultimosParametros.addAll(paramsLocales);
                            return null;
                        }
                        return switch (name) {
                            case "executeQuery" -> crearResultSetEnMemoria(filasResultado);
                            case "executeUpdate" -> 0;
                            case "close", "clearWarnings", "clearParameters" -> null;
                            case "unwrap" -> null;
                            case "isWrapperFor" -> false;
                            default -> valorPorDefecto(method.getReturnType());
                        };
                    }
            );
        }

        private ResultSet crearResultSetEnMemoria(List<Object[]> filas) {
            final int[] cursor = {-1};
            final AtomicBoolean ultimoFueNull = new AtomicBoolean(false);
            ResultSetMetaData metaData = (ResultSetMetaData) Proxy.newProxyInstance(
                    CapturadorJdbcMemoria.class.getClassLoader(),
                    new Class<?>[]{ResultSetMetaData.class},
                    (p, m, a) -> switch (m.getName()) {
                        case "equals" -> p == (a != null && a.length > 0 ? a[0] : null);
                        case "hashCode" -> System.identityHashCode(p);
                        case "toString" -> "CapturadorJdbcMemoriaResultSetMetaData@" + System.identityHashCode(p);
                        case "getColumnCount" -> filas.isEmpty() ? 0 : filas.get(0).length;
                        default -> valorPorDefecto(m.getReturnType());
                    }
            );

            return (ResultSet) Proxy.newProxyInstance(
                    CapturadorJdbcMemoria.class.getClassLoader(),
                    new Class<?>[]{ResultSet.class},
                    (proxy, method, args) -> {
                        String name = method.getName();
                        if ("equals".equals(name)) {
                            return proxy == (args != null && args.length > 0 ? args[0] : null);
                        }
                        if ("hashCode".equals(name)) {
                            return System.identityHashCode(proxy);
                        }
                        if ("toString".equals(name)) {
                            return "CapturadorJdbcMemoriaResultSet@" + System.identityHashCode(proxy);
                        }
                        if ("next".equals(name)) {
                            cursor[0]++;
                            return cursor[0] < filas.size();
                        }
                        if ("wasNull".equals(name)) {
                            return ultimoFueNull.get();
                        }
                        if ("getMetaData".equals(name)) {
                            return metaData;
                        }
                        if ("close".equals(name)) {
                            return null;
                        }
                        if (name.startsWith("get") && args != null && args.length >= 1 && args[0] instanceof Integer col) {
                            Object valor = filas.get(cursor[0])[col - 1];
                            ultimoFueNull.set(valor == null);
                            if (valor == null) {
                                return valorPorDefecto(method.getReturnType());
                            }
                            return switch (name) {
                                case "getLong" -> ((Number) valor).longValue();
                                case "getInt" -> ((Number) valor).intValue();
                                case "getBoolean" -> (Boolean) valor;
                                case "getString" -> valor.toString();
                                case "getBigDecimal" -> (BigDecimal) valor;
                                default -> valor;
                            };
                        }
                        return valorPorDefecto(method.getReturnType());
                    }
            );
        }

        private static Object valorPorDefecto(Class<?> tipo) {
            if (!tipo.isPrimitive()) return null;
            if (tipo == boolean.class) return false;
            if (tipo == int.class) return 0;
            if (tipo == long.class) return 0L;
            if (tipo == double.class) return 0.0d;
            if (tipo == float.class) return 0.0f;
            if (tipo == short.class) return (short) 0;
            if (tipo == byte.class) return (byte) 0;
            return null;
        }
    }
}
