package com.polleria.service;

import com.polleria.dto.request.PagoRequest;
import com.polleria.dto.response.PagoResponse;
import com.polleria.enums.EstadoPago;
import com.polleria.enums.EstadoPedido;
import com.polleria.enums.MetodoPago;
import com.polleria.enums.NombreRol;
import com.polleria.enums.TipoPedido;
import com.polleria.exception.BusinessRuleException;
import com.polleria.exception.ConflictException;
import com.polleria.exception.ResourceNotFoundException;
import com.polleria.mapper.PagoEntregaMapper;
import com.polleria.model.Pago;
import com.polleria.model.Pedido;
import com.polleria.model.Usuario;
import com.polleria.repository.PagoRepository;
import com.polleria.repository.PedidoRepository;
import com.polleria.repository.UsuarioRepository;
import com.polleria.security.CustomUserDetails;
import com.polleria.security.SecurityUtils;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

@Service
public class PagoService {
    private AtencionMesaService atencionMesaService;
    @org.springframework.beans.factory.annotation.Autowired
    public void configurarAtenciones(AtencionMesaService servicio) { this.atencionMesaService = servicio; }

    private final PagoRepository pagoRepository;
    private final PedidoRepository pedidoRepository;
    private final UsuarioRepository usuarioRepository;
    private final PagoEntregaMapper pagoEntregaMapper;
    private final SecurityUtils securityUtils;

    public PagoService(
            PagoRepository pagoRepository,
            PedidoRepository pedidoRepository,
            UsuarioRepository usuarioRepository,
            PagoEntregaMapper pagoEntregaMapper,
            SecurityUtils securityUtils) {
        this.pagoRepository = pagoRepository;
        this.pedidoRepository = pedidoRepository;
        this.usuarioRepository = usuarioRepository;
        this.pagoEntregaMapper = pagoEntregaMapper;
        this.securityUtils = securityUtils;
    }

