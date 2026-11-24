package com.polleria.service;

import com.polleria.dto.request.CambioEstadoReservaRequest;
import com.polleria.dto.request.ReservaRequest;
import com.polleria.dto.response.ReservaResponse;
import com.polleria.enums.EstadoMesa;
import com.polleria.enums.EstadoReserva;
import com.polleria.enums.NombreRol;
import com.polleria.exception.BusinessRuleException;
import com.polleria.exception.ConflictException;
import com.polleria.exception.ResourceNotFoundException;
import com.polleria.mapper.MesaReservaMapper;
import com.polleria.model.Mesa;
import com.polleria.model.Reserva;
import com.polleria.model.Usuario;
import com.polleria.repository.MesaRepository;
import com.polleria.repository.PedidoRepository;
import com.polleria.repository.ReservaRepository;
import com.polleria.repository.UsuarioRepository;
import com.polleria.security.CustomUserDetails;
import com.polleria.security.SecurityUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

@Service
public class ReservaService {
    private AtencionMesaService atencionMesaService;
    @org.springframework.beans.factory.annotation.Autowired
    public void configurarAtenciones(AtencionMesaService servicio) { this.atencionMesaService = servicio; }

    private static final DateTimeFormatter FORMATO_FECHA_CODIGO = DateTimeFormatter.ofPattern("yyyyMMdd");

    private final ReservaRepository reservaRepository;
    private final MesaRepository mesaRepository;
    private final PedidoRepository pedidoRepository;
    private final UsuarioRepository usuarioRepository;
    private final MesaReservaMapper mesaReservaMapper;
    private final SecurityUtils securityUtils;

    public ReservaService(
            ReservaRepository reservaRepository,
            MesaRepository mesaRepository,
            UsuarioRepository usuarioRepository,
            MesaReservaMapper mesaReservaMapper,
            SecurityUtils securityUtils) {
        this(reservaRepository, mesaRepository, null, usuarioRepository, mesaReservaMapper, securityUtils);
    }

    @Autowired
    public ReservaService(
            ReservaRepository reservaRepository,
            MesaRepository mesaRepository,
            PedidoRepository pedidoRepository,
            UsuarioRepository usuarioRepository,
            MesaReservaMapper mesaReservaMapper,
            SecurityUtils securityUtils) {
        this.reservaRepository = reservaRepository;
        this.mesaRepository = mesaRepository;
        this.pedidoRepository = pedidoRepository;
        this.usuarioRepository = usuarioRepository;
        this.mesaReservaMapper = mesaReservaMapper;
        this.securityUtils = securityUtils;
    }

