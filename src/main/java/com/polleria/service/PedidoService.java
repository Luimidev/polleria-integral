package com.polleria.service;

import com.polleria.dto.request.CambioEstadoPedidoRequest;
import com.polleria.dto.request.DetallePedidoRequest;
import com.polleria.dto.request.PedidoRequest;
import com.polleria.dto.response.HistorialPedidoResponse;
import com.polleria.dto.response.PedidoResponse;
import com.polleria.enums.EstadoEntrega;
import com.polleria.enums.EstadoMesa;
import com.polleria.enums.EstadoPedido;
import com.polleria.enums.EstadoReserva;
import com.polleria.enums.NombreRol;
import com.polleria.enums.TipoPedido;
import com.polleria.exception.BusinessRuleException;
import com.polleria.exception.ConflictException;
import com.polleria.exception.ResourceNotFoundException;
import com.polleria.mapper.PedidoMapper;
import com.polleria.model.DetallePedido;
import com.polleria.model.Entrega;
import com.polleria.model.HistorialPedido;
import com.polleria.model.Mesa;
import com.polleria.model.Pago;
import com.polleria.model.Pedido;
import com.polleria.model.Producto;
import com.polleria.model.Promocion;
import com.polleria.model.PromocionProducto;
import com.polleria.model.Reserva;
import com.polleria.model.Usuario;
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
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.UUID;

@Service
public class PedidoService {
    private AtencionMesaService atencionMesaService;
    @Autowired
    public void configurarAtenciones(AtencionMesaService servicio) { this.atencionMesaService = servicio; }

    private static final DateTimeFormatter FORMATO_FECHA_PEDIDO = DateTimeFormatter.ofPattern("yyyyMMdd");
    private static final BigDecimal COSTO_ENVIO_DELIVERY_DEFECTO = new BigDecimal("6.00");
    private static final List<EstadoPedido> ESTADOS_PEDIDO_ACTIVOS_MESA = PedidoRepository.ESTADOS_ACTIVOS_MESA;

    private final PedidoRepository pedidoRepository;
    private final DetallePedidoRepository detallePedidoRepository;
    private final HistorialPedidoRepository historialPedidoRepository;
    private final PagoRepository pagoRepository;
    private final ProductoRepository productoRepository;
    private final PromocionRepository promocionRepository;
    private final PromocionProductoRepository promocionProductoRepository;
    private final MesaRepository mesaRepository;
    private final ReservaRepository reservaRepository;
    private final UsuarioRepository usuarioRepository;
    private final PedidoMapper pedidoMapper;
    private final SecurityUtils securityUtils;

    public PedidoService(
            PedidoRepository pedidoRepository,
            DetallePedidoRepository detallePedidoRepository,
            HistorialPedidoRepository historialPedidoRepository,
            PagoRepository pagoRepository,
            ProductoRepository productoRepository,
            PromocionRepository promocionRepository,
            MesaRepository mesaRepository,
            ReservaRepository reservaRepository,
            UsuarioRepository usuarioRepository,
            PedidoMapper pedidoMapper,
            SecurityUtils securityUtils) {
        this(
                pedidoRepository,
                detallePedidoRepository,
                historialPedidoRepository,
                pagoRepository,
                productoRepository,
                promocionRepository,
                null,
                mesaRepository,
                reservaRepository,
                usuarioRepository,
                pedidoMapper,
                securityUtils
        );
    }

    @Autowired
    public PedidoService(
            PedidoRepository pedidoRepository,
            DetallePedidoRepository detallePedidoRepository,
            HistorialPedidoRepository historialPedidoRepository,
            PagoRepository pagoRepository,
            ProductoRepository productoRepository,
            PromocionRepository promocionRepository,
            PromocionProductoRepository promocionProductoRepository,
            MesaRepository mesaRepository,
            ReservaRepository reservaRepository,
            UsuarioRepository usuarioRepository,
            PedidoMapper pedidoMapper,
            SecurityUtils securityUtils) {
        this.pedidoRepository = pedidoRepository;
        this.detallePedidoRepository = detallePedidoRepository;
        this.historialPedidoRepository = historialPedidoRepository;
        this.pagoRepository = pagoRepository;
        this.productoRepository = productoRepository;
        this.promocionRepository = promocionRepository;
        this.promocionProductoRepository = promocionProductoRepository;
        this.mesaRepository = mesaRepository;
        this.reservaRepository = reservaRepository;
        this.usuarioRepository = usuarioRepository;
        this.pedidoMapper = pedidoMapper;
        this.securityUtils = securityUtils;
    }

