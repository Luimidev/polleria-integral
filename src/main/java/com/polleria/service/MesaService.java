package com.polleria.service;

import com.polleria.dto.request.MesaRequest;
import com.polleria.dto.response.MesaResponse;
import com.polleria.enums.EstadoMesa;
import com.polleria.enums.EstadoPedido;
import com.polleria.exception.BusinessRuleException;
import com.polleria.exception.ConflictException;
import com.polleria.exception.ResourceNotFoundException;
import com.polleria.mapper.MesaReservaMapper;
import com.polleria.model.Mesa;
import com.polleria.repository.MesaRepository;
import com.polleria.repository.PedidoRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class MesaService {
    private AtencionMesaService atencionMesaService;
    @Autowired
    public void configurarAtenciones(AtencionMesaService servicio) { this.atencionMesaService = servicio; }

    private static final List<EstadoPedido> ESTADOS_PEDIDO_ACTIVOS = List.of(
            EstadoPedido.PENDIENTE,
            EstadoPedido.CONFIRMADO,
            EstadoPedido.EN_PREPARACION,
            EstadoPedido.LISTO
    );

    private final MesaRepository mesaRepository;
    private final PedidoRepository pedidoRepository;
    private final MesaReservaMapper mesaReservaMapper;

    public MesaService(MesaRepository mesaRepository, MesaReservaMapper mesaReservaMapper) {
        this(mesaRepository, null, mesaReservaMapper);
    }

    @Autowired
    public MesaService(
            MesaRepository mesaRepository,
            PedidoRepository pedidoRepository,
            MesaReservaMapper mesaReservaMapper) {
        this.mesaRepository = mesaRepository;
        this.pedidoRepository = pedidoRepository;
        this.mesaReservaMapper = mesaReservaMapper;
    }

    @Transactional(readOnly = true)
    public List<MesaResponse> listarDisponibles() {
        return mesaRepository.findByActivaTrueAndEstadoOrderByNumeroAsc(EstadoMesa.DISPONIBLE).stream()
                .map(mesaReservaMapper::toMesaResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<MesaResponse> listarActivas() {
        return mesaRepository.findByActivaTrueOrderByNumeroAsc().stream()
                .map(mesaReservaMapper::toMesaResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<MesaResponse> listarTodas() {
        return mesaRepository.findAllByOrderByNumeroAsc().stream()
                .map(mesaReservaMapper::toMesaResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public MesaResponse obtenerPorId(Long id) {
        return mesaReservaMapper.toMesaResponse(buscarEntidadPorId(id));
    }

    @Transactional
    public MesaResponse crear(MesaRequest request) {
        String numeroNormalizado = request.numero().trim().toUpperCase();
        if (mesaRepository.existsByNumeroIgnoreCase(numeroNormalizado)) {
            throw new ConflictException("Ya existe una mesa registrada con el número: " + numeroNormalizado);
        }

        Mesa mesa = new Mesa();
        mesa.setNumero(numeroNormalizado);
        mesa.setCapacidad(request.capacidad());
        mesa.setUbicacion(normalizarUbicacion(request.ubicacion()));
        mesa.setEstado(request.estado() != null ? request.estado() : EstadoMesa.DISPONIBLE);
        mesa.setActiva(request.activa() != null ? request.activa() : true);

        return mesaReservaMapper.toMesaResponse(mesaRepository.save(mesa));
    }

    @Transactional
    public MesaResponse actualizar(Long id, MesaRequest request) {
        Mesa mesa = buscarEntidadParaEscritura(id);
        String numeroNormalizado = request.numero().trim().toUpperCase();

        if (!mesa.getNumero().equalsIgnoreCase(numeroNormalizado)
                && mesaRepository.existsByNumeroIgnoreCase(numeroNormalizado)) {
            throw new ConflictException("Ya existe otra mesa registrada con el número: " + numeroNormalizado);
        }

        if ((request.estado() != null && request.estado() != EstadoMesa.OCUPADA)
                || Boolean.FALSE.equals(request.activa())) {
            verificarSinPedidosActivosEnMesa(id);
        }

        mesa.setNumero(numeroNormalizado);
        mesa.setCapacidad(request.capacidad());
        if (request.ubicacion() != null && !request.ubicacion().isBlank()) {
            mesa.setUbicacion(normalizarUbicacion(request.ubicacion()));
        }
        if (request.estado() != null) {
            mesa.setEstado(request.estado());
        }
        if (request.activa() != null) {
            mesa.setActiva(request.activa());
        }

        return mesaReservaMapper.toMesaResponse(mesaRepository.save(mesa));
    }

    @Transactional
    public MesaResponse cambiarEstado(Long id, EstadoMesa nuevoEstado) {
        if (nuevoEstado == null) {
            throw new BusinessRuleException("Debe especificar el nuevo estado de la mesa.");
        }
        Mesa mesa = buscarEntidadParaEscritura(id);
        if (!Boolean.TRUE.equals(mesa.getActiva()) && nuevoEstado == EstadoMesa.OCUPADA) {
            throw new BusinessRuleException("No se puede ocupar una mesa que se encuentra inactiva.");
        }
        if (nuevoEstado != EstadoMesa.OCUPADA) {
            verificarSinPedidosActivosEnMesa(id);
        }
        mesa.setEstado(nuevoEstado);
        return mesaReservaMapper.toMesaResponse(mesaRepository.save(mesa));
    }

    private void verificarSinPedidosActivosEnMesa(Long mesaId) {
        if (atencionMesaService != null) atencionMesaService.verificarSinAtencionActiva(mesaId);
        if (pedidoRepository != null
                && pedidoRepository.existsPedidoActivoEnMesa(mesaId, ESTADOS_PEDIDO_ACTIVOS)) {
            throw new BusinessRuleException(
                    "No se puede liberar ni cambiar el estado de la mesa porque aún tiene pedidos activos en curso."
            );
        }
    }

    private Mesa buscarEntidadPorId(Long id) {
        return mesaRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Mesa no encontrada con ID: " + id));
    }

    private Mesa buscarEntidadParaEscritura(Long id) {
        return mesaRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("Mesa no encontrada con ID: " + id));
    }

    private String normalizarUbicacion(String ubicacion) {
        if (ubicacion == null || ubicacion.isBlank()) {
            return "PRIMER_PISO";
        }
        return ubicacion.trim().toUpperCase();
    }
}