    @Transactional(readOnly = true)
    public List<ReservaResponse> listarMisReservas() {
        CustomUserDetails actual = obtenerUsuarioAutenticado();
        return reservaRepository.findByClienteIdOrderByFechaHoraReservaDesc(actual.getId()).stream()
                .map(mesaReservaMapper::toReservaResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<ReservaResponse> listarTodas(EstadoReserva estadoFiltro) {
        List<Reserva> reservas = (estadoFiltro != null)
                ? reservaRepository.findByEstadoOrderByFechaHoraReservaAsc(estadoFiltro)
                : reservaRepository.findAllByOrderByFechaHoraReservaDesc();
        return reservas.stream()
                .map(mesaReservaMapper::toReservaResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public ReservaResponse obtenerPorId(Long id) {
        CustomUserDetails actual = obtenerUsuarioAutenticado();
        Reserva reserva = buscarEntidadPorId(id);

        if (actual.getRol() == NombreRol.CLIENTE
                && (reserva.getCliente() == null || !reserva.getCliente().getId().equals(actual.getId()))) {
            throw new AccessDeniedException("No tiene permiso para consultar reservas de otro cliente.");
        }

        return mesaReservaMapper.toReservaResponse(reserva);
    }

    @Transactional
    public ReservaResponse crear(ReservaRequest request) {
        CustomUserDetails actual = obtenerUsuarioAutenticado();

        Long idClienteObjetivo;
        if (actual.getRol() == NombreRol.CLIENTE) {
            if (request.clienteId() != null && !request.clienteId().equals(actual.getId())) {
                throw new AccessDeniedException("Un cliente solo puede registrar reservas a su propio nombre.");
            }
            idClienteObjetivo = actual.getId();
        } else {
            idClienteObjetivo = request.clienteId() != null ? request.clienteId() : actual.getId();
        }

        Usuario cliente = usuarioRepository.findWithRolById(idClienteObjetivo)
                .orElseThrow(() -> new ResourceNotFoundException("Cliente no encontrado con ID: " + idClienteObjetivo));

        Mesa mesa = mesaRepository.findByIdForUpdate(request.mesaId())
                .orElseThrow(() -> new ResourceNotFoundException("Mesa no encontrada con ID: " + request.mesaId()));

        if (!Boolean.TRUE.equals(mesa.getActiva()) || mesa.getEstado() == EstadoMesa.MANTENIMIENTO) {
            throw new BusinessRuleException("La mesa seleccionada no se encuentra operativa para reservas.");
        }

        if (request.cantidadPersonas() > mesa.getCapacidad()) {
            throw new BusinessRuleException(String.format(
                    "La cantidad de personas (%d) supera la capacidad máxima de la mesa %s (%d personas).",
                    request.cantidadPersonas(), mesa.getNumero(), mesa.getCapacidad()
            ));
        }

        if (request.fechaHoraReserva().isBefore(OffsetDateTime.now().minusMinutes(5))) {
            throw new BusinessRuleException("La fecha y hora de la reserva no pueden estar en el pasado.");
        }

        int duracion = request.duracionEstimadaMin() != null ? request.duracionEstimadaMin() : 90;
        if (duracion < 30 || duracion > 240) {
            throw new BusinessRuleException("La duración estimada de la reserva debe estar entre 30 y 240 minutos.");
        }

        OffsetDateTime nuevoInicio = request.fechaHoraReserva();
        OffsetDateTime nuevoFin = nuevoInicio.plusMinutes(duracion);
        OffsetDateTime ventanaDesde = nuevoInicio.minusHours(4);
        OffsetDateTime ventanaHasta = nuevoFin;

        List<Reserva> candidatas = reservaRepository.findReservasEnRangoPorMesa(
                mesa.getId(),
                List.of(EstadoReserva.PENDIENTE, EstadoReserva.CONFIRMADA),
                ventanaDesde,
                ventanaHasta
        );
        boolean existeTraslape = candidatas.stream().anyMatch(r -> {
            OffsetDateTime inicioExistente = r.getFechaHoraReserva();
            int duracionExistente = r.getDuracionEstimadaMin() != null ? r.getDuracionEstimadaMin() : 90;
            OffsetDateTime finExistente = inicioExistente.plusMinutes(duracionExistente);
            return inicioExistente.isBefore(nuevoFin) && finExistente.isAfter(nuevoInicio);
        });
        if (existeTraslape) {
            throw new ConflictException("La mesa " + mesa.getNumero() + " ya tiene una reserva activa en ese rango horario.");
        }

        Reserva reserva = new Reserva();
        reserva.setCodigoReserva(generarCodigoUnicoReserva(request.fechaHoraReserva()));
        reserva.setCliente(cliente);
        reserva.setMesa(mesa);
        reserva.setFechaHoraReserva(request.fechaHoraReserva());
        reserva.setDuracionEstimadaMin(duracion);
        reserva.setCantidadPersonas(request.cantidadPersonas());
        reserva.setEstado(actual.getRol() == NombreRol.CLIENTE ? EstadoReserva.PENDIENTE : EstadoReserva.CONFIRMADA);
        reserva.setObservaciones(limpiarTextoOpcional(request.observaciones()));

        // Si la reserva es para las próximas 2 horas y la mesa está disponible, marcar como RESERVADA
        if (!request.fechaHoraReserva().isAfter(OffsetDateTime.now().plusHours(2))
                && mesa.getEstado() == EstadoMesa.DISPONIBLE) {
            mesa.setEstado(EstadoMesa.RESERVADA);
            mesaRepository.save(mesa);
        }

        Reserva guardada = reservaRepository.save(reserva);
        return mesaReservaMapper.toReservaResponse(guardada);
    }

    @Transactional
    public ReservaResponse cambiarEstado(Long id, CambioEstadoReservaRequest request) {
        CustomUserDetails actual = obtenerUsuarioAutenticado();

        // 1. Obtener el ID escalar de la mesa sin hidratar Reserva ni Mesa en caché L1
        Long mesaId = reservaRepository.findMesaIdById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Reserva no encontrada con ID: " + id));

        // 2. Orden canónico de bloqueo: MESA (M) -> RESERVA (R)
        Mesa mesa = mesaRepository.findByIdForUpdate(mesaId)
                .orElseThrow(() -> new ResourceNotFoundException("Mesa no encontrada con ID: " + mesaId));

        Reserva reserva = reservaRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("Reserva no encontrada con ID: " + id));

        if (reserva.getMesa() != null && !Objects.equals(reserva.getMesa().getId(), mesa.getId())) {
            throw new ConflictException("La mesa asociada a la reserva cambió durante la operación.");
        }
        reserva.setMesa(mesa);

        EstadoReserva estadoActual = reserva.getEstado();
        EstadoReserva nuevoEstado = request.estado();

        if (estadoActual == EstadoReserva.COMPLETADA
                || estadoActual == EstadoReserva.CANCELADA
                || estadoActual == EstadoReserva.NO_SHOW) {
            throw new BusinessRuleException("No se puede modificar una reserva que ya se encuentra en estado final: " + estadoActual);
        }

        if (estadoActual == nuevoEstado) {
            throw new BusinessRuleException("La reserva ya se encuentra en el estado " + nuevoEstado);
        }

        if (estadoActual == EstadoReserva.CONFIRMADA && nuevoEstado == EstadoReserva.PENDIENTE) {
            throw new BusinessRuleException("No se puede regresar una reserva confirmada al estado PENDIENTE.");
        }

        if (actual.getRol() == NombreRol.CLIENTE) {
            if (reserva.getCliente() == null || !reserva.getCliente().getId().equals(actual.getId())) {
                throw new AccessDeniedException("No puede modificar una reserva que pertenece a otro cliente.");
            }
            if (nuevoEstado != EstadoReserva.CANCELADA) {
                throw new AccessDeniedException("El cliente únicamente está autorizado para cancelar sus propias reservas.");
            }
        }

        if (nuevoEstado == EstadoReserva.COMPLETADA && atencionMesaService != null) {
            atencionMesaService.verificarSinAtencionActiva(mesa.getId());
        }
        reserva.setEstado(nuevoEstado);
        if (request.observaciones() != null && !request.observaciones().isBlank()) {
            reserva.setObservaciones(request.observaciones().trim());
        }

        if (nuevoEstado == EstadoReserva.CONFIRMADA && mesa.getEstado() == EstadoMesa.DISPONIBLE) {
            mesa.setEstado(EstadoMesa.RESERVADA);
            mesaRepository.save(mesa);
        } else if ((nuevoEstado == EstadoReserva.CANCELADA || nuevoEstado == EstadoReserva.NO_SHOW)
                && mesa.getEstado() == EstadoMesa.RESERVADA) {
            boolean tienePedidoActivo = pedidoRepository != null
                    && pedidoRepository.existsPedidoActivoEnMesa(mesa.getId(), PedidoRepository.ESTADOS_ACTIVOS_MESA);
            if (!tienePedidoActivo) {
                mesa.setEstado(EstadoMesa.DISPONIBLE);
                mesaRepository.save(mesa);
            }
        } else if (nuevoEstado == EstadoReserva.COMPLETADA) {
            if (mesa.getEstado() == EstadoMesa.MANTENIMIENTO || !Boolean.TRUE.equals(mesa.getActiva())) {
                throw new BusinessRuleException("La mesa asociada no se encuentra operativa para completar la reserva.");
            }
            mesa.setEstado(EstadoMesa.OCUPADA);
            mesaRepository.save(mesa);
        }

        return mesaReservaMapper.toReservaResponse(reservaRepository.save(reserva));
    }

    private Reserva buscarEntidadPorId(Long id) {
        return reservaRepository.findWithDetallesById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Reserva no encontrada con ID: " + id));
    }

    private CustomUserDetails obtenerUsuarioAutenticado() {
        return securityUtils.obtenerUsuarioActualOpcional()
                .orElseThrow(() -> new AccessDeniedException("Debe iniciar sesión para realizar esta operación."));
    }

    private String generarCodigoUnicoReserva(OffsetDateTime fecha) {
        String prefijo = "RES-" + fecha.format(FORMATO_FECHA_CODIGO) + "-";
        for (int intento = 0; intento < 10; intento++) {
            String sufijo = UUID.randomUUID().toString().substring(0, 4).toUpperCase();
            String candidato = prefijo + sufijo;
            if (!reservaRepository.existsByCodigoReservaIgnoreCase(candidato)) {
                return candidato;
            }
        }
        return prefijo + System.currentTimeMillis() % 10000;
    }

    private String limpiarTextoOpcional(String valor) {
        if (valor == null || valor.isBlank()) {
            return null;
        }
        return valor.trim();
    }
}