    @Transactional(readOnly = true)
    public List<PedidoResponse> listarMisPedidos() {
        CustomUserDetails actual = obtenerUsuarioAutenticado();
        return pedidoRepository.findByClienteIdOrderByCreadoEnDesc(actual.getId()).stream()
                .map(this::construirPedidoResponseCompleto)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<PedidoResponse> listarPedidos(EstadoPedido estadoFiltro, TipoPedido tipoFiltro) {
        List<Pedido> pedidos;
        if (estadoFiltro != null && tipoFiltro != null) {
            pedidos = pedidoRepository.findByEstadoAndTipoPedidoOrderByCreadoEnDesc(estadoFiltro, tipoFiltro);
        } else if (estadoFiltro != null) {
            pedidos = pedidoRepository.findByEstadoOrderByCreadoEnDesc(estadoFiltro);
        } else if (tipoFiltro != null) {
            pedidos = pedidoRepository.findByTipoPedidoOrderByCreadoEnDesc(tipoFiltro);
        } else {
            pedidos = pedidoRepository.findAllByOrderByCreadoEnDesc();
        }
        return pedidos.stream()
                .map(this::construirPedidoResponseCompleto)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<PedidoResponse> listarActivosPorMesa(Long mesaId) {
        return pedidoRepository.findByMesaIdAndEstadoInOrderByCreadoEnDesc(mesaId, ESTADOS_PEDIDO_ACTIVOS_MESA).stream()
                .map(this::construirPedidoResponseCompleto)
                .toList();
    }

    @Transactional(readOnly = true)
    public PedidoResponse obtenerPorId(Long id) {
        CustomUserDetails actual = obtenerUsuarioAutenticado();
        Pedido pedido = buscarEntidadPorId(id);

        if (actual.getRol() == NombreRol.CLIENTE
                && (pedido.getCliente() == null || !pedido.getCliente().getId().equals(actual.getId()))) {
            throw new AccessDeniedException("No tiene permiso para consultar el pedido de otro cliente.");
        }

        return construirPedidoResponseCompleto(pedido);
    }

    @Transactional(readOnly = true)
    public List<HistorialPedidoResponse> listarHistorialPorPedido(Long pedidoId) {
        CustomUserDetails actual = obtenerUsuarioAutenticado();
        Pedido pedido = buscarEntidadPorId(pedidoId);

        if (actual.getRol() == NombreRol.CLIENTE
                && (pedido.getCliente() == null || !pedido.getCliente().getId().equals(actual.getId()))) {
            throw new AccessDeniedException("No tiene permiso para consultar el historial de otro cliente.");
        }

        return historialPedidoRepository.findByPedidoIdOrderByFechaCambioAsc(pedidoId).stream()
                .map(pedidoMapper::toHistorialPedidoResponse)
                .toList();
    }

    @Transactional
    public PedidoResponse crear(PedidoRequest request) {
        CustomUserDetails actual = obtenerUsuarioAutenticado();
        Usuario usuarioActor = usuarioRepository.findWithRolById(actual.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Usuario autenticado no encontrado."));

        TipoPedido tipo = request.tipoPedido();
        validarPermisosCreacionPorTipo(actual.getRol(), tipo);

        Pedido pedido = new Pedido();
        pedido.setNumeroPedido(generarNumeroUnicoPedido(OffsetDateTime.now()));
        pedido.setTipoPedido(tipo);
        pedido.setEstado(EstadoPedido.PENDIENTE);
        pedido.setObservacionesGenerales(limpiarTextoOpcional(request.observacionesGenerales()));

        // Asignar cliente o comensal eventual
        Usuario clienteAsociado = resolverClienteDelPedido(request, actual, usuarioActor);
        pedido.setCliente(clienteAsociado);
        pedido.setNombreClienteEventual(limpiarTextoOpcional(request.nombreClienteEventual()));

        // Configurar según canal (SALON, RECOJO_TIENDA, DELIVERY)
        BigDecimal costoEnvio = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

        if (tipo == TipoPedido.SALON) {
            if (request.mesaId() == null) {
                throw new BusinessRuleException("Los pedidos de tipo SALON requieren seleccionar una mesa obligatoriamente.");
            }
            // Orden canónico de bloqueo: MESA (M) -> RESERVA (R) -> PRODUCTOS (X ascendente)
            Mesa mesa = mesaRepository.findByIdForUpdate(request.mesaId())
                    .orElseThrow(() -> new ResourceNotFoundException("Mesa no encontrada con ID: " + request.mesaId()));
            if (!Boolean.TRUE.equals(mesa.getActiva()) || mesa.getEstado() == EstadoMesa.MANTENIMIENTO) {
                throw new BusinessRuleException("La mesa " + mesa.getNumero() + " no se encuentra disponible para atención.");
            }
            var atencion = atencionMesaService.validarNuevoPedido(request.atencionId(), mesa.getId(), request.reservaId());
            pedido.setMesa(mesa);
            pedido.setMozo(atencion.getMozo());
            pedido.setAtencion(atencion);
            pedido.setReserva(atencion.getReserva());
        } else if (tipo == TipoPedido.DELIVERY) {
            String direccion = limpiarTextoOpcional(request.direccionEntrega());
            if (direccion == null && clienteAsociado != null) {
                direccion = limpiarTextoOpcional(clienteAsociado.getDireccion());
            }
            String telefono = limpiarTextoOpcional(request.telefonoDestinatario());
            if (telefono == null && clienteAsociado != null) {
                telefono = limpiarTextoOpcional(clienteAsociado.getTelefono());
            }
            if (direccion == null || telefono == null) {
                throw new BusinessRuleException("Los pedidos por DELIVERY requieren dirección de entrega y teléfono de contacto.");
            }

            if (actual.getRol() != NombreRol.CLIENTE
                    && request.costoEnvio() != null
                    && request.costoEnvio().compareTo(BigDecimal.ZERO) > 0) {
                costoEnvio = request.costoEnvio().setScale(2, RoundingMode.HALF_UP);
            } else {
                costoEnvio = COSTO_ENVIO_DELIVERY_DEFECTO;
            }

            Entrega entrega = new Entrega();
            entrega.setDireccionEntrega(direccion);
            entrega.setReferenciaDireccion(limpiarTextoOpcional(request.referenciaDireccion()));
            entrega.setTelefonoDestinatario(telefono);
            entrega.setEstadoEntrega(EstadoEntrega.PENDIENTE_ASIGNACION);
            pedido.setEntrega(entrega);
        } else if (tipo == TipoPedido.RECOJO_TIENDA) {
            if (clienteAsociado == null && pedido.getNombreClienteEventual() == null) {
                throw new BusinessRuleException("Debe indicar el cliente o nombre para el recojo en tienda.");
            }
        }

        // Procesar ítems, bloquear productos en orden ID ascendente sin duplicados y calcular subtotal exacto
        BigDecimal subtotalAcumulado = procesarYDescontarItemsOrdenados(pedido, request.items());

        BigDecimal descuento = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        if (actual.getRol() != NombreRol.CLIENTE && request.descuento() != null) {
            descuento = request.descuento().setScale(2, RoundingMode.HALF_UP);
        }
        if (descuento.compareTo(BigDecimal.ZERO) < 0 || descuento.compareTo(subtotalAcumulado) > 0) {
            throw new BusinessRuleException("El descuento no puede ser negativo ni superar el subtotal del pedido.");
        }

        BigDecimal totalExacto = subtotalAcumulado
                .subtract(descuento)
                .add(costoEnvio)
                .setScale(2, RoundingMode.HALF_UP);

        pedido.setSubtotal(subtotalAcumulado);
        pedido.setDescuento(descuento);
        pedido.setCostoEnvio(costoEnvio);
        pedido.setTotal(totalExacto);

        // Registrar entrada inicial en historial_pedidos
        HistorialPedido historialInicial = new HistorialPedido();
        historialInicial.setEstadoAnterior(null);
        historialInicial.setEstadoNuevo(EstadoPedido.PENDIENTE);
        historialInicial.setUsuarioResponsable(usuarioActor);
        historialInicial.setComentario("Pedido creado (" + tipo.name() + ")");
        pedido.agregarHistorial(historialInicial);

        Pedido guardado = pedidoRepository.save(pedido);
        return pedidoMapper.toPedidoResponse(
                guardado,
                guardado.getDetalles(),
                guardado.getPagos(),
                guardado.getHistorial()
        );
    }

    @Transactional
    public PedidoResponse cambiarEstado(Long pedidoId, CambioEstadoPedidoRequest request) {
        CustomUserDetails actual = obtenerUsuarioAutenticado();
        Usuario usuarioActor = usuarioRepository.findWithRolById(actual.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Usuario autenticado no encontrado."));

        // 1. Obtener el ID escalar de la mesa (si aplica) sin hidratar Pedido ni Mesa en caché L1
        Optional<Long> mesaIdPrevia = pedidoRepository.findMesaIdById(pedidoId);

        // 2. Orden canónico de bloqueo: MESA (M) -> PEDIDO (P) -> PRODUCTOS (X ascendente)
        Mesa mesaBloqueada = null;
        if (mesaIdPrevia.isPresent()) {
            mesaBloqueada = mesaRepository.findByIdForUpdate(mesaIdPrevia.get())
                    .orElseThrow(() -> new ResourceNotFoundException("Mesa no encontrada con ID: " + mesaIdPrevia.get()));
        }

        if (mesaBloqueada != null) {
            atencionMesaService.bloquearOperacionPedido(pedidoRepository.findAtencionId(pedidoId).orElse(null), actual.getRol() == NombreRol.MOZO);
        }
        Pedido pedido = pedidoRepository.findByIdForUpdate(pedidoId)
                .orElseThrow(() -> new ResourceNotFoundException("Pedido no encontrado con ID: " + pedidoId));

        if (mesaBloqueada != null) {
            if (pedido.getMesa() != null && !Objects.equals(pedido.getMesa().getId(), mesaBloqueada.getId())) {
                throw new ConflictException("La mesa asociada al pedido cambió durante la operación.");
            }
            pedido.setMesa(mesaBloqueada);
        } else if (pedido.getMesa() != null) {
            throw new ConflictException("El pedido fue asociado a una mesa concurrentemente durante la operación.");
        }

        EstadoPedido estadoActual = pedido.getEstado();
        EstadoPedido estadoNuevo = request.estadoNuevo();

        if (estadoActual == EstadoPedido.ENTREGADO || estadoActual == EstadoPedido.CANCELADO) {
            throw new BusinessRuleException("No se puede cambiar el estado de un pedido que ya fue " + estadoActual);
        }
        if (estadoActual == estadoNuevo) {
            throw new BusinessRuleException("El pedido ya se encuentra en el estado " + estadoNuevo);
        }

        validarTransicionSecuencialEstado(pedido, estadoActual, estadoNuevo);
        validarPermisosTransicionEstado(actual, pedido, estadoActual, estadoNuevo);

        pedido.setEstado(estadoNuevo);
        String comentarioLimpio = limpiarTextoOpcional(request.comentario());

        if (estadoNuevo == EstadoPedido.CANCELADO) {
            if (pedido.getTipoPedido() == TipoPedido.SALON && !pagoRepository.findByPedidoIdAndEstado(pedido.getId(), com.polleria.enums.EstadoPago.COMPLETADO).isEmpty()) {
                throw new ConflictException("No se puede cancelar una comanda de salón con pagos completados; requiere revisión financiera.");
            }
            restaurarStockPorCancelacion(pedido.getId());
            // La mesa permanece ocupada hasta finalizar la atención, incluso al entregar o cancelar.
            if (pedido.getEntrega() != null) {
                pedido.getEntrega().setEstadoEntrega(EstadoEntrega.INCIDENCIA);
            }
        } else if (estadoNuevo == EstadoPedido.ENTREGADO) {
            // La mesa permanece ocupada hasta finalizar la atención, incluso al entregar o cancelar.
            if (pedido.getEntrega() != null) {
                Entrega entrega = pedido.getEntrega();
                OffsetDateTime ahora = OffsetDateTime.now();
                if (actual.getRol() == NombreRol.REPARTIDOR && entrega.getRepartidor() == null) {
                    entrega.setRepartidor(usuarioActor);
                }
                if (entrega.getHoraAsignacion() == null && entrega.getRepartidor() != null) {
                    entrega.setHoraAsignacion(ahora);
                }
                entrega.setEstadoEntrega(EstadoEntrega.ENTREGADO);
                entrega.setHoraEntregaReal(ahora);
                registrarObservacionEntrega(entrega, comentarioLimpio);
            }
        } else if (estadoNuevo == EstadoPedido.EN_CAMINO && pedido.getEntrega() != null) {
            Entrega entrega = pedido.getEntrega();
            OffsetDateTime ahora = OffsetDateTime.now();
            if (actual.getRol() == NombreRol.REPARTIDOR && entrega.getRepartidor() == null) {
                entrega.setRepartidor(usuarioActor);
            }
            if (entrega.getHoraAsignacion() == null) {
                entrega.setHoraAsignacion(ahora);
            }
            entrega.setEstadoEntrega(EstadoEntrega.EN_RUTA);
            if (entrega.getHoraSalida() == null) {
                entrega.setHoraSalida(ahora);
            }
            registrarObservacionEntrega(entrega, comentarioLimpio);
        }

        HistorialPedido registroHistorial = new HistorialPedido();
        registroHistorial.setPedido(pedido);
        registroHistorial.setEstadoAnterior(estadoActual);
        registroHistorial.setEstadoNuevo(estadoNuevo);
        registroHistorial.setUsuarioResponsable(usuarioActor);
        registroHistorial.setComentario(
                comentarioLimpio != null
                        ? comentarioLimpio
                        : "Cambio de estado de " + estadoActual + " a " + estadoNuevo
        );
        historialPedidoRepository.save(registroHistorial);

        Pedido actualizado = pedidoRepository.save(pedido);
        return construirPedidoResponseCompleto(actualizado);
    }

    private BigDecimal procesarYDescontarItemsOrdenados(Pedido pedido, List<DetallePedidoRequest> itemsReq) {
        Map<Long, Promocion> promocionesPorId = new LinkedHashMap<>();
        Map<Long, List<ProductoCantidadProjection>> componentesPorPromocionId = new LinkedHashMap<>();
        Set<Long> idsProductosRequeridos = new TreeSet<>();

        // 1. Validar estructura de líneas y resolver demandas de promociones mediante proyecciones sin hidratar Producto en L1
        for (DetallePedidoRequest itemReq : itemsReq) {
            boolean tieneProducto = itemReq.productoId() != null;
            boolean tienePromocion = itemReq.promocionId() != null;

            if (tieneProducto == tienePromocion) {
                throw new BusinessRuleException(
                        "Cada ítem del pedido debe especificar exactamente un producto o una promoción, nunca ambos ni ninguno."
                );
            }
            if (itemReq.cantidad() == null || itemReq.cantidad() <= 0) {
                throw new BusinessRuleException("La cantidad de cada ítem debe ser mayor a cero.");
            }

            if (tieneProducto) {
                idsProductosRequeridos.add(itemReq.productoId());
            } else {
                Long promoId = itemReq.promocionId();
                if (!promocionesPorId.containsKey(promoId)) {
                    Promocion promocion = promocionRepository.findById(promoId)
                            .orElseThrow(() -> new ResourceNotFoundException("Promoción no encontrada con ID: " + promoId));
                    LocalDate hoy = LocalDate.now();
                    if (!Boolean.TRUE.equals(promocion.getActiva())
                            || hoy.isBefore(promocion.getFechaInicio())
                            || hoy.isAfter(promocion.getFechaFin())) {
                        throw new BusinessRuleException("La promoción '" + promocion.getNombre() + "' no se encuentra vigente.");
                    }
                    List<ProductoCantidadProjection> componentes = obtenerComponentesPromocionSinHidratar(promocion);
                    promocionesPorId.put(promoId, promocion);
                    componentesPorPromocionId.put(promoId, componentes);
                    for (ProductoCantidadProjection comp : componentes) {
                        idsProductosRequeridos.add(comp.productoId());
                    }
                }
            }
        }

        // 2. Bloquear todos los productos requeridos en un único lote ordenado por ID ascendente sin duplicados
        List<Producto> productosBloqueados = productoRepository.findAllByIdsForUpdateAsc(idsProductosRequeridos);
        Map<Long, Producto> productosPorId = new LinkedHashMap<>();
        for (Producto prod : productosBloqueados) {
            productosPorId.put(prod.getId(), prod);
        }
        for (Long idRequerido : idsProductosRequeridos) {
            if (!productosPorId.containsKey(idRequerido)) {
                throw new ResourceNotFoundException("Producto no encontrado con ID: " + idRequerido);
            }
        }

        // 3. Validar disponibilidad y stock sobre las instancias bloqueadas frescas, descontar y construir detalles
        BigDecimal subtotalAcumulado = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        for (DetallePedidoRequest itemReq : itemsReq) {
            int cantidad = itemReq.cantidad();
            DetallePedido detalle = new DetallePedido();
            detalle.setCantidad(cantidad);
            detalle.setNotasCocina(limpiarTextoOpcional(itemReq.notasCocina()));

            if (itemReq.productoId() != null) {
                Producto producto = productosPorId.get(itemReq.productoId());
                if (!Boolean.TRUE.equals(producto.getDisponible())) {
                    throw new BusinessRuleException("El producto '" + producto.getNombre() + "' no se encuentra disponible.");
                }
                if (producto.getStockDiario() < cantidad) {
                    throw new BusinessRuleException(String.format(
                            "Stock insuficiente para '%s'. Solicitado: %d, disponible: %d.",
                            producto.getNombre(), cantidad, producto.getStockDiario()
                    ));
                }
                producto.setStockDiario(producto.getStockDiario() - cantidad);

                BigDecimal precioUnitario = producto.getPrecio().setScale(2, RoundingMode.HALF_UP);
                BigDecimal subtotal = precioUnitario.multiply(BigDecimal.valueOf(cantidad)).setScale(2, RoundingMode.HALF_UP);

                detalle.setProducto(producto);
                detalle.setDescripcionItem(producto.getNombre());
                detalle.setPrecioUnitario(precioUnitario);
                detalle.setSubtotal(subtotal);
            } else {
                Promocion promocion = promocionesPorId.get(itemReq.promocionId());
                List<ProductoCantidadProjection> componentes = componentesPorPromocionId.get(itemReq.promocionId());

                for (ProductoCantidadProjection comp : componentes) {
                    Producto prodComp = productosPorId.get(comp.productoId());
                    int requerido = comp.cantidad() * cantidad;
                    if (prodComp.getStockDiario() < requerido) {
                        throw new BusinessRuleException(String.format(
                                "Stock insuficiente del componente '%s' para la promoción '%s'.",
                                prodComp.getNombre(), promocion.getNombre()
                        ));
                    }
                    prodComp.setStockDiario(prodComp.getStockDiario() - requerido);
                }

                BigDecimal precioUnitario = promocion.getPrecioPromocional().setScale(2, RoundingMode.HALF_UP);
                BigDecimal subtotal = precioUnitario.multiply(BigDecimal.valueOf(cantidad)).setScale(2, RoundingMode.HALF_UP);

                detalle.setPromocion(promocion);
                detalle.setDescripcionItem(promocion.getNombre());
                detalle.setPrecioUnitario(precioUnitario);
                detalle.setSubtotal(subtotal);
            }

            pedido.agregarDetalle(detalle);
            subtotalAcumulado = subtotalAcumulado.add(detalle.getSubtotal()).setScale(2, RoundingMode.HALF_UP);
        }

        // 4. Persistir cambios de stock en orden ID ascendente
        for (Producto prod : productosBloqueados) {
            productoRepository.save(prod);
        }

        return subtotalAcumulado;
    }

    private void restaurarStockPorCancelacion(Long pedidoId) {
        List<DetalleDemandaProjection> demandas = detallePedidoRepository.findDemandaByPedidoId(pedidoId);
        if (demandas == null || demandas.isEmpty()) {
            return;
        }

        Map<Long, Integer> cantidadesPorProductoId = new TreeMap<>();
        for (DetalleDemandaProjection det : demandas) {
            int cantidadLinea = det.cantidad() != null ? det.cantidad() : 0;
            if (cantidadLinea <= 0) {
                continue;
            }
            if (det.productoId() != null) {
                cantidadesPorProductoId.merge(det.productoId(), cantidadLinea, Integer::sum);
            } else if (det.promocionId() != null) {
                List<ProductoCantidadProjection> componentes = obtenerComponentesPromocionPorIdSinHidratar(det.promocionId());
                for (ProductoCantidadProjection comp : componentes) {
                    int devolver = comp.cantidad() * cantidadLinea;
                    cantidadesPorProductoId.merge(comp.productoId(), devolver, Integer::sum);
                }
            }
        }

        if (cantidadesPorProductoId.isEmpty()) {
            return;
        }

        List<Producto> productosBloqueados = productoRepository.findAllByIdsForUpdateAsc(cantidadesPorProductoId.keySet());
        for (Producto prod : productosBloqueados) {
            int incremento = cantidadesPorProductoId.getOrDefault(prod.getId(), 0);
            prod.setStockDiario(prod.getStockDiario() + incremento);
            productoRepository.save(prod);
        }
    }

    private List<ProductoCantidadProjection> obtenerComponentesPromocionSinHidratar(Promocion promocion) {
        if (promocionProductoRepository != null) {
            return promocionProductoRepository.findProductosCantidadByPromocionId(promocion.getId());
        }
        return promocion.getItemsPromocion().stream()
                .map(pp -> new ProductoCantidadProjection(pp.getProducto().getId(), pp.getCantidad()))
                .toList();
    }

    private List<ProductoCantidadProjection> obtenerComponentesPromocionPorIdSinHidratar(Long promocionId) {
        if (promocionProductoRepository != null) {
            return promocionProductoRepository.findProductosCantidadByPromocionId(promocionId);
        }
        return promocionRepository.findById(promocionId)
                .map(this::obtenerComponentesPromocionSinHidratar)
                .orElse(List.of());
    }

    private void validarPermisosCreacionPorTipo(NombreRol rol, TipoPedido tipo) {
        if (rol == NombreRol.CLIENTE && tipo == TipoPedido.SALON) {
            throw new AccessDeniedException("Un cliente en línea únicamente puede registrar pedidos para DELIVERY o RECOJO_TIENDA.");
        }
        if (rol == NombreRol.COCINERO || rol == NombreRol.REPARTIDOR) {
            throw new AccessDeniedException("Su rol operativo no está autorizado para registrar nuevos pedidos.");
        }
    }

    private Usuario resolverClienteDelPedido(PedidoRequest request, CustomUserDetails actual, Usuario usuarioActor) {
        if (actual.getRol() == NombreRol.CLIENTE) {
            if (request.clienteId() != null && !request.clienteId().equals(actual.getId())) {
                throw new AccessDeniedException("No puede registrar un pedido a nombre de otro cliente.");
            }
            return usuarioActor;
        }
        if (request.clienteId() != null) {
            return usuarioRepository.findWithRolById(request.clienteId())
                    .orElseThrow(() -> new ResourceNotFoundException("Cliente no encontrado con ID: " + request.clienteId()));
        }
        return null;
    }

    private void validarTransicionSecuencialEstado(
            Pedido pedido,
            EstadoPedido estadoActual,
            EstadoPedido estadoNuevo) {
        if (estadoNuevo == EstadoPedido.EN_CAMINO && pedido.getTipoPedido() != TipoPedido.DELIVERY) {
            throw new BusinessRuleException("El estado EN_CAMINO es exclusivo para pedidos de tipo DELIVERY.");
        }

        boolean transicionValida = switch (estadoActual) {
            case PENDIENTE -> estadoNuevo == EstadoPedido.CONFIRMADO || estadoNuevo == EstadoPedido.CANCELADO;
            case CONFIRMADO -> estadoNuevo == EstadoPedido.EN_PREPARACION || estadoNuevo == EstadoPedido.CANCELADO;
            case EN_PREPARACION -> estadoNuevo == EstadoPedido.LISTO || estadoNuevo == EstadoPedido.CANCELADO;
            case LISTO -> {
                if (pedido.getTipoPedido() == TipoPedido.DELIVERY) {
                    yield estadoNuevo == EstadoPedido.EN_CAMINO || estadoNuevo == EstadoPedido.ENTREGADO || estadoNuevo == EstadoPedido.CANCELADO;
                }
                yield estadoNuevo == EstadoPedido.ENTREGADO || estadoNuevo == EstadoPedido.CANCELADO;
            }
            case EN_CAMINO -> estadoNuevo == EstadoPedido.ENTREGADO || estadoNuevo == EstadoPedido.CANCELADO;
            default -> false;
        };

        if (!transicionValida) {
            throw new BusinessRuleException(
                    "Transición de estado no permitida: no se puede pasar de " + estadoActual + " a " + estadoNuevo
            );
        }
    }

    private void validarPermisosTransicionEstado(
            CustomUserDetails actual,
            Pedido pedido,
            EstadoPedido estadoActual,
            EstadoPedido estadoNuevo) {
        NombreRol rol = actual.getRol();
        if (rol == NombreRol.CLIENTE) {
            if (pedido.getCliente() == null || !pedido.getCliente().getId().equals(actual.getId())) {
                throw new AccessDeniedException("No puede modificar el pedido de otro cliente.");
            }
            if (estadoNuevo != EstadoPedido.CANCELADO) {
                throw new AccessDeniedException("El cliente únicamente puede cancelar su pedido.");
            }
            if (estadoActual != EstadoPedido.PENDIENTE) {
                throw new BusinessRuleException("Solo puede cancelar un pedido mientras aún se encuentre en estado PENDIENTE.");
            }
        } else if (rol == NombreRol.MOZO) {
            boolean permitido = (estadoActual == EstadoPedido.PENDIENTE && estadoNuevo == EstadoPedido.CONFIRMADO)
                    || (estadoActual == EstadoPedido.LISTO && pedido.getTipoPedido() != TipoPedido.DELIVERY && estadoNuevo == EstadoPedido.ENTREGADO)
                    || (estadoNuevo == EstadoPedido.CANCELADO
                            && (estadoActual == EstadoPedido.PENDIENTE || estadoActual == EstadoPedido.CONFIRMADO));
            if (!permitido) {
                throw new AccessDeniedException("El mozo no está autorizado para cambiar el pedido de " + estadoActual + " a " + estadoNuevo);
            }
        } else if (rol == NombreRol.COCINERO) {
            boolean permitido = (estadoActual == EstadoPedido.PENDIENTE && estadoNuevo == EstadoPedido.CONFIRMADO)
                    || (estadoActual == EstadoPedido.CONFIRMADO && estadoNuevo == EstadoPedido.EN_PREPARACION)
                    || (estadoActual == EstadoPedido.EN_PREPARACION && estadoNuevo == EstadoPedido.LISTO);
            if (!permitido) {
                throw new AccessDeniedException("Cocina únicamente puede avanzar estados a CONFIRMADO, EN_PREPARACION o LISTO.");
            }
        } else if (rol == NombreRol.REPARTIDOR) {
            boolean permitido = pedido.getTipoPedido() == TipoPedido.DELIVERY
                    && ((estadoActual == EstadoPedido.LISTO && estadoNuevo == EstadoPedido.EN_CAMINO)
                            || (estadoActual == EstadoPedido.EN_CAMINO && estadoNuevo == EstadoPedido.ENTREGADO));
            if (!permitido) {
                throw new AccessDeniedException("El repartidor únicamente puede avanzar pedidos DELIVERY de LISTO a EN_CAMINO y de EN_CAMINO a ENTREGADO.");
            }
            Entrega entrega = pedido.getEntrega();
            if (entrega != null && entrega.getRepartidor() != null
                    && !Objects.equals(entrega.getRepartidor().getId(), actual.getId())) {
                throw new AccessDeniedException(
                        "No está autorizado para modificar o finalizar una entrega asignada a otro repartidor."
                );
            }
        }
    }

    private PedidoResponse construirPedidoResponseCompleto(Pedido pedido) {
        List<DetallePedido> detalles = detallePedidoRepository.findByPedidoIdOrderByIdAsc(pedido.getId());
        List<Pago> pagos = pagoRepository.findByPedidoIdOrderByFechaPagoDesc(pedido.getId());
        List<HistorialPedido> historial = historialPedidoRepository.findByPedidoIdOrderByFechaCambioAsc(pedido.getId());
        return pedidoMapper.toPedidoResponse(pedido, detalles, pagos, historial);
    }

    private Pedido buscarEntidadPorId(Long id) {
        return pedidoRepository.findWithRelacionesById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Pedido no encontrado con ID: " + id));
    }

    private CustomUserDetails obtenerUsuarioAutenticado() {
        return securityUtils.obtenerUsuarioActualOpcional()
                .orElseThrow(() -> new AccessDeniedException("Debe iniciar sesión para realizar esta operación."));
    }

    private String generarNumeroUnicoPedido(OffsetDateTime fecha) {
        String prefijo = "PED-" + fecha.format(FORMATO_FECHA_PEDIDO) + "-";
        for (int intento = 0; intento < 10; intento++) {
            String sufijo = UUID.randomUUID().toString().substring(0, 4).toUpperCase();
            String candidato = prefijo + sufijo;
            if (!pedidoRepository.existsByNumeroPedidoIgnoreCase(candidato)) {
                return candidato;
            }
        }
        return prefijo + (System.currentTimeMillis() % 10000);
    }

    private void registrarObservacionEntrega(Entrega entrega, String comentarioLimpio) {
        if (entrega == null || comentarioLimpio == null) {
            return;
        }
        String actual = limpiarTextoOpcional(entrega.getObservacionesEntrega());
        if (actual == null) {
            entrega.setObservacionesEntrega(truncarTexto(comentarioLimpio, 300));
            return;
        }
        if (actual.equals(comentarioLimpio) || actual.endsWith(" | " + comentarioLimpio)) {
            return;
        }
        String combinado = actual + " | " + comentarioLimpio;
        if (combinado.length() <= 300) {
            entrega.setObservacionesEntrega(combinado);
        } else if (actual.length() < 297) {
            entrega.setObservacionesEntrega(truncarTexto(combinado, 300));
        }
    }

    private String truncarTexto(String valor, int maxLongitud) {
        if (valor == null || valor.length() <= maxLongitud) {
            return valor;
        }
        return valor.substring(0, maxLongitud);
    }

    private String limpiarTextoOpcional(String valor) {
        if (valor == null || valor.isBlank()) {
            return null;
        }
        return valor.trim();
    }
}

