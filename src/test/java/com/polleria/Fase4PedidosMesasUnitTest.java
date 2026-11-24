package com.polleria;

import com.polleria.dto.request.CambioEstadoPedidoRequest;
import com.polleria.dto.request.CambioEstadoReservaRequest;
import com.polleria.dto.request.DetallePedidoRequest;
import com.polleria.dto.request.MesaRequest;
import com.polleria.dto.request.PagoRequest;
import com.polleria.dto.request.PedidoRequest;
import com.polleria.dto.request.ProductoRequest;
import com.polleria.dto.request.ReservaRequest;
import com.polleria.dto.response.MesaResponse;
import com.polleria.dto.response.PagoResponse;
import com.polleria.dto.response.PedidoResponse;
import com.polleria.dto.response.ProductoResponse;
import com.polleria.dto.response.ReservaResponse;
import com.polleria.enums.EstadoEntrega;
import com.polleria.enums.EstadoMesa;
import com.polleria.enums.EstadoPago;
import com.polleria.enums.EstadoPedido;
import com.polleria.enums.EstadoReserva;
import com.polleria.enums.MetodoPago;
import com.polleria.enums.NombreRol;
import com.polleria.enums.TipoPedido;
import com.polleria.exception.BusinessRuleException;
import com.polleria.exception.ConflictException;
import com.polleria.exception.ResourceNotFoundException;
import com.polleria.mapper.CatalogoMapper;
import com.polleria.mapper.MesaReservaMapper;
import com.polleria.mapper.PagoEntregaMapper;
import com.polleria.mapper.PedidoMapper;
import com.polleria.model.Categoria;
import com.polleria.model.DetallePedido;
import com.polleria.model.Entrega;
import com.polleria.model.HistorialPedido;
import com.polleria.model.Mesa;
import com.polleria.model.Pago;
import com.polleria.model.Pedido;
import com.polleria.model.Producto;
import com.polleria.model.Promocion;
import com.polleria.model.Reserva;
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
import com.polleria.repository.UsuarioRepository;
import com.polleria.repository.projection.DetalleDemandaProjection;
import com.polleria.repository.projection.ProductoCantidadProjection;
import com.polleria.security.CustomUserDetails;
import com.polleria.security.SecurityUtils;
import com.polleria.service.MesaService;
import com.polleria.service.PagoService;
import com.polleria.service.PedidoService;
import com.polleria.service.ProductoService;
import com.polleria.service.ReservaService;
import com.polleria.support.LockRecorder;
import com.polleria.support.LockRecorder.TipoRecurso;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@Tag("unit")
class Fase4PedidosMesasUnitTest {

    private LockRecorder lockRecorder;

    private final Map<Long, Mesa> mesas = new LinkedHashMap<>();
    private final Map<Long, Reserva> reservas = new LinkedHashMap<>();
    private final Map<Long, Pedido> pedidos = new LinkedHashMap<>();
    private final Map<Long, List<DetallePedido>> detallesPorPedido = new LinkedHashMap<>();
    private final Map<Long, List<DetalleDemandaProjection>> demandasPorPedido = new LinkedHashMap<>();
    private final Map<Long, List<HistorialPedido>> historialPorPedido = new LinkedHashMap<>();
    private final Map<Long, List<Pago>> pagosPorPedido = new LinkedHashMap<>();
    private final Map<Long, Producto> productos = new LinkedHashMap<>();
    private final Map<Long, Producto> productosSinBloqueo = new LinkedHashMap<>();
    private final Map<Long, Promocion> promociones = new LinkedHashMap<>();
    private final Map<Long, List<ProductoCantidadProjection>> componentesPorPromocion = new LinkedHashMap<>();
    private final Map<Long, Categoria> categorias = new LinkedHashMap<>();
    private final Map<Long, Usuario> usuarios = new LinkedHashMap<>();

    private final List<String> eventosConsultaPreviosABloqueo = new ArrayList<>();
    private final AtomicBoolean findByPedidoIdOrderByIdAscInvocadoAntesDeRestaurar = new AtomicBoolean(false);
    private final AtomicBoolean stockRestaurado = new AtomicBoolean(false);
    private int historialesGuardados = 0;
    private CustomUserDetails usuarioAutenticadoActual;

    private MesaRepository mesaRepository;
    private ReservaRepository reservaRepository;
    private PedidoRepository pedidoRepository;
    private DetallePedidoRepository detallePedidoRepository;
    private HistorialPedidoRepository historialPedidoRepository;
    private PagoRepository pagoRepository;
    private ProductoRepository productoRepository;
    private PromocionRepository promocionRepository;
    private PromocionProductoRepository promocionProductoRepository;
    private CategoriaRepository categoriaRepository;
    private UsuarioRepository usuarioRepository;
    private SecurityUtils securityUtils;

    private MesaService mesaService;
    private ReservaService reservaService;
    private PedidoService pedidoService;
    private PagoService pagoService;
    private ProductoService productoService;

    private Usuario mozo;
    private Usuario cliente;
    private CustomUserDetails mozoDetails;
    private CustomUserDetails clienteDetails;

    @BeforeEach
    void setUp() {
        lockRecorder = new LockRecorder();
        mesas.clear();
        reservas.clear();
        pedidos.clear();
        detallesPorPedido.clear();
        demandasPorPedido.clear();
        historialPorPedido.clear();
        pagosPorPedido.clear();
        productos.clear();
        productosSinBloqueo.clear();
        promociones.clear();
        componentesPorPromocion.clear();
        categorias.clear();
        usuarios.clear();
        eventosConsultaPreviosABloqueo.clear();
        findByPedidoIdOrderByIdAscInvocadoAntesDeRestaurar.set(false);
        stockRestaurado.set(false);
        historialesGuardados = 0;

        inicializarProxiesRepositorio();

        MesaReservaMapper mesaReservaMapper = new MesaReservaMapper();
        PagoEntregaMapper pagoEntregaMapper = new PagoEntregaMapper();
        PedidoMapper pedidoMapper = new PedidoMapper(pagoEntregaMapper);
        CatalogoMapper catalogoMapper = new CatalogoMapper();

        mesaService = new MesaService(mesaRepository, pedidoRepository, mesaReservaMapper);
        reservaService = new ReservaService(
                reservaRepository, mesaRepository, pedidoRepository, usuarioRepository, mesaReservaMapper, securityUtils
        );
        pedidoService = new PedidoService(
                pedidoRepository,
                detallePedidoRepository,
                historialPedidoRepository,
                pagoRepository,
                productoRepository,
                promocionRepository,
                promocionProductoRepository,
                mesaRepository,
                reservaRepository,
                usuarioRepository,
                pedidoMapper,
                securityUtils
        );
        pagoService = new PagoService(pagoRepository, pedidoRepository, usuarioRepository, pagoEntregaMapper, securityUtils);
        productoService = new ProductoService(productoRepository, categoriaRepository, catalogoMapper);

        Rol rolMozo = new Rol(NombreRol.MOZO, "Mozo");
        rolMozo.setId(2L);
        mozo = new Usuario();
        mozo.setId(10L);
        mozo.setRol(rolMozo);
        mozo.setNombres("Luis");
        mozo.setApellidos("Paredes");
        mozo.setEmail("mozo@polleria.com");
        mozo.setPasswordHash("$2a$10$hash");
        mozo.setActivo(true);
        mozoDetails = new CustomUserDetails(mozo);
        usuarios.put(10L, mozo);

        Rol rolCliente = new Rol(NombreRol.CLIENTE, "Cliente");
        rolCliente.setId(5L);
        cliente = new Usuario();
        cliente.setId(20L);
        cliente.setRol(rolCliente);
        cliente.setNombres("Ana");
        cliente.setApellidos("Torres");
        cliente.setEmail("ana@correo.com");
        cliente.setTelefono("987654321");
        cliente.setDireccion("Av. Primavera 450");
        cliente.setPasswordHash("$2a$10$hash");
        cliente.setActivo(true);
        clienteDetails = new CustomUserDetails(cliente);
        usuarios.put(20L, cliente);
    }

    @Test
    void gestionDeMesasYReservasValidaCapacidadSolapamientoYCambioDeEstado() {
        MesaResponse mesaCreada = mesaService.crear(new MesaRequest("m-01", 4, "primer_piso", EstadoMesa.DISPONIBLE, true));
        assertThat(mesaCreada.id()).isEqualTo(1L);
        assertThat(mesaCreada.numero()).isEqualTo("M-01");
        assertThat(mesaCreada.estado()).isEqualTo(EstadoMesa.DISPONIBLE);

        Mesa mesaEntidad = mesas.get(1L);
        usuarioAutenticadoActual = clienteDetails;

        // Intento de reservar para 6 personas en una mesa de capacidad 4 -> BusinessRuleException
        ReservaRequest excesoCapacidad = new ReservaRequest(
                null, 1L, OffsetDateTime.now().plusHours(3), 90, 6, "Cumpleaños"
        );
        assertThatThrownBy(() -> reservaService.crear(excesoCapacidad))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("supera la capacidad máxima");

        // Reserva válida por cliente -> Estado PENDIENTE
        ReservaRequest reservaValida = new ReservaRequest(
                null, 1L, OffsetDateTime.now().plusHours(1), 90, 4, "Cerca a ventana"
        );
        ReservaResponse reservaCreada = reservaService.crear(reservaValida);
        assertThat(reservaCreada.id()).isEqualTo(100L);
        assertThat(reservaCreada.estado()).isEqualTo(EstadoReserva.PENDIENTE);
        assertThat(mesaEntidad.getEstado()).isEqualTo(EstadoMesa.RESERVADA);

        // Confirmar reserva por Mozo -> Estado CONFIRMADA con orden de bloqueo M -> R
        lockRecorder.limpiar();
        usuarioAutenticadoActual = mozoDetails;

        ReservaResponse reservaConfirmada = reservaService.cambiarEstado(
                100L, new CambioEstadoReservaRequest(EstadoReserva.CONFIRMADA, "Confirmado por teléfono")
        );
        assertThat(reservaConfirmada.estado()).isEqualTo(EstadoReserva.CONFIRMADA);
        assertThat(lockRecorder.etiquetas()).containsExactly("M:1", "R:100");
        assertThatCode(lockRecorder::verificarOrdenCanonicoSinDuplicados).doesNotThrowAnyException();
    }