    @Transactional(readOnly = true)
    public List<PagoResponse> listarPorPedido(Long pedidoId) {
        CustomUserDetails actual = obtenerUsuarioAutenticado();
        Pedido pedido = pedidoRepository.findWithRelacionesById(pedidoId)
                .orElseThrow(() -> new ResourceNotFoundException("Pedido no encontrado con ID: " + pedidoId));

        if (actual.getRol() == NombreRol.CLIENTE
                && (pedido.getCliente() == null || !pedido.getCliente().getId().equals(actual.getId()))) {
            throw new AccessDeniedException("No tiene permiso para consultar los pagos de otro cliente.");
        }

        return pagoRepository.findByPedidoIdOrderByFechaPagoDesc(pedidoId).stream()
                .map(pagoEntregaMapper::toPagoResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<PagoResponse> listarTodos() {
        return pagoRepository.findAllByOrderByFechaPagoDesc().stream()
                .map(pagoEntregaMapper::toPagoResponse)
                .toList();
    }

    @Transactional
    public PagoResponse registrarPago(PagoRequest request) {
        CustomUserDetails actual = obtenerUsuarioAutenticado();
        Usuario usuarioActor = usuarioRepository.findWithRolById(actual.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Usuario autenticado no encontrado."));

        // Salón comparte el bloqueo de atención con consulta/cierre; otros canales conservan su flujo.
        var mesaId = pedidoRepository.findMesaIdById(request.pedidoId());
        if (mesaId.isPresent()) {
            atencionMesaService.bloquearOperacionPedido(pedidoRepository.findAtencionId(request.pedidoId()).orElse(null), actual.getRol() == NombreRol.MOZO);
        }
        Pedido pedido = pedidoRepository.findByIdForUpdate(request.pedidoId())
                .orElseThrow(() -> new ResourceNotFoundException("Pedido no encontrado con ID: " + request.pedidoId()));

        if (pedido.getTipoPedido() == TipoPedido.SALON) {
            throw new AccessDeniedException("Salon utiliza exclusivamente el cobro acumulado de CAJERO por atencion.");
        }

        if (actual.getRol() == NombreRol.CLIENTE
                && (pedido.getCliente() == null || !pedido.getCliente().getId().equals(actual.getId()))) {
            throw new AccessDeniedException("No puede registrar pagos para un pedido que pertenece a otro cliente.");
        }

        if (actual.getRol() == NombreRol.CLIENTE && request.metodoPago() == MetodoPago.EFECTIVO) {
            throw new BusinessRuleException(
                    "Los pagos en efectivo deben ser registrados presencialmente por el mozo o cajero."
            );
        }

        if (pedido.getEstado() == EstadoPedido.CANCELADO) {
            throw new BusinessRuleException("No se puede registrar un pago para un pedido que fue CANCELADO.");
        }

        List<Pago> pagosCompletados = pagoRepository.findByPedidoIdAndEstado(pedido.getId(), EstadoPago.COMPLETADO);
        BigDecimal totalPagadoPrevio = pagosCompletados.stream()
                .map(Pago::getMonto)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);

        BigDecimal saldoPendiente = pedido.getTotal().subtract(totalPagadoPrevio).setScale(2, RoundingMode.HALF_UP);
        if (saldoPendiente.compareTo(BigDecimal.ZERO) <= 0) {
            throw new ConflictException("El pedido " + pedido.getNumeroPedido() + " ya se encuentra pagado en su totalidad.");
        }

        BigDecimal montoPago = request.monto().setScale(2, RoundingMode.HALF_UP);
        if (montoPago.compareTo(saldoPendiente) > 0) {
            throw new BusinessRuleException(String.format(
                    "El monto a pagar (S/ %s) no puede superar el saldo pendiente del pedido (S/ %s).",
                    montoPago.toPlainString(), saldoPendiente.toPlainString()
            ));
        }

        String referenciaLimpia = limpiarTextoOpcional(request.referenciaTransaccion());
        BigDecimal montoRecibido;
        BigDecimal vuelto;

        if (request.metodoPago() == MetodoPago.EFECTIVO) {
            montoRecibido = request.montoRecibido() != null
                    ? request.montoRecibido().setScale(2, RoundingMode.HALF_UP)
                    : montoPago;
            if (montoRecibido.compareTo(montoPago) < 0) {
                throw new BusinessRuleException("El monto recibido en efectivo no puede ser menor al monto a cobrar.");
            }
            vuelto = montoRecibido.subtract(montoPago).setScale(2, RoundingMode.HALF_UP);
        } else {
            if (referenciaLimpia == null) {
                throw new BusinessRuleException(
                        "Los pagos mediante " + request.metodoPago() + " requieren número de operación o referencia de transacción."
                );
            }
            if (request.montoRecibido() != null
                    && request.montoRecibido().setScale(2, RoundingMode.HALF_UP).compareTo(montoPago) < 0) {
                throw new BusinessRuleException("El monto recibido no puede ser menor al monto a cobrar.");
            }
            montoRecibido = montoPago;
            vuelto = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }

        Pago pago = new Pago();
        pago.setPedido(pedido);
        if (actual.getRol() == NombreRol.ADMIN || actual.getRol() == NombreRol.MOZO) {
            pago.setCajeroUsuario(usuarioActor);
        }
        pago.setMetodoPago(request.metodoPago());
        pago.setEstado(EstadoPago.COMPLETADO);
        pago.setMonto(montoPago);
        pago.setMontoRecibido(montoRecibido);
        pago.setVuelto(vuelto);
        pago.setReferenciaTransaccion(referenciaLimpia);

        Pago guardado = pagoRepository.save(pago);
        return pagoEntregaMapper.toPagoResponse(guardado);
    }

    private CustomUserDetails obtenerUsuarioAutenticado() {
        return securityUtils.obtenerUsuarioActualOpcional()
                .orElseThrow(() -> new AccessDeniedException("Debe iniciar sesión para realizar esta operación."));
    }

    private String limpiarTextoOpcional(String valor) {
        if (valor == null || valor.isBlank()) {
            return null;
        }
        return valor.trim();
    }
}

