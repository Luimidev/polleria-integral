package com.polleria.service;

import com.polleria.dto.request.AbrirAtencionRequest;
import com.polleria.dto.response.AtencionMesaResponse;
import com.polleria.enums.*;
import com.polleria.exception.*;
import com.polleria.model.*;
import com.polleria.repository.*;
import com.polleria.security.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.*;

@Service
@Transactional
public class AtencionMesaService {
    private final AtencionMesaRepository atenciones;
    private final MesaRepository mesas;
    private final PedidoRepository pedidos;
    private final PagoRepository pagos;
    private final ReservaRepository reservas;
    private final UsuarioRepository usuarios;
    private final SecurityUtils seguridad;
    public AtencionMesaService(AtencionMesaRepository atenciones, MesaRepository mesas,
            PedidoRepository pedidos, PagoRepository pagos, ReservaRepository reservas,
            UsuarioRepository usuarios, SecurityUtils seguridad) {
        this.atenciones = atenciones; this.mesas = mesas; this.pedidos = pedidos;
        this.pagos = pagos; this.reservas = reservas; this.usuarios = usuarios; this.seguridad = seguridad;
    }
    private CustomUserDetails actor() {
        return seguridad.obtenerUsuarioActualOpcional().orElseThrow(() -> new AccessDeniedException("Debe iniciar sesión."));
    }
    private void operador() {
        NombreRol rol = actor().getRol();
        if (rol != NombreRol.MOZO && rol != NombreRol.ADMIN) throw new AccessDeniedException("Operación exclusiva de salón.");
    }
    private void responsable(AtencionMesa a) {
        operador();
        if (actor().getRol() != NombreRol.ADMIN && !a.getMozo().getId().equals(actor().getId()))
            throw new AccessDeniedException("La atención pertenece a otro mozo.");
    }
    // CAJERO puede consultar todas las atenciones, sin adquirir permisos operativos.
    private void lector(AtencionMesa a) {
        if (actor().getRol() != NombreRol.CAJERO) responsable(a);
    }
    private Usuario usuario(Long id) {
        return usuarios.findWithRolById(id).orElseThrow(() -> new ResourceNotFoundException("Usuario no encontrado."));
    }
    private Mesa bloquearMesa(Long id) {
        return mesas.findByIdForUpdate(id).orElseThrow(() -> new ResourceNotFoundException("Mesa no encontrada."));
    }
    public void verificarSinAtencionActiva(Long mesaId) {
        if (atenciones.existsByMesaIdAndEstadoIn(mesaId, AtencionMesaRepository.ACTIVAS))
            throw new ConflictException("La mesa tiene una atención activa; finalice la atención antes de liberar, desactivar o cambiar su estado.");
    }
    // Orden de bloqueo compartido: MESA -> ATENCION -> RESERVA/PEDIDOS (IDs ascendentes) -> PRODUCTOS.
    public AtencionMesa bloquear(Long id) {
        Long mesaId = atenciones.findMesaId(id).orElseThrow(() -> new ResourceNotFoundException("Atención no encontrada."));
        bloquearMesa(mesaId);
        return atenciones.findForUpdate(id).orElseThrow(() -> new ResourceNotFoundException("Atención no encontrada."));
    }
    private void activa(AtencionMesa a) {
        if (!AtencionMesaRepository.ACTIVAS.contains(a.getEstado())) throw new ConflictException("La atención ya está finalizada.");
    }
    public AtencionMesaResponse abrir(AbrirAtencionRequest request) {
        operador();
        Mesa mesa = bloquearMesa(request.mesaId());
        verificarSinAtencionActiva(mesa.getId());
        if (!Boolean.TRUE.equals(mesa.getActiva()) || mesa.getEstado() == EstadoMesa.MANTENIMIENTO)
            throw new ConflictException("La mesa no está operativa.");
        if (mesa.getEstado() == EstadoMesa.OCUPADA) throw new ConflictException("Mesa ocupada sin atención identificada: requiere revisión de datos, no se asignarán pedidos históricos.");
        if (pedidos.existsSalonLegadoPendiente(mesa.getId())) throw new ConflictException("Existen pedidos de salón anteriores sin resolver. Revise la transición antes de abrir una nueva visita.");
        Long mozoId = request.mozoId() != null ? request.mozoId() : actor().getId();
        if (actor().getRol() == NombreRol.MOZO && !mozoId.equals(actor().getId())) throw new AccessDeniedException("No puede abrir una atención para otro mozo.");
        Usuario mozo = usuario(mozoId);
        if (!Boolean.TRUE.equals(mozo.getActivo()) || mozo.getRol().getNombre() != NombreRol.MOZO)
            throw new ConflictException("Seleccione un mozo activo como responsable.");
        AtencionMesa a = new AtencionMesa(); a.setMesa(mesa); a.setMozo(mozo);
        if (request.reservaId() != null) {
            Reserva r = reservas.findByIdForUpdate(request.reservaId()).orElseThrow(() -> new ResourceNotFoundException("Reserva no encontrada."));
            if (!r.getMesa().getId().equals(mesa.getId()) || r.getEstado() != EstadoReserva.CONFIRMADA)
                throw new ConflictException("La reserva debe estar confirmada y pertenecer a la mesa.");
            OffsetDateTime ahora = OffsetDateTime.now();
            if (ahora.isBefore(r.getFechaHoraReserva().minusMinutes(30)) || !ahora.isBefore(r.getFechaHoraReserva().plusMinutes(r.getDuracionEstimadaMin())))
                throw new ConflictException("La reserva no está dentro de su ventana de atención (30 minutos antes hasta el fin estimado).");
            r.setEstado(EstadoReserva.COMPLETADA); reservas.save(r); a.setReserva(r);
        } else {
            if (mesa.getEstado() != EstadoMesa.DISPONIBLE) throw new ConflictException("Una mesa reservada requiere identificar la reserva confirmada.");
            var cercanas = reservas.findReservasEnRangoPorMesa(mesa.getId(), List.of(EstadoReserva.PENDIENTE, EstadoReserva.CONFIRMADA), OffsetDateTime.now().minusHours(4), OffsetDateTime.now().plusMinutes(90));
            if (cercanas.stream().anyMatch(r -> r.getFechaHoraReserva().plusMinutes(r.getDuracionEstimadaMin()).isAfter(OffsetDateTime.now())))
                throw new ConflictException("Hay una reserva próxima o vigente: resuelva su atención antes de abrir sin reserva.");
        }
        mesa.setEstado(EstadoMesa.OCUPADA); mesas.save(mesa);
        return respuesta(atenciones.saveAndFlush(a));
    }
    public AtencionMesa validarNuevoPedido(Long id, Long mesaId, Long reservaId) {
        if (id == null) throw new ConflictException("Los pedidos SALON requieren atencionId. Abra o consulte primero la atención vigente.");
        AtencionMesa a = bloquear(id); responsable(a);
        if (!a.getMesa().getId().equals(mesaId)) throw new ConflictException("El pedido no pertenece a la mesa de la atención.");
        if (a.getEstado() != EstadoAtencion.ABIERTA) throw new ConflictException("Reabra la cuenta solicitada antes de agregar pedidos.");
        if (reservaId != null && (a.getReserva() == null || !a.getReserva().getId().equals(reservaId)))
            throw new ConflictException("La reserva no pertenece a esta atención.");
        return a;
    }
    // Invocado después de bloquear MESA y antes de PEDIDO; cocina mantiene sus permisos existentes.
    public void bloquearOperacionPedido(Long atencionId, boolean exigirResponsable) {
        if (atencionId == null) throw new ConflictException("Pedido histórico sin atención: requiere revisión, no puede incorporarse a una visita nueva.");
        AtencionMesa a = bloquear(atencionId); activa(a);
        if (exigirResponsable) responsable(a);
    }
    public AtencionMesaResponse consultar(Long id) {
        AtencionMesa a = bloquear(id); lector(a); return respuesta(a);
    }
    public AtencionMesaResponse vigente(Long mesaId) {
        if (actor().getRol() != NombreRol.CAJERO) operador();
        bloquearMesa(mesaId);
        AtencionMesa a = atenciones.findByMesaIdAndEstadoIn(mesaId, AtencionMesaRepository.ACTIVAS)
            .orElseThrow(() -> new ResourceNotFoundException("La mesa no tiene atención activa."));
        lector(a); return respuesta(a);
    }
    public AtencionMesaResponse solicitarCuenta(Long id) {
        AtencionMesa a = bloquear(id); responsable(a); activa(a);
        if (a.getEstado() == EstadoAtencion.ABIERTA) { a.setEstado(EstadoAtencion.CUENTA_SOLICITADA); a.setCuentaSolicitadaEn(OffsetDateTime.now()); }
        return respuesta(atenciones.save(a));
    }
    public AtencionMesaResponse reabrir(Long id, String motivo) {
        AtencionMesa a = bloquear(id); responsable(a);
        if (a.getEstado() != EstadoAtencion.CUENTA_SOLICITADA) throw new ConflictException("Solo se puede reabrir una cuenta solicitada.");
        if (motivo == null || motivo.isBlank() || motivo.trim().length() > 250) throw new ConflictException("Indique un motivo de reapertura de hasta 250 caracteres.");
        a.setEstado(EstadoAtencion.ABIERTA); a.setReabiertaEn(OffsetDateTime.now());
        a.setMotivoReapertura(motivo.trim()); a.setReabiertaPor(usuario(actor().getId()));
        return respuesta(atenciones.save(a));
    }
    // El responsable puede revisar el cierre; finalizar la atencion es exclusivo de CAJERO.
    public AtencionMesaResponse prepararCierre(Long id) {
        AtencionMesa a = bloquear(id); responsable(a);
        if (a.getEstado() != EstadoAtencion.CUENTA_SOLICITADA) throw new ConflictException("Primero debe solicitarse la cuenta.");
        return validarCierre(a);
    }
    private AtencionMesaResponse validarCierre(AtencionMesa a) {
        pedidos.findByAtencionForUpdate(a.getId());
        AtencionMesaResponse cuenta = respuesta(a);
        if (cuenta.saldoPendiente().signum() != 0) throw new ConflictException("La cuenta tiene saldo pendiente.");
        if (cuenta.pedidos().stream().anyMatch(p -> p.estado() != EstadoPedido.ENTREGADO && p.estado() != EstadoPedido.CANCELADO))
            throw new ConflictException("Hay comandas pendientes de servicio.");
        return cuenta;
    }
    @org.springframework.security.access.prepost.PreAuthorize("hasRole('CAJERO')")
    public AtencionMesaResponse cerrar(Long id) {
        if (actor().getRol() != NombreRol.CAJERO) throw new AccessDeniedException("Cierre exclusivo de CAJERO.");
        AtencionMesa a = bloquear(id);
        if (a.getEstado() == EstadoAtencion.CERRADA) return respuesta(a);
        if (a.getEstado() != EstadoAtencion.CUENTA_SOLICITADA) throw new ConflictException("Primero debe solicitarse la cuenta.");
        validarCierre(a);
        finalizar(a, EstadoAtencion.CERRADA);
        return respuesta(a);
    }
    public AtencionMesaResponse cancelar(Long id) {
        AtencionMesa a = bloquear(id); responsable(a); activa(a);
        pedidos.findByAtencionForUpdate(id);
        var cuenta = respuesta(a);
        if (cuenta.pagosCompletados().signum() != 0 || cuenta.pedidos().stream().anyMatch(p -> p.estado() != EstadoPedido.CANCELADO))
            throw new ConflictException("Solo puede cancelar una atención sin pedidos o con todas sus comandas canceladas y sin pagos.");
        finalizar(a, EstadoAtencion.CANCELADA);
        return respuesta(a);
    }
    private void finalizar(AtencionMesa a, EstadoAtencion estado) {
        a.setEstado(estado); a.setFinalizadaEn(OffsetDateTime.now()); a.setFinalizadaPor(usuario(actor().getId()));
        atenciones.saveAndFlush(a);
        a.getMesa().setEstado(EstadoMesa.DISPONIBLE); mesas.save(a.getMesa());
    }
    private AtencionMesaResponse respuesta(AtencionMesa a) {
        List<AtencionMesaResponse.PedidoCuenta> lineas = new ArrayList<>();
        BigDecimal consumo = BigDecimal.ZERO.setScale(2), pagado = BigDecimal.ZERO.setScale(2);
        for (Pedido p : pedidos.findByAtencionIdOrderByIdAsc(a.getId())) {
            if (p.getTipoPedido() != TipoPedido.SALON || !p.getMesa().getId().equals(a.getMesa().getId()))
                throw new ConflictException("Inconsistencia de pertenencia en la cuenta.");
            BigDecimal abonos = pagos.findByPedidoIdAndEstado(p.getId(), EstadoPago.COMPLETADO).stream()
                .collect(java.util.stream.Collectors.toMap(Pago::getId, Pago::getMonto, (uno, otro) -> uno)).values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
            boolean cancelado = p.getEstado() == EstadoPedido.CANCELADO;
            if (cancelado && abonos.signum() != 0) throw new ConflictException("Pedido cancelado con pagos completados: requiere revisión financiera.");
            BigDecimal importe = cancelado ? BigDecimal.ZERO : p.getTotal();
            if (abonos.compareTo(importe) > 0) throw new ConflictException("Sobrepago detectado: requiere revisión financiera.");
            consumo = consumo.add(importe); pagado = pagado.add(abonos);
            lineas.add(new AtencionMesaResponse.PedidoCuenta(p.getId(), p.getNumeroPedido(), p.getEstado(), importe, abonos, importe.subtract(abonos)));
        }
        return new AtencionMesaResponse(a.getId(), a.getMesa().getId(), a.getMesa().getNumero(), a.getMozo().getId(),
            a.getReserva() == null ? null : a.getReserva().getId(), a.getEstado(), a.getAbiertaEn(), a.getCuentaSolicitadaEn(),
            a.getReabiertaEn(), a.getMotivoReapertura(), a.getFinalizadaEn(), consumo, pagado, consumo.subtract(pagado), List.copyOf(lineas));
    }
}