    @Test
    void pedidoEnSalonEItemsDescuentaStockOcupaMesaCalculaTotalesYRegistraHistorial() {
        Categoria cat = new Categoria();
        cat.setId(1L);
        cat.setNombre("Pollos a la Brasa");
        cat.setActiva(true);
        categorias.put(1L, cat);

        Producto pollo = new Producto();
        pollo.setId(10L);
        pollo.setCategoria(cat);
        pollo.setCodigo("POL-01");
        pollo.setNombre("1 Pollo a la Brasa");
        pollo.setPrecio(new BigDecimal("68.00"));
        pollo.setStockDiario(15);
        pollo.setDisponible(true);
        productos.put(10L, pollo);

        Mesa mesa = new Mesa();
        mesa.setId(3L);
        mesa.setNumero("M-03");
        mesa.setCapacidad(4);
        mesa.setEstado(EstadoMesa.DISPONIBLE);
        mesa.setActiva(true);
        mesas.put(3L, mesa);

        usuarioAutenticadoActual = mozoDetails;

        PedidoRequest requestSalon = new PedidoRequest(
                TipoPedido.SALON,
                null,
                "Familia Gómez",
                3L,
                null,
                new BigDecimal("8.00"),
                null,
                "Bien cocido",
                null,
                null,
                null,
                List.of(new DetallePedidoRequest(10L, null, 2, "Papas crocantes"))
        );

        PedidoResponse creado = pedidoService.crear(requestSalon);

        // 2 pollos x 68.00 = 136.00 subtotal - 8.00 descuento + 0.00 envío = 128.00 total
        assertThat(creado.id()).isEqualTo(500L);
        assertThat(creado.tipoPedido()).isEqualTo(TipoPedido.SALON);
        assertThat(creado.estado()).isEqualTo(EstadoPedido.PENDIENTE);
        assertThat(creado.subtotal()).isEqualByComparingTo("136.00");
        assertThat(creado.descuento()).isEqualByComparingTo("8.00");
        assertThat(creado.costoEnvio()).isEqualByComparingTo("0.00");
        assertThat(creado.total()).isEqualByComparingTo("128.00");
        assertThat(creado.detalles()).hasSize(1);
        assertThat(creado.historial()).hasSize(1);
        assertThat(creado.historial().get(0).estadoNuevo()).isEqualTo(EstadoPedido.PENDIENTE);

        // Verifica descuento de stock (15 - 2 = 13), mesa ocupada y orden M -> X
        assertThat(pollo.getStockDiario()).isEqualTo(13);
        assertThat(mesa.getEstado()).isEqualTo(EstadoMesa.OCUPADA);
        assertThat(lockRecorder.etiquetas()).containsExactly("M:3", "X:10");
        assertThatCode(lockRecorder::verificarOrdenCanonicoSinDuplicados).doesNotThrowAnyException();
    }

    @Test
    void pedidoDeliveryPorClienteCreaEntregaEnCascadaYCancelacionRestauraStock() {
        Categoria cat = new Categoria();
        cat.setId(1L);
        cat.setNombre("Pollos");
        cat.setActiva(true);
        categorias.put(1L, cat);

        Producto medioPollo = new Producto();
        medioPollo.setId(11L);
        medioPollo.setCategoria(cat);
        medioPollo.setCodigo("POL-02");
        medioPollo.setNombre("1/2 Pollo a la Brasa");
        medioPollo.setPrecio(new BigDecimal("38.00"));
        medioPollo.setStockDiario(10);
        medioPollo.setDisponible(true);
        productos.put(11L, medioPollo);

        usuarioAutenticadoActual = clienteDetails;

        // Cliente no puede crear pedido SALON -> AccessDeniedException
        PedidoRequest intentoSalonPorCliente = new PedidoRequest(
                TipoPedido.SALON, null, null, 1L, null, null, null, null, null, null, null,
                List.of(new DetallePedidoRequest(11L, null, 1, null))
        );
        assertThatThrownBy(() -> pedidoService.crear(intentoSalonPorCliente))
                .isInstanceOf(AccessDeniedException.class);

        // Cliente crea pedido DELIVERY válido
        PedidoRequest requestDelivery = new PedidoRequest(
                TipoPedido.DELIVERY,
                null,
                null,
                null,
                null,
                null,
                null,
                "Timbre 2",
                "Av. Los Olivos 789",
                "Frente al parque",
                "999888777",
                List.of(new DetallePedidoRequest(11L, null, 2, "Sin mayonesa"))
        );

        PedidoResponse deliveryCreado = pedidoService.crear(requestDelivery);
        // 2 x 38.00 = 76.00 + 6.00 envío por defecto = 82.00
        assertThat(deliveryCreado.subtotal()).isEqualByComparingTo("76.00");
        assertThat(deliveryCreado.costoEnvio()).isEqualByComparingTo("6.00");
        assertThat(deliveryCreado.total()).isEqualByComparingTo("82.00");
        assertThat(deliveryCreado.entrega()).isNotNull();
        assertThat(deliveryCreado.entrega().estadoEntrega()).isEqualTo(EstadoEntrega.PENDIENTE_ASIGNACION);
        assertThat(medioPollo.getStockDiario()).isEqualTo(8);

        // Ahora el cliente cancela su propio pedido en estado PENDIENTE -> restaura stock a 10
        lockRecorder.limpiar();
        PedidoResponse cancelado = pedidoService.cambiarEstado(
                deliveryCreado.id(), new CambioEstadoPedidoRequest(EstadoPedido.CANCELADO, "Me equivoqué de dirección")
        );

        assertThat(cancelado.estado()).isEqualTo(EstadoPedido.CANCELADO);
        assertThat(medioPollo.getStockDiario()).isEqualTo(10);
        assertThat(historialesGuardados).isEqualTo(1);
        assertThat(lockRecorder.etiquetas()).containsExactly("P:" + deliveryCreado.id(), "X:11");
        assertThatCode(lockRecorder::verificarOrdenCanonicoSinDuplicados).doesNotThrowAnyException();
    }

    @Test
    void registroDePagosValidaVueltoEnEfectivoSobrePagoYPedidosCancelados() {
        Pedido pedido = new Pedido();
        pedido.setId(700L);
        pedido.setNumeroPedido("PED-20261018-ABCD");
        pedido.setTipoPedido(TipoPedido.SALON);
        pedido.setEstado(EstadoPedido.LISTO);
        pedido.setCliente(cliente);
        pedido.setSubtotal(new BigDecimal("74.00"));
        pedido.setDescuento(BigDecimal.ZERO);
        pedido.setCostoEnvio(BigDecimal.ZERO);
        pedido.setTotal(new BigDecimal("74.00"));
        pedidos.put(700L, pedido);

        usuarioAutenticadoActual = mozoDetails;

        // 1. Intento de pagar con monto recibido menor al monto a cobrar -> BusinessRuleException
        PagoRequest efectivoInsuficiente = new PagoRequest(
                700L, MetodoPago.EFECTIVO, new BigDecimal("74.00"), new BigDecimal("50.00"), null
        );
        assertThatThrownBy(() -> pagoService.registrarPago(efectivoInsuficiente))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("no puede ser menor al monto a cobrar");

        // 2. Intento de pagar más del saldo pendiente -> BusinessRuleException
        PagoRequest sobrePago = new PagoRequest(
                700L, MetodoPago.YAPE_PLIN, new BigDecimal("90.00"), new BigDecimal("90.00"), "OP-123"
        );
        assertThatThrownBy(() -> pagoService.registrarPago(sobrePago))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("no puede superar el saldo pendiente");

        // 3. Cobro válido en EFECTIVO con billete de S/ 100.00 -> vuelto exacto S/ 26.00
        PagoRequest pagoEfectivo = new PagoRequest(
                700L, MetodoPago.EFECTIVO, new BigDecimal("74.00"), new BigDecimal("100.00"), null
        );
        PagoResponse respuestaPago = pagoService.registrarPago(pagoEfectivo);

        assertThat(respuestaPago.id()).isEqualTo(800L);
        assertThat(respuestaPago.estado()).isEqualTo(EstadoPago.COMPLETADO);
        assertThat(respuestaPago.monto()).isEqualByComparingTo("74.00");
        assertThat(respuestaPago.montoRecibido()).isEqualByComparingTo("100.00");
        assertThat(respuestaPago.vuelto()).isEqualByComparingTo("26.00");
        assertThat(respuestaPago.cajeroNombreCompleto()).isEqualTo("Luis Paredes");

        // 4. Si ya existe el pago completado por el total (S/ 74.00), un segundo cobro lanza ConflictException
        assertThatThrownBy(() -> pagoService.registrarPago(pagoEfectivo))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("ya se encuentra pagado en su totalidad");
    }

    @Test
    void seguridadIdorYProteccionDeCostoEnvioYDescuentoPorCliente() {
        Rol rolCliente = new Rol(NombreRol.CLIENTE, "Cliente");
        rolCliente.setId(5L);
        Usuario otroCliente = new Usuario();
        otroCliente.setId(99L);
        otroCliente.setRol(rolCliente);
        otroCliente.setNombres("Pedro");
        otroCliente.setApellidos("Gómez");
        otroCliente.setEmail("pedro@correo.com");
        usuarios.put(99L, otroCliente);

        Mesa mesaReserva = new Mesa();
        mesaReserva.setId(8L);
        mesaReserva.setNumero("M-08");
        mesaReserva.setCapacidad(4);
        mesaReserva.setEstado(EstadoMesa.RESERVADA);
        mesaReserva.setActiva(true);
        mesas.put(8L, mesaReserva);

        Reserva reservaAjena = new Reserva();
        reservaAjena.setId(300L);
        reservaAjena.setCliente(otroCliente);
        reservaAjena.setMesa(mesaReserva);
        reservaAjena.setEstado(EstadoReserva.PENDIENTE);
        reservas.put(300L, reservaAjena);

        Pedido pedidoAjeno = new Pedido();
        pedidoAjeno.setId(400L);
        pedidoAjeno.setCliente(otroCliente);
        pedidoAjeno.setTipoPedido(TipoPedido.DELIVERY);
        pedidoAjeno.setEstado(EstadoPedido.PENDIENTE);
        pedidoAjeno.setTotal(new BigDecimal("50.00"));
        pedidos.put(400L, pedidoAjeno);

        usuarioAutenticadoActual = clienteDetails;

        // 1. Cliente (ID 20) no puede consultar ni cancelar reserva de otro cliente (ID 99)
        assertThatThrownBy(() -> reservaService.obtenerPorId(300L))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> reservaService.cambiarEstado(300L, new CambioEstadoReservaRequest(EstadoReserva.CANCELADA, "Intento ajeno")))
                .isInstanceOf(AccessDeniedException.class);

        // 2. Cliente (ID 20) no puede consultar pedido, historial ni pagos de otro cliente (ID 99)
        assertThatThrownBy(() -> pedidoService.obtenerPorId(400L))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> pedidoService.listarHistorialPorPedido(400L))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> pedidoService.cambiarEstado(400L, new CambioEstadoPedidoRequest(EstadoPedido.CANCELADO, "Intento ajeno")))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> pagoService.listarPorPedido(400L))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> pagoService.registrarPago(new PagoRequest(400L, MetodoPago.YAPE_PLIN, new BigDecimal("50.00"), null, "OP-999")))
                .isInstanceOf(AccessDeniedException.class);

        // 3. Cliente no puede alterar costoEnvio ni descuento enviando valores manipulados en el request
        Producto prod = new Producto();
        prod.setId(15L);
        prod.setNombre("1/4 Pollo");
        prod.setPrecio(new BigDecimal("22.00"));
        prod.setStockDiario(10);
        prod.setDisponible(true);
        productos.put(15L, prod);

        PedidoRequest requestManipulado = new PedidoRequest(
                TipoPedido.DELIVERY,
                null,
                null,
                null,
                null,
                new BigDecimal("15.00"), // intento de descuento por cliente
                new BigDecimal("0.01"),  // intento de reducir costo de envío por cliente
                null,
                "Av. Arequipa 1200",
                null,
                "987654321",
                List.of(new DetallePedidoRequest(15L, null, 1, null))
        );

        PedidoResponse creado = pedidoService.crear(requestManipulado);
        assertThat(creado.descuento()).isEqualByComparingTo("0.00");
        assertThat(creado.costoEnvio()).isEqualByComparingTo("6.00");
        assertThat(creado.total()).isEqualByComparingTo("28.00");
    }

    @Test
    void proteccionDeLiberacionDeMesaConPedidosActivosYSolapamientoDeReservasLargas() {
        Mesa mesa = new Mesa();
        mesa.setId(5L);
        mesa.setNumero("M-05");
        mesa.setCapacidad(6);
        mesa.setEstado(EstadoMesa.OCUPADA);
        mesa.setActiva(true);
        mesas.put(5L, mesa);

        Pedido pedidoActivo = new Pedido();
        pedidoActivo.setId(901L);
        pedidoActivo.setTipoPedido(TipoPedido.SALON);
        pedidoActivo.setMesa(mesa);
        pedidoActivo.setEstado(EstadoPedido.EN_PREPARACION);
        pedidos.put(901L, pedidoActivo);

        // 1. No se puede liberar ni pasar a mantenimiento una mesa mientras tenga pedidos activos
        assertThatThrownBy(() -> mesaService.cambiarEstado(5L, EstadoMesa.DISPONIBLE))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("pedidos activos en curso");

        assertThatThrownBy(() -> mesaService.cambiarEstado(5L, EstadoMesa.MANTENIMIENTO))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("pedidos activos en curso");

        // 2. Reserva previa de 180 minutos (3 horas) a las T+1h bloquea nueva reserva de 30 min a las T+3h
        mesa.setEstado(EstadoMesa.DISPONIBLE);
        OffsetDateTime base = OffsetDateTime.now().plusHours(2);

        Reserva reservaLargaExistente = new Reserva();
        reservaLargaExistente.setId(201L);
        reservaLargaExistente.setMesa(mesa);
        reservaLargaExistente.setFechaHoraReserva(base);
        reservaLargaExistente.setDuracionEstimadaMin(180);
        reservaLargaExistente.setEstado(EstadoReserva.CONFIRMADA);
        reservas.put(201L, reservaLargaExistente);

        usuarioAutenticadoActual = clienteDetails;

        ReservaRequest nuevaCortaSolapada = new ReservaRequest(
                null, 5L, base.plusMinutes(120), 30, 4, "Intento durante reserva larga"
        );
        assertThatThrownBy(() -> reservaService.crear(nuevaCortaSolapada))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("ya tiene una reserva activa en ese rango horario");
    }

    @Test
    void maquinaDeEstadosCancelacionRepetidaNoRestauraStockDobleYPagosParciales() {
        Producto prod = new Producto();
        prod.setId(30L);
        prod.setNombre("Pollo Entero");
        prod.setPrecio(new BigDecimal("68.00"));
        prod.setStockDiario(10);
        prod.setDisponible(true);
        productos.put(30L, prod);

        Mesa mesa = new Mesa();
        mesa.setId(6L);
        mesa.setNumero("M-06");
        mesa.setCapacidad(4);
        mesa.setEstado(EstadoMesa.OCUPADA);
        mesa.setActiva(true);
        mesas.put(6L, mesa);

        Pedido pedido = new Pedido();
        pedido.setId(950L);
        pedido.setNumeroPedido("PED-20261018-9950");
        pedido.setTipoPedido(TipoPedido.SALON);
        pedido.setMesa(mesa);
        pedido.setEstado(EstadoPedido.PENDIENTE);
        pedido.setCliente(cliente);
        pedido.setSubtotal(new BigDecimal("68.00"));
        pedido.setDescuento(BigDecimal.ZERO);
        pedido.setCostoEnvio(BigDecimal.ZERO);
        pedido.setTotal(new BigDecimal("68.00"));

        DetallePedido det = new DetallePedido();
        det.setId(1L);
        det.setProducto(prod);
        det.setCantidad(2);
        det.setPrecioUnitario(new BigDecimal("68.00"));
        det.setSubtotal(new BigDecimal("136.00"));
        pedido.agregarDetalle(det);
        registrarPedidoEnMemoria(pedido);

        usuarioAutenticadoActual = mozoDetails;

        // 1. Salto inválido de estado: PENDIENTE -> ENTREGADO (sin pasar por cocina/LISTO) -> BusinessRuleException
        assertThatThrownBy(() -> pedidoService.cambiarEstado(
                950L, new CambioEstadoPedidoRequest(EstadoPedido.ENTREGADO, "Salto directo")))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("Transición de estado no permitida");

        // 2. Estado EN_CAMINO inválido para pedido SALON -> BusinessRuleException
        pedido.setEstado(EstadoPedido.LISTO);
        assertThatThrownBy(() -> pedidoService.cambiarEstado(
                950L, new CambioEstadoPedidoRequest(EstadoPedido.EN_CAMINO, "No es delivery")))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("exclusivo para pedidos de tipo DELIVERY");

        // 3. Cancelación válida desde PENDIENTE restaura stock una vez (10 + 2 = 12), segunda cancelación falla y no vuelve a sumar
        pedido.setEstado(EstadoPedido.PENDIENTE);
        pedidoService.cambiarEstado(950L, new CambioEstadoPedidoRequest(EstadoPedido.CANCELADO, "Primera cancelación"));
        assertThat(prod.getStockDiario()).isEqualTo(12);
        assertThat(pedido.getEstado()).isEqualTo(EstadoPedido.CANCELADO);
        assertThat(mesa.getEstado()).isEqualTo(EstadoMesa.DISPONIBLE);

        assertThatThrownBy(() -> pedidoService.cambiarEstado(
                950L, new CambioEstadoPedidoRequest(EstadoPedido.CANCELADO, "Segunda cancelación repetida")))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("ya fue CANCELADO");
        assertThat(prod.getStockDiario()).isEqualTo(12);

        // 4. Pagos parciales, bloqueo de pago en efectivo por CLIENTE y exigencia de referencia en pago digital
        pedido.setEstado(EstadoPedido.LISTO);
        usuarioAutenticadoActual = clienteDetails;

        // Cliente no puede autoliquidar pago en EFECTIVO
        assertThatThrownBy(() -> pagoService.registrarPago(
                new PagoRequest(950L, MetodoPago.EFECTIVO, new BigDecimal("68.00"), new BigDecimal("68.00"), null)))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("presencialmente por el mozo o cajero");

        // Pago digital sin referencia de transacción es rechazado
        assertThatThrownBy(() -> pagoService.registrarPago(
                new PagoRequest(950L, MetodoPago.YAPE_PLIN, new BigDecimal("30.00"), null, "   ")))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("referencia de transacción");

        // Primer pago parcial válido de S/ 30.00 con YAPE_PLIN
        PagoResponse parcial1 = pagoService.registrarPago(
                new PagoRequest(950L, MetodoPago.YAPE_PLIN, new BigDecimal("30.00"), null, "YAPE-001")
        );
        assertThat(parcial1.monto()).isEqualByComparingTo("30.00");
        assertThat(parcial1.vuelto()).isEqualByComparingTo("0.00");

        // Segundo pago intentando cobrar S/ 50.00 cuando el saldo pendiente es S/ 38.00 (68 - 30) -> BusinessRuleException
        assertThatThrownBy(() -> pagoService.registrarPago(
                new PagoRequest(950L, MetodoPago.TARJETA, new BigDecimal("50.00"), null, "VISA-002")))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("38.00");
    }

    @Test
    void crearPedidoSalonConReservaYPromocionRespetaOrdenCanonicoMesaReservaProductosAscendenteSinDuplicados() {
        Mesa mesa = new Mesa();
        mesa.setId(4L);
        mesa.setNumero("M-04");
        mesa.setCapacidad(6);
        mesa.setEstado(EstadoMesa.RESERVADA);
        mesa.setActiva(true);
        mesas.put(4L, mesa);

        Reserva reserva = new Reserva();
        reserva.setId(45L);
        reserva.setCodigoReserva("RES-20261026-0045");
        reserva.setCliente(cliente);
        reserva.setMesa(mesa);
        reserva.setFechaHoraReserva(OffsetDateTime.now().plusMinutes(30));
        reserva.setDuracionEstimadaMin(90);
        reserva.setCantidadPersonas(4);
        reserva.setEstado(EstadoReserva.CONFIRMADA);
        reservas.put(45L, reserva);

        Producto p1 = crearProductoPrueba(1L, "Pollo Entero", "68.00", 20);
        Producto p7 = crearProductoPrueba(7L, "Inca Kola 1.5L", "12.00", 20);
        Producto p10 = crearProductoPrueba(10L, "Porción Chaufa", "15.00", 20);
        Producto p25 = crearProductoPrueba(25L, "Porción Papas", "10.00", 20);
        productos.put(1L, p1);
        productos.put(7L, p7);
        productos.put(10L, p10);
        productos.put(25L, p25);

        Promocion combo = new Promocion();
        combo.setId(5L);
        combo.setCodigo("PROMO-FAM");
        combo.setNombre("Combo Familiar");
        combo.setPrecioPromocional(new BigDecimal("75.00"));
        combo.setFechaInicio(LocalDate.now().minusDays(1));
        combo.setFechaFin(LocalDate.now().plusDays(10));
        combo.setActiva(true);
        promociones.put(5L, combo);
        // La promoción incluye productos [10, 1] y el pedido solicita directos [25, 7, 25]
        componentesPorPromocion.put(5L, List.of(
                new ProductoCantidadProjection(1L, 1),
                new ProductoCantidadProjection(10L, 2)
        ));

        usuarioAutenticadoActual = mozoDetails;
        lockRecorder.limpiar();

        PedidoRequest request = new PedidoRequest(
                TipoPedido.SALON,
                20L,
                null,
                4L,
                45L,
                null,
                null,
                "Mesa con reserva",
                null,
                null,
                null,
                List.of(
                        new DetallePedidoRequest(25L, null, 1, "Papas línea 1"),
                        new DetallePedidoRequest(null, 5L, 2, "2 Combos"),
                        new DetallePedidoRequest(7L, null, 3, "Gaseosas"),
                        new DetallePedidoRequest(25L, null, 2, "Papas línea 2")
                )
        );

        PedidoResponse respuesta = pedidoService.crear(request);

        assertThat(respuesta.estado()).isEqualTo(EstadoPedido.PENDIENTE);
        assertThat(mesa.getEstado()).isEqualTo(EstadoMesa.OCUPADA);
        assertThat(reserva.getEstado()).isEqualTo(EstadoReserva.COMPLETADA);

        // Verificar descuentos acumulados:
        // p1: 20 - (1 * 2 combos) = 18
        // p7: 20 - 3 directos = 17
        // p10: 20 - (2 * 2 combos) = 16
        // p25: 20 - (1 + 2 directos) = 17
        assertThat(p1.getStockDiario()).isEqualTo(18);
        assertThat(p7.getStockDiario()).isEqualTo(17);
        assertThat(p10.getStockDiario()).isEqualTo(16);
        assertThat(p25.getStockDiario()).isEqualTo(17);

        // Secuencia estricta M:4 -> R:45 -> X:1 -> X:7 -> X:10 -> X:25 sin duplicados
        assertThat(lockRecorder.etiquetas()).containsExactly("M:4", "R:45", "X:1", "X:7", "X:10", "X:25");
        assertThatCode(lockRecorder::verificarOrdenCanonicoSinDuplicados).doesNotThrowAnyException();
    }

    @Test
    void cancelarPedidoSalonBloqueaMesaAntesQuePedidoYProductosEnOrdenAscendenteYNoLiberaMesaSiHayOtroActivo() {
        Mesa mesa = new Mesa();
        mesa.setId(3L);
        mesa.setNumero("M-03");
        mesa.setCapacidad(4);
        mesa.setEstado(EstadoMesa.OCUPADA);
        mesa.setActiva(true);
        mesas.put(3L, mesa);

        Producto p2 = crearProductoPrueba(2L, "1/4 Pollo", "22.00", 10);
        Producto p9 = crearProductoPrueba(9L, "Chicha 1L", "14.00", 10);
        Producto p18 = crearProductoPrueba(18L, "Ensalada Fresca", "12.00", 10);
        productos.put(2L, p2);
        productos.put(9L, p9);
        productos.put(18L, p18);

        Promocion promo = new Promocion();
        promo.setId(8L);
        promo.setCodigo("PROMO-DUO");
        promo.setNombre("Promo Dúo");
        promo.setPrecioPromocional(new BigDecimal("40.00"));
        promo.setFechaInicio(LocalDate.now().minusDays(2));
        promo.setFechaFin(LocalDate.now().plusDays(5));
        promo.setActiva(true);
        promociones.put(8L, promo);
        componentesPorPromocion.put(8L, List.of(
                new ProductoCantidadProjection(2L, 2),
                new ProductoCantidadProjection(9L, 1)
        ));

        Pedido p1 = new Pedido();
        p1.setId(610L);
        p1.setNumeroPedido("PED-20261026-0610");
        p1.setTipoPedido(TipoPedido.SALON);
        p1.setMesa(mesa);
        p1.setEstado(EstadoPedido.PENDIENTE);
        p1.setMozo(mozo);
        p1.setTotal(new BigDecimal("64.00"));

        DetallePedido d1 = new DetallePedido();
        d1.setId(1L);
        d1.setProducto(p18);
        d1.setCantidad(2);
        d1.setPrecioUnitario(new BigDecimal("12.00"));
        d1.setSubtotal(new BigDecimal("24.00"));
        p1.agregarDetalle(d1);

        DetallePedido d2 = new DetallePedido();
        d2.setId(2L);
        d2.setPromocion(promo);
        d2.setCantidad(1);
        d2.setPrecioUnitario(new BigDecimal("40.00"));
        d2.setSubtotal(new BigDecimal("40.00"));
        p1.agregarDetalle(d2);
        registrarPedidoEnMemoria(p1);

        // Segundo pedido activo en la misma mesa 3 -> impide que cancelar p1 libere la mesa
        Pedido p2Activo = new Pedido();
        p2Activo.setId(611L);
        p2Activo.setNumeroPedido("PED-20261026-0611");
        p2Activo.setTipoPedido(TipoPedido.SALON);
        p2Activo.setMesa(mesa);
        p2Activo.setEstado(EstadoPedido.EN_PREPARACION);
        p2Activo.setMozo(mozo);
        p2Activo.setTotal(new BigDecimal("22.00"));
        registrarPedidoEnMemoria(p2Activo);

        usuarioAutenticadoActual = mozoDetails;
        lockRecorder.limpiar();
        eventosConsultaPreviosABloqueo.clear();

        pedidoService.cambiarEstado(610L, new CambioEstadoPedidoRequest(EstadoPedido.CANCELADO, "Cancela primer pedido"));

        // Verifica que findByPedidoIdOrderByIdAsc NO se invocó antes de restaurar el stock
        assertThat(findByPedidoIdOrderByIdAscInvocadoAntesDeRestaurar.get())
                .as("findByPedidoIdOrderByIdAsc (con @EntityGraph) no debe ejecutarse antes de restaurar el stock")
                .isFalse();
        assertThat(eventosConsultaPreviosABloqueo).containsExactly("PedidoRepository.findMesaIdById:610");

        // Orden canónico M:3 -> P:610 -> X:2 -> X:9 -> X:18
        assertThat(lockRecorder.etiquetas()).containsExactly("M:3", "P:610", "X:2", "X:9", "X:18");
        assertThatCode(lockRecorder::verificarOrdenCanonicoSinDuplicados).doesNotThrowAnyException();

        // Stock restaurado: p2 (+2), p9 (+1), p18 (+2)
        assertThat(p2.getStockDiario()).isEqualTo(12);
        assertThat(p9.getStockDiario()).isEqualTo(11);
        assertThat(p18.getStockDiario()).isEqualTo(12);

        // La mesa permanece OCUPADA porque p2Activo (611L) sigue EN_PREPARACION
        assertThat(mesa.getEstado()).isEqualTo(EstadoMesa.OCUPADA);

        // Al entregar el segundo pedido (611L), ya no quedan otros activos y la mesa pasa a DISPONIBLE
        lockRecorder.limpiar();
        p2Activo.setEstado(EstadoPedido.LISTO);
        pedidoService.cambiarEstado(611L, new CambioEstadoPedidoRequest(EstadoPedido.ENTREGADO, "Mesa servida"));
        assertThat(lockRecorder.etiquetas()).containsExactly("M:3", "P:611");
        assertThat(mesa.getEstado()).isEqualTo(EstadoMesa.DISPONIBLE);
    }

    @Test
    void productoServiceActualizarYActualizarStockExigenBloqueoPesimistaSinRutaAlternativaSinBloqueo() {
        Categoria cat = new Categoria();
        cat.setId(1L);
        cat.setNombre("Pollos a la Brasa");
        cat.setActiva(true);
        categorias.put(1L, cat);

        Producto prodConBloqueo = crearProductoPrueba(50L, "Pollo Clásico", "68.00", 30);
        prodConBloqueo.setCategoria(cat);
        productos.put(50L, prodConBloqueo);

        // Producto 99L disponible únicamente en findWithCategoriaById (sin bloqueo), ausente en findByIdForUpdate
        Producto prodSoloSinBloqueo = crearProductoPrueba(99L, "Producto Sin Lock", "20.00", 10);
        prodSoloSinBloqueo.setCategoria(cat);
        productosSinBloqueo.put(99L, prodSoloSinBloqueo);

        lockRecorder.limpiar();
        ProductoResponse stockResp = productoService.actualizarStock(50L, 45, true);
        assertThat(stockResp.stockDiario()).isEqualTo(45);
        assertThat(lockRecorder.etiquetas()).containsExactly("X:50");

        lockRecorder.limpiar();
        ProductoResponse actResp = productoService.actualizar(50L, new ProductoRequest(
                1L, "POL-50", "Pollo Clásico Especial", "Actualizado", new BigDecimal("70.00"), 40, 20, null, true
        ));
        assertThat(actResp.stockDiario()).isEqualTo(40);
        assertThat(actResp.precio()).isEqualByComparingTo("70.00");
        assertThat(lockRecorder.etiquetas()).containsExactly("X:50");

        // Si findByIdForUpdate no encuentra el producto (99L), NO debe caer en findWithCategoriaById sin bloqueo
        assertThatThrownBy(() -> productoService.actualizarStock(99L, 25, true))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> productoService.actualizar(99L, new ProductoRequest(
                1L, "POL-99", "Intento Sin Lock", null, new BigDecimal("20.00"), 25, 15, null, true
        ))).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void cocineroListaComandasAvanzaSecuencialmenteAListoYRechazaTransicionesNoAutorizadas() {
        Rol rolCocinero = new Rol(NombreRol.COCINERO, "Cocinero");
        rolCocinero.setId(3L);
        Usuario cocinero = new Usuario();
        cocinero.setId(30L);
        cocinero.setRol(rolCocinero);
        cocinero.setNombres("Carlos");
        cocinero.setApellidos("Huamán");
        cocinero.setEmail("cocina1@polleria.com");
        cocinero.setPasswordHash("$2a$10$hash");
        cocinero.setActivo(true);
        CustomUserDetails cocineroDetails = new CustomUserDetails(cocinero);
        usuarios.put(30L, cocinero);

        Mesa mesa = new Mesa();
        mesa.setId(2L);
        mesa.setNumero("M-02");
        mesa.setCapacidad(4);
        mesa.setEstado(EstadoMesa.OCUPADA);
        mesa.setActiva(true);
        mesas.put(2L, mesa);

        Producto pollo = crearProductoPrueba(10L, "1 Pollo a la Brasa", "68.00", 20);
        productos.put(10L, pollo);

        Pedido comandaSalon = new Pedido();
        comandaSalon.setId(710L);
        comandaSalon.setNumeroPedido("PED-20261026-0710");
        comandaSalon.setTipoPedido(TipoPedido.SALON);
        comandaSalon.setMesa(mesa);
        comandaSalon.setEstado(EstadoPedido.PENDIENTE);
        comandaSalon.setMozo(mozo);
        comandaSalon.setSubtotal(new BigDecimal("68.00"));
        comandaSalon.setDescuento(BigDecimal.ZERO);
        comandaSalon.setCostoEnvio(BigDecimal.ZERO);
        comandaSalon.setTotal(new BigDecimal("68.00"));

        DetallePedido detSalon = new DetallePedido();
        detSalon.setId(1L);
        detSalon.setProducto(pollo);
        detSalon.setCantidad(1);
        detSalon.setPrecioUnitario(new BigDecimal("68.00"));
        detSalon.setSubtotal(new BigDecimal("68.00"));
        detSalon.setNotasCocina("Parte pecho, papas bien doradas");
        comandaSalon.agregarDetalle(detSalon);
        registrarPedidoEnMemoria(comandaSalon);

        Pedido comandaDelivery = new Pedido();
        comandaDelivery.setId(711L);
        comandaDelivery.setNumeroPedido("PED-20261026-0711");
        comandaDelivery.setTipoPedido(TipoPedido.DELIVERY);
        comandaDelivery.setCliente(cliente);
        comandaDelivery.setEstado(EstadoPedido.CONFIRMADO);
        comandaDelivery.setSubtotal(new BigDecimal("68.00"));
        comandaDelivery.setDescuento(BigDecimal.ZERO);
        comandaDelivery.setCostoEnvio(new BigDecimal("6.00"));
        comandaDelivery.setTotal(new BigDecimal("74.00"));
        registrarPedidoEnMemoria(comandaDelivery);

        usuarioAutenticadoActual = cocineroDetails;

        // 1. Consulta y filtrado de comandas en cocina
        assertThat(pedidoService.listarPedidos(null, null)).hasSize(2);
        assertThat(pedidoService.listarPedidos(EstadoPedido.PENDIENTE, null))
                .extracting(PedidoResponse::id)
                .containsExactly(710L);
        assertThat(pedidoService.listarPedidos(null, TipoPedido.DELIVERY))
                .extracting(PedidoResponse::id)
                .containsExactly(711L);

        // 2. Cocina NO puede crear comandas ni cancelar pedidos
        PedidoRequest intentoCrearPorCocina = new PedidoRequest(
                TipoPedido.SALON, null, "Cliente", 2L, null, null, null, null, null, null, null,
                List.of(new DetallePedidoRequest(10L, null, 1, null))
        );
        assertThatThrownBy(() -> pedidoService.crear(intentoCrearPorCocina))
                .isInstanceOf(AccessDeniedException.class);

        assertThatThrownBy(() -> pedidoService.cambiarEstado(
                710L, new CambioEstadoPedidoRequest(EstadoPedido.CANCELADO, "Intento cancelar desde cocina")))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessageContaining("Cocina únicamente puede avanzar estados a CONFIRMADO, EN_PREPARACION o LISTO");

        // 3. Cocina NO puede saltar estados (PENDIENTE -> LISTO)
        assertThatThrownBy(() -> pedidoService.cambiarEstado(
                710L, new CambioEstadoPedidoRequest(EstadoPedido.LISTO, "Salto directo a listo")))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("Transición de estado no permitida");

        // 4. Flujo secuencial completo en cocina: PENDIENTE -> CONFIRMADO -> EN_PREPARACION -> LISTO
        lockRecorder.limpiar();
        PedidoResponse pasoConfirmado = pedidoService.cambiarEstado(
                710L, new CambioEstadoPedidoRequest(EstadoPedido.CONFIRMADO, "Ingreso confirmado en cocina")
        );
        assertThat(pasoConfirmado.estado()).isEqualTo(EstadoPedido.CONFIRMADO);

        PedidoResponse pasoPreparacion = pedidoService.cambiarEstado(
                710L, new CambioEstadoPedidoRequest(EstadoPedido.EN_PREPARACION, "En horno principal")
        );
        assertThat(pasoPreparacion.estado()).isEqualTo(EstadoPedido.EN_PREPARACION);

        PedidoResponse pasoListo = pedidoService.cambiarEstado(
                710L, new CambioEstadoPedidoRequest(EstadoPedido.LISTO, "Pedido listo en barra de despacho")
        );
        assertThat(pasoListo.estado()).isEqualTo(EstadoPedido.LISTO);
        assertThat(mesa.getEstado()).isEqualTo(EstadoMesa.OCUPADA);
        assertThat(pedidoService.listarHistorialPorPedido(710L))
                .extracting(h -> h.estadoAnterior() + "->" + h.estadoNuevo())
                .containsExactly(
                        "PENDIENTE->CONFIRMADO",
                        "CONFIRMADO->EN_PREPARACION",
                        "EN_PREPARACION->LISTO"
                );

        // 5. Una vez LISTO, cocina NO puede marcarlo ENTREGADO ni EN_CAMINO
        assertThatThrownBy(() -> pedidoService.cambiarEstado(
                710L, new CambioEstadoPedidoRequest(EstadoPedido.ENTREGADO, "Intento entregar por cocina")))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessageContaining("Cocina únicamente puede avanzar estados a CONFIRMADO, EN_PREPARACION o LISTO");

        comandaDelivery.setEstado(EstadoPedido.LISTO);
        assertThatThrownBy(() -> pedidoService.cambiarEstado(
                711L, new CambioEstadoPedidoRequest(EstadoPedido.EN_CAMINO, "Intento despachar ruta por cocina")))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessageContaining("Cocina únicamente puede avanzar estados a CONFIRMADO, EN_PREPARACION o LISTO");
    }

    @Test
    void repartidorIniciaYConfirmaEntregaRegistraAsignacionYBloqueaOtroRepartidorYTransicionesInvalidas() {
        Rol rolRepartidor = new Rol(NombreRol.REPARTIDOR, "Repartidor");
        rolRepartidor.setId(4L);

        Usuario repartidor1 = new Usuario();
        repartidor1.setId(41L);
        repartidor1.setRol(rolRepartidor);
        repartidor1.setNombres("Luis");
        repartidor1.setApellidos("Paredes");
        repartidor1.setEmail("reparto1@polleria.com");
        repartidor1.setPasswordHash("$2a$10$hash");
        repartidor1.setActivo(true);
        CustomUserDetails repartidor1Details = new CustomUserDetails(repartidor1);
        usuarios.put(41L, repartidor1);

        Usuario repartidor2 = new Usuario();
        repartidor2.setId(42L);
        repartidor2.setRol(rolRepartidor);
        repartidor2.setNombres("Miguel");
        repartidor2.setApellidos("Rojas");
        repartidor2.setEmail("reparto2@polleria.com");
        repartidor2.setPasswordHash("$2a$10$hash");
        repartidor2.setActivo(true);
        CustomUserDetails repartidor2Details = new CustomUserDetails(repartidor2);
        usuarios.put(42L, repartidor2);

        Producto pollo = crearProductoPrueba(10L, "1 Pollo a la Brasa", "68.00", 20);
        productos.put(10L, pollo);

        // Pedido DELIVERY en estado LISTO con entidad Entrega pendiente
        Pedido pedidoDelivery = new Pedido();
        pedidoDelivery.setId(810L);
        pedidoDelivery.setNumeroPedido("PED-20261026-0810");
        pedidoDelivery.setTipoPedido(TipoPedido.DELIVERY);
        pedidoDelivery.setCliente(cliente);
        pedidoDelivery.setEstado(EstadoPedido.LISTO);
        pedidoDelivery.setSubtotal(new BigDecimal("68.00"));
        pedidoDelivery.setDescuento(BigDecimal.ZERO);
        pedidoDelivery.setCostoEnvio(new BigDecimal("6.00"));
        pedidoDelivery.setTotal(new BigDecimal("74.00"));

        Entrega entrega = new Entrega();
        entrega.setId(501L);
        entrega.setDireccionEntrega("Av. Primavera 1420, Surco");
        entrega.setReferenciaDireccion("Frente al parque");
        entrega.setTelefonoDestinatario("999888777");
        entrega.setEstadoEntrega(EstadoEntrega.PENDIENTE_ASIGNACION);
        pedidoDelivery.setEntrega(entrega);
        registrarPedidoEnMemoria(pedidoDelivery);

        // Pedido SALON y RECOJO_TIENDA en estado LISTO para verificar bloqueo de tipoPedido
        Pedido pedidoSalon = new Pedido();
        pedidoSalon.setId(811L);
        pedidoSalon.setNumeroPedido("PED-20261026-0811");
        pedidoSalon.setTipoPedido(TipoPedido.SALON);
        pedidoSalon.setEstado(EstadoPedido.LISTO);
        pedidoSalon.setSubtotal(new BigDecimal("68.00"));
        pedidoSalon.setDescuento(BigDecimal.ZERO);
        pedidoSalon.setCostoEnvio(BigDecimal.ZERO);
        pedidoSalon.setTotal(new BigDecimal("68.00"));
        registrarPedidoEnMemoria(pedidoSalon);

        Pedido pedidoRecojo = new Pedido();
        pedidoRecojo.setId(812L);
        pedidoRecojo.setNumeroPedido("PED-20261026-0812");
        pedidoRecojo.setTipoPedido(TipoPedido.RECOJO_TIENDA);
        pedidoRecojo.setEstado(EstadoPedido.LISTO);
        pedidoRecojo.setSubtotal(new BigDecimal("68.00"));
        pedidoRecojo.setDescuento(BigDecimal.ZERO);
        pedidoRecojo.setCostoEnvio(BigDecimal.ZERO);
        pedidoRecojo.setTotal(new BigDecimal("68.00"));
        registrarPedidoEnMemoria(pedidoRecojo);

        usuarioAutenticadoActual = repartidor1Details;

        // 1. Repartidor NO puede crear pedidos, cancelar ni modificar pedidos SALON o RECOJO_TIENDA
        PedidoRequest intentoCrear = new PedidoRequest(
                TipoPedido.DELIVERY, null, "Cliente", null, null, null, null, null,
                "Av. Test 123", null, "999111222",
                List.of(new DetallePedidoRequest(10L, null, 1, null))
        );
        assertThatThrownBy(() -> pedidoService.crear(intentoCrear))
                .isInstanceOf(AccessDeniedException.class);

        assertThatThrownBy(() -> pedidoService.cambiarEstado(
                811L, new CambioEstadoPedidoRequest(EstadoPedido.ENTREGADO, "Intento entregar salón por repartidor")))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessageContaining("El repartidor únicamente puede avanzar pedidos DELIVERY");

        assertThatThrownBy(() -> pedidoService.cambiarEstado(
                812L, new CambioEstadoPedidoRequest(EstadoPedido.ENTREGADO, "Intento entregar recojo por repartidor")))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessageContaining("El repartidor únicamente puede avanzar pedidos DELIVERY");

        assertThatThrownBy(() -> pedidoService.cambiarEstado(
                811L, new CambioEstadoPedidoRequest(EstadoPedido.EN_CAMINO, "Intento ruta en salón")))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("exclusivo para pedidos de tipo DELIVERY");

        assertThatThrownBy(() -> pedidoService.cambiarEstado(
                810L, new CambioEstadoPedidoRequest(EstadoPedido.CANCELADO, "Intento cancelar")))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessageContaining("El repartidor únicamente puede avanzar pedidos DELIVERY");

        // 2. Repartidor NO puede saltar estados (LISTO -> ENTREGADO directo ni EN_PREPARACION -> EN_CAMINO)
        assertThatThrownBy(() -> pedidoService.cambiarEstado(
                810L, new CambioEstadoPedidoRequest(EstadoPedido.ENTREGADO, "Salto directo a entregado")))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessageContaining("El repartidor únicamente puede avanzar pedidos DELIVERY de LISTO a EN_CAMINO y de EN_CAMINO a ENTREGADO");

        pedidoDelivery.setEstado(EstadoPedido.EN_PREPARACION);
        assertThatThrownBy(() -> pedidoService.cambiarEstado(
                810L, new CambioEstadoPedidoRequest(EstadoPedido.EN_CAMINO, "Salto desde preparación")))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("Transición de estado no permitida");
        pedidoDelivery.setEstado(EstadoPedido.LISTO);

        // 3. Repartidor 1 inicia la entrega: LISTO -> EN_CAMINO
        PedidoResponse enCaminoResp = pedidoService.cambiarEstado(
                810L, new CambioEstadoPedidoRequest(EstadoPedido.EN_CAMINO, "Salgo hacia Av. Primavera")
        );
        assertThat(enCaminoResp.estado()).isEqualTo(EstadoPedido.EN_CAMINO);
        assertThat(enCaminoResp.entrega()).isNotNull();
        assertThat(enCaminoResp.entrega().repartidorId()).isEqualTo(41L);
        assertThat(enCaminoResp.entrega().repartidorNombreCompleto()).isEqualTo("Luis Paredes");
        assertThat(enCaminoResp.entrega().estadoEntrega()).isEqualTo(EstadoEntrega.EN_RUTA);
        assertThat(enCaminoResp.entrega().horaAsignacion()).isNotNull();
        assertThat(enCaminoResp.entrega().horaSalida()).isNotNull();
        assertThat(enCaminoResp.entrega().observacionesEntrega()).isEqualTo("Salgo hacia Av. Primavera");

        // 4. Otro repartidor (repartidor2) NO puede finalizar la entrega asignada a repartidor1
        usuarioAutenticadoActual = repartidor2Details;
        assertThatThrownBy(() -> pedidoService.cambiarEstado(
                810L, new CambioEstadoPedidoRequest(EstadoPedido.ENTREGADO, "Intento finalizar entrega ajena")))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessageContaining("asignada a otro repartidor");

        // 5. El mismo repartidor asignado (repartidor1) confirma la entrega: EN_CAMINO -> ENTREGADO
        usuarioAutenticadoActual = repartidor1Details;
        PedidoResponse entregadoResp = pedidoService.cambiarEstado(
                810L, new CambioEstadoPedidoRequest(EstadoPedido.ENTREGADO, "Entregado en recepción")
        );
        assertThat(entregadoResp.estado()).isEqualTo(EstadoPedido.ENTREGADO);
        assertThat(entregadoResp.entrega().repartidorId()).isEqualTo(41L);
        assertThat(entregadoResp.entrega().estadoEntrega()).isEqualTo(EstadoEntrega.ENTREGADO);
        assertThat(entregadoResp.entrega().horaEntregaReal()).isNotNull();
        assertThat(entregadoResp.entrega().observacionesEntrega())
                .isEqualTo("Salgo hacia Av. Primavera | Entregado en recepción");

        assertThat(pedidoService.listarHistorialPorPedido(810L))
                .extracting(h -> h.estadoAnterior() + "->" + h.estadoNuevo() + ":" + h.usuarioResponsableNombre())
                .containsExactly(
                        "LISTO->EN_CAMINO:Luis Paredes",
                        "EN_CAMINO->ENTREGADO:Luis Paredes"
                );

        // 6. ADMIN mantiene su capacidad operativa sobre entregas asignadas a un repartidor
        Rol rolAdmin = new Rol(NombreRol.ADMIN, "Administrador");
        rolAdmin.setId(1L);
        Usuario admin = new Usuario();
        admin.setId(1L);
        admin.setRol(rolAdmin);
        admin.setNombres("Admin");
        admin.setApellidos("General");
        admin.setEmail("admin@polleria.com");
        admin.setPasswordHash("$2a$10$hash");
        admin.setActivo(true);
        CustomUserDetails adminDetails = new CustomUserDetails(admin);
        usuarios.put(1L, admin);

        Pedido pedidoDeliveryAdmin = new Pedido();
        pedidoDeliveryAdmin.setId(813L);
        pedidoDeliveryAdmin.setNumeroPedido("PED-20261026-0813");
        pedidoDeliveryAdmin.setTipoPedido(TipoPedido.DELIVERY);
        pedidoDeliveryAdmin.setCliente(cliente);
        pedidoDeliveryAdmin.setEstado(EstadoPedido.EN_CAMINO);
        pedidoDeliveryAdmin.setSubtotal(new BigDecimal("68.00"));
        pedidoDeliveryAdmin.setDescuento(BigDecimal.ZERO);
        pedidoDeliveryAdmin.setCostoEnvio(new BigDecimal("6.00"));
        pedidoDeliveryAdmin.setTotal(new BigDecimal("74.00"));

        Entrega entregaAdmin = new Entrega();
        entregaAdmin.setId(502L);
        entregaAdmin.setRepartidor(repartidor1);
        entregaAdmin.setDireccionEntrega("Jr. Los Olivos 250");
        entregaAdmin.setTelefonoDestinatario("988777666");
        entregaAdmin.setEstadoEntrega(EstadoEntrega.EN_RUTA);
        pedidoDeliveryAdmin.setEntrega(entregaAdmin);
        registrarPedidoEnMemoria(pedidoDeliveryAdmin);

        usuarioAutenticadoActual = adminDetails;
        PedidoResponse cerradoPorAdmin = pedidoService.cambiarEstado(
                813L, new CambioEstadoPedidoRequest(EstadoPedido.ENTREGADO, "Confirmado por supervisión")
        );
        assertThat(cerradoPorAdmin.estado()).isEqualTo(EstadoPedido.ENTREGADO);
        assertThat(cerradoPorAdmin.entrega().estadoEntrega()).isEqualTo(EstadoEntrega.ENTREGADO);
        assertThat(cerradoPorAdmin.entrega().repartidorId()).isEqualTo(41L);
    }

    private static Producto crearProductoPrueba(Long id, String nombre, String precio, int stock) {
        Producto p = new Producto();
        p.setId(id);
        p.setCodigo("PROD-" + id);
        p.setNombre(nombre);
        p.setPrecio(new BigDecimal(precio));
        p.setStockDiario(stock);
        p.setDisponible(true);
        return p;
    }

    private void registrarPedidoEnMemoria(Pedido pedido) {
        pedidos.put(pedido.getId(), pedido);
        detallesPorPedido.put(pedido.getId(), new ArrayList<>(pedido.getDetalles()));
        List<DetalleDemandaProjection> proyecciones = new ArrayList<>();
        for (DetallePedido d : pedido.getDetalles()) {
            proyecciones.add(new DetalleDemandaProjection(
                    d.getProducto() != null ? d.getProducto().getId() : null,
                    d.getPromocion() != null ? d.getPromocion().getId() : null,
                    d.getCantidad()
            ));
        }
        demandasPorPedido.put(pedido.getId(), proyecciones);
        if (!pedido.getHistorial().isEmpty() || !historialPorPedido.containsKey(pedido.getId())) {
            historialPorPedido.put(pedido.getId(), new ArrayList<>(pedido.getHistorial()));
        }
    }

    private void inicializarProxiesRepositorio() {
        securityUtils = new SecurityUtils() {
            @Override
            public Optional<CustomUserDetails> obtenerUsuarioActualOpcional() {
                return Optional.ofNullable(usuarioAutenticadoActual);
            }
        };

        mesaRepository = crearProxy(MesaRepository.class, (proxy, method, args) -> switch (method.getName()) {
            case "existsByNumeroIgnoreCase" -> {
                String num = (String) args[0];
                yield mesas.values().stream().anyMatch(m -> m.getNumero() != null && m.getNumero().equalsIgnoreCase(num));
            }
            case "findByIdForUpdate" -> {
                Long id = (Long) args[0];
                lockRecorder.registrar(TipoRecurso.MESA, id);
                yield Optional.ofNullable(mesas.get(id));
            }
            case "findById" -> Optional.ofNullable(mesas.get((Long) args[0]));
            case "save" -> {
                Mesa m = (Mesa) args[0];
                if (m.getId() == null) {
                    m.setId((long) (mesas.size() + 1));
                }
                mesas.put(m.getId(), m);
                yield m;
            }
            default -> delegarOFallar(proxy, method, args);
        });

        reservaRepository = crearProxy(ReservaRepository.class, (proxy, method, args) -> switch (method.getName()) {
            case "findMesaIdById" -> {
                Long id = (Long) args[0];
                if (lockRecorder.eventos().isEmpty()) {
                    eventosConsultaPreviosABloqueo.add("ReservaRepository.findMesaIdById:" + id);
                }
                Reserva r = reservas.get(id);
                yield (r != null && r.getMesa() != null) ? Optional.ofNullable(r.getMesa().getId()) : Optional.empty();
            }
            case "findByIdForUpdate" -> {
                Long id = (Long) args[0];
                lockRecorder.registrar(TipoRecurso.RESERVA, id);
                yield Optional.ofNullable(reservas.get(id));
            }
            case "findWithDetallesById" -> Optional.ofNullable(reservas.get((Long) args[0]));
            case "findReservasEnRangoPorMesa" -> {
                Long mesaId = (Long) args[0];
                yield reservas.values().stream()
                        .filter(r -> r.getMesa() != null && Objects.equals(r.getMesa().getId(), mesaId))
                        .toList();
            }
            case "existsByCodigoReservaIgnoreCase" -> false;
            case "save" -> {
                Reserva r = (Reserva) args[0];
                if (r.getId() == null) {
                    r.setId(100L + reservas.size());
                }
                reservas.put(r.getId(), r);
                yield r;
            }
            default -> delegarOFallar(proxy, method, args);
        });

        pedidoRepository = crearProxy(PedidoRepository.class, (proxy, method, args) -> switch (method.getName()) {
            case "findMesaIdById" -> {
                Long id = (Long) args[0];
                if (lockRecorder.eventos().isEmpty()) {
                    eventosConsultaPreviosABloqueo.add("PedidoRepository.findMesaIdById:" + id);
                }
                Pedido p = pedidos.get(id);
                yield (p != null && p.getMesa() != null) ? Optional.ofNullable(p.getMesa().getId()) : Optional.empty();
            }
            case "findByIdForUpdate" -> {
                Long id = (Long) args[0];
                lockRecorder.registrar(TipoRecurso.PEDIDO, id);
                yield Optional.ofNullable(pedidos.get(id));
            }
            case "findWithRelacionesById" -> Optional.ofNullable(pedidos.get((Long) args[0]));
            case "findAllByOrderByCreadoEnDesc" -> new ArrayList<>(pedidos.values());
            case "findByEstadoOrderByCreadoEnDesc" -> {
                EstadoPedido est = (EstadoPedido) args[0];
                yield pedidos.values().stream().filter(p -> p.getEstado() == est).toList();
            }
            case "findByTipoPedidoOrderByCreadoEnDesc" -> {
                TipoPedido tipo = (TipoPedido) args[0];
                yield pedidos.values().stream().filter(p -> p.getTipoPedido() == tipo).toList();
            }
            case "findByEstadoAndTipoPedidoOrderByCreadoEnDesc" -> {
                EstadoPedido est = (EstadoPedido) args[0];
                TipoPedido tipo = (TipoPedido) args[1];
                yield pedidos.values().stream()
                        .filter(p -> p.getEstado() == est && p.getTipoPedido() == tipo)
                        .toList();
            }
            case "existsByNumeroPedidoIgnoreCase" -> false;
            case "existsOtroPedidoActivoEnMesa" -> {
                Long mesaId = (Long) args[0];
                Long pedidoExcluidoId = (Long) args[1];
                @SuppressWarnings("unchecked")
                Collection<EstadoPedido> estados = (Collection<EstadoPedido>) args[2];
                yield pedidos.values().stream().anyMatch(p ->
                        p.getMesa() != null
                                && Objects.equals(p.getMesa().getId(), mesaId)
                                && !Objects.equals(p.getId(), pedidoExcluidoId)
                                && estados.contains(p.getEstado())
                );
            }
            case "existsPedidoActivoEnMesa" -> {
                Long mesaId = (Long) args[0];
                @SuppressWarnings("unchecked")
                Collection<EstadoPedido> estados = (Collection<EstadoPedido>) args[1];
                yield pedidos.values().stream().anyMatch(p ->
                        p.getMesa() != null
                                && Objects.equals(p.getMesa().getId(), mesaId)
                                && estados.contains(p.getEstado())
                );
            }
            case "save" -> {
                Pedido p = (Pedido) args[0];
                if (p.getId() == null) {
                    p.setId(p.getTipoPedido() == TipoPedido.SALON ? 500L : 600L);
                    if (p.getEntrega() != null && p.getEntrega().getId() == null) {
                        p.getEntrega().setId(p.getId() + 1L);
                    }
                }
                registrarPedidoEnMemoria(p);
                yield p;
            }
            default -> delegarOFallar(proxy, method, args);
        });

        detallePedidoRepository = crearProxy(DetallePedidoRepository.class, (proxy, method, args) -> switch (method.getName()) {
            case "findDemandaByPedidoId" -> {
                Long pedidoId = (Long) args[0];
                yield demandasPorPedido.getOrDefault(pedidoId, List.of());
            }
            case "findByPedidoIdOrderByIdAsc" -> {
                Long pedidoId = (Long) args[0];
                if (!stockRestaurado.get()) {
                    findByPedidoIdOrderByIdAscInvocadoAntesDeRestaurar.set(true);
                }
                yield detallesPorPedido.getOrDefault(pedidoId, List.of());
            }
            default -> delegarOFallar(proxy, method, args);
        });

        historialPedidoRepository = crearProxy(HistorialPedidoRepository.class, (proxy, method, args) -> switch (method.getName()) {
            case "save" -> {
                HistorialPedido h = (HistorialPedido) args[0];
                historialesGuardados++;
                if (h.getPedido() != null && h.getPedido().getId() != null) {
                    historialPorPedido.computeIfAbsent(h.getPedido().getId(), k -> new ArrayList<>()).add(h);
                }
                yield h;
            }
            case "findByPedidoIdOrderByFechaCambioAsc" -> {
                Long pedidoId = (Long) args[0];
                yield historialPorPedido.getOrDefault(pedidoId, List.of());
            }
            default -> delegarOFallar(proxy, method, args);
        });

        pagoRepository = crearProxy(PagoRepository.class, (proxy, method, args) -> switch (method.getName()) {
            case "findByPedidoIdAndEstado" -> {
                Long pedidoId = (Long) args[0];
                EstadoPago estado = (EstadoPago) args[1];
                yield pagosPorPedido.getOrDefault(pedidoId, List.of()).stream()
                        .filter(pg -> pg.getEstado() == estado)
                        .toList();
            }
            case "findByPedidoIdOrderByFechaPagoDesc" -> {
                Long pedidoId = (Long) args[0];
                yield pagosPorPedido.getOrDefault(pedidoId, List.of());
            }
            case "save" -> {
                Pago pg = (Pago) args[0];
                if (pg.getId() == null) {
                    pg.setId(800L + pagosPorPedido.values().stream().mapToInt(List::size).sum());
                }
                if (pg.getPedido() != null && pg.getPedido().getId() != null) {
                    pagosPorPedido.computeIfAbsent(pg.getPedido().getId(), k -> new ArrayList<>()).add(pg);
                }
                yield pg;
            }
            default -> delegarOFallar(proxy, method, args);
        });

        productoRepository = crearProxy(ProductoRepository.class, (proxy, method, args) -> switch (method.getName()) {
            case "findByIdForUpdate" -> {
                Long id = (Long) args[0];
                lockRecorder.registrar(TipoRecurso.PRODUCTO, id);
                yield Optional.ofNullable(productos.get(id));
            }
            case "findAllByIdInForUpdateOrderByIdAsc" -> {
                @SuppressWarnings("unchecked")
                Collection<Long> ids = (Collection<Long>) args[0];
                for (Long id : ids) {
                    lockRecorder.registrar(TipoRecurso.PRODUCTO, id);
                }
                yield ids.stream()
                        .map(productos::get)
                        .filter(Objects::nonNull)
                        .toList();
            }
            case "findWithCategoriaById" -> {
                Long id = (Long) args[0];
                Producto p = productos.get(id);
                yield Optional.ofNullable(p != null ? p : productosSinBloqueo.get(id));
            }
            case "existsByCodigoIgnoreCase" -> false;
            case "save" -> {
                Producto p = (Producto) args[0];
                stockRestaurado.set(true);
                productos.put(p.getId(), p);
                yield p;
            }
            default -> delegarOFallar(proxy, method, args);
        });

        promocionRepository = crearProxy(PromocionRepository.class, (proxy, method, args) -> switch (method.getName()) {
            case "findById" -> Optional.ofNullable(promociones.get((Long) args[0]));
            case "findWithItemsById" -> throw new AssertionError(
                    "No debe invocarse findWithItemsById en flujos transaccionales de pedidos porque hidrata Producto en L1 antes del bloqueo"
            );
            default -> delegarOFallar(proxy, method, args);
        });

        promocionProductoRepository = crearProxy(PromocionProductoRepository.class, (proxy, method, args) -> switch (method.getName()) {
            case "findProductosCantidadByPromocionId" -> {
                Long promoId = (Long) args[0];
                yield componentesPorPromocion.getOrDefault(promoId, List.of());
            }
            default -> delegarOFallar(proxy, method, args);
        });

        categoriaRepository = crearProxy(CategoriaRepository.class, (proxy, method, args) -> switch (method.getName()) {
            case "findById" -> Optional.ofNullable(categorias.get((Long) args[0]));
            default -> delegarOFallar(proxy, method, args);
        });

        usuarioRepository = crearProxy(UsuarioRepository.class, (proxy, method, args) -> switch (method.getName()) {
            case "findWithRolById" -> Optional.ofNullable(usuarios.get((Long) args[0]));
            default -> delegarOFallar(proxy, method, args);
        });
    }

    @SuppressWarnings("unchecked")
    private static <T> T crearProxy(Class<T> interfaz, InvocationHandler handler) {
        return (T) Proxy.newProxyInstance(
                interfaz.getClassLoader(),
                new Class<?>[]{interfaz},
                (proxy, method, args) -> {
                    String name = method.getName();
                    if ("equals".equals(name)) {
                        return proxy == (args != null && args.length > 0 ? args[0] : null);
                    }
                    if ("hashCode".equals(name)) {
                        return System.identityHashCode(proxy);
                    }
                    if ("toString".equals(name)) {
                        return "TestProxy[" + interfaz.getSimpleName() + "@" + System.identityHashCode(proxy) + "]";
                    }
                    return handler.invoke(proxy, method, args);
                }
        );
    }

    private static Object delegarOFallar(Object proxy, java.lang.reflect.Method method, Object[] args) throws Throwable {
        if (method.isDefault()) {
            return InvocationHandler.invokeDefault(proxy, method, args);
        }
        throw new UnsupportedOperationException("Método no soportado en proxy de prueba: " + method);
    }
}
