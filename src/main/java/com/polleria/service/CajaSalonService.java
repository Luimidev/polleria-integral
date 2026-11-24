package com.polleria.service;

import com.polleria.dto.request.CobroSalonRequest;
import com.polleria.dto.response.*;
import com.polleria.enums.*;
import com.polleria.exception.*;
import com.polleria.mapper.PagoEntregaMapper;
import com.polleria.model.*;
import com.polleria.repository.*;
import com.polleria.security.SecurityUtils;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;

@Service
@Transactional
@PreAuthorize("hasRole('CAJERO')")
public class CajaSalonService {
    private final AtencionMesaService atenciones;
    private final PedidoRepository pedidos;
    private final PagoRepository pagos;
    private final UsuarioRepository usuarios;
    private final SecurityUtils seguridad;
    private final PagoEntregaMapper mapper;

    public CajaSalonService(AtencionMesaService atenciones, PedidoRepository pedidos, PagoRepository pagos,
            UsuarioRepository usuarios, SecurityUtils seguridad, PagoEntregaMapper mapper) {
        this.atenciones=atenciones;this.pedidos=pedidos;this.pagos=pagos;
        this.usuarios=usuarios;this.seguridad=seguridad;this.mapper=mapper;
    }

    public CobroSalonResponse cobrar(Long atencionId, CobroSalonRequest request) {
        var actor=seguridad.obtenerUsuarioActualOpcional().orElseThrow(()->new AccessDeniedException("Debe iniciar sesion."));
        if(actor.getRol()!=NombreRol.CAJERO) throw new AccessDeniedException("Cobro de salon exclusivo de CAJERO.");
        if(request==null || request.operacionId()==null || request.metodoPago()==null || !Boolean.TRUE.equals(request.confirmado()))
            throw new BusinessRuleException("Identifique la operacion y confirme manualmente el pago recibido.");
        BigDecimal monto=importe(request.monto());
        if(monto.signum()<=0) throw new BusinessRuleException("El monto debe ser mayor que cero.");
        boolean efectivo=request.metodoPago()==MetodoPago.EFECTIVO;
        BigDecimal recibido=efectivo?importe(request.montoRecibido()):monto;
        if(recibido.compareTo(monto)<0) throw new BusinessRuleException("El efectivo recibido no cubre el monto del cobro.");
        if(!efectivo && request.montoRecibido()!=null && importe(request.montoRecibido()).compareTo(monto)!=0)
            throw new BusinessRuleException("El pago no efectivo debe coincidir con el importe confirmado.");
        String referencia=request.referenciaTransaccion()==null?null:request.referenciaTransaccion().trim().toUpperCase(Locale.ROOT);
        if(referencia!=null && referencia.isEmpty()) referencia=null;
        if(referencia!=null && referencia.length()>80) throw new BusinessRuleException("La referencia admite hasta 80 caracteres.");
        if(!efectivo && referencia==null) throw new BusinessRuleException("Registre la operacion o voucher del pago confirmado externamente.");
        String huella=huella(atencionId+"|"+actor.getId()+"|"+request.metodoPago()+"|"+monto+"|"+recibido+"|"+Objects.toString(referencia,""));

        pagos.bloquearClave(35,request.operacionId().toString());
        var anteriores=pagos.findByOperacionIdOrderByIdAsc(request.operacionId());
        if(!anteriores.isEmpty()) {
            if(anteriores.stream().anyMatch(p->!huella.equals(p.getHuellaSolicitud())
                    || p.getPedido().getAtencion()==null || !atencionId.equals(p.getPedido().getAtencion().getId())))
                throw new ConflictException("La clave de operacion ya fue utilizada con otros datos.");
            return respuesta(request.operacionId(),atencionId,anteriores);
        }
        if(!efectivo) {
            pagos.bloquearClave(36,request.metodoPago()+"|"+referencia);
            if(pagos.existsReferenciaSalon(request.metodoPago(),referencia))
                throw new ConflictException("La referencia de este pago de salon ya fue registrada. No vuelva a cobrar.");
        }
        // Orden compartido con MOZO, cocina y cierre: MESA -> ATENCION -> PEDIDOS por ID.
        var atencion=atenciones.bloquear(atencionId);
        if(atencion.getEstado()!=EstadoAtencion.CUENTA_SOLICITADA)
            throw new ConflictException("Primero debe solicitarse la cuenta de la atencion.");
        var comandas=pedidos.findByAtencionForUpdate(atencionId);
        var cuenta=atenciones.consultar(atencionId);
        if(monto.compareTo(cuenta.saldoPendiente())>0)
            throw new ConflictException("El cobro supera el saldo actualizado de la atencion.");
        var cajero=usuarios.findWithRolById(actor.getId()).orElseThrow(()->new ResourceNotFoundException("Cajero no encontrado."));
        if(!Boolean.TRUE.equals(cajero.getActivo()) || cajero.getRol().getNombre()!=NombreRol.CAJERO)
            throw new AccessDeniedException("Seleccione una sesion de cajero activo.");
        Map<Long,BigDecimal> saldos=new HashMap<>();
        cuenta.pedidos().forEach(p->saldos.put(p.id(),p.saldo()));
        BigDecimal restante=monto, vuelto=recibido.subtract(monto);
        List<Pago> lineas=new ArrayList<>();
        for(Pedido pedido:comandas) {
            if(restante.signum()==0) break;
            if(pedido.getTipoPedido()!=TipoPedido.SALON) throw new ConflictException("La atencion contiene un pedido ajeno a salon.");
            BigDecimal saldo=saldos.getOrDefault(pedido.getId(),BigDecimal.ZERO);
            if(pedido.getEstado()==EstadoPedido.CANCELADO || saldo.signum()<=0) continue;
            BigDecimal abono=saldo.min(restante);
            Pago pago=new Pago();pago.setPedido(pedido);pago.setCajeroUsuario(cajero);
            pago.setMetodoPago(request.metodoPago());pago.setEstado(EstadoPago.COMPLETADO);
            pago.setMonto(abono);pago.setMontoRecibido(abono);pago.setVuelto(BigDecimal.ZERO.setScale(2));
            // El excedente de efectivo se registra una sola vez, nunca por cada comanda.
            if(lineas.isEmpty()) {pago.setMontoRecibido(abono.add(vuelto));pago.setVuelto(vuelto);}
            pago.setReferenciaTransaccion(referencia);pago.setOperacionId(request.operacionId());pago.setHuellaSolicitud(huella);
            lineas.add(pago);restante=restante.subtract(abono);
        }
        if(restante.signum()!=0 || lineas.isEmpty()) throw new ConflictException("No hay saldo pendiente que corresponda a este cobro.");
        pagos.saveAllAndFlush(lineas);
        return respuesta(request.operacionId(),atencionId,lineas);
    }

    private CobroSalonResponse respuesta(UUID operacion,Long atencion,List<Pago> lineas) {
        return new CobroSalonResponse(operacion,atencion,lineas.getFirst().getMetodoPago(),
                sumar(lineas,Pago::getMonto),sumar(lineas,Pago::getMontoRecibido),sumar(lineas,Pago::getVuelto),
                lineas.stream().map(mapper::toPagoResponse).toList(),atenciones.consultar(atencion));
    }
    private BigDecimal sumar(List<Pago> lineas,java.util.function.Function<Pago,BigDecimal> campo) {
        return lineas.stream().map(campo).reduce(BigDecimal.ZERO.setScale(2),BigDecimal::add);
    }
    private BigDecimal importe(BigDecimal valor) {
        if(valor==null) throw new BusinessRuleException("Indique el importe y el efectivo recibido cuando corresponda.");
        try {
            BigDecimal resultado=valor.setScale(2,RoundingMode.UNNECESSARY);
            if(resultado.abs().compareTo(new BigDecimal("99999999.99"))>0) throw new BusinessRuleException("Importe fuera del rango permitido.");
            return resultado;
        } catch(ArithmeticException e) {throw new BusinessRuleException("Los importes admiten hasta dos decimales.");}
    }
    private String huella(String contenido) {
        try {return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(contenido.getBytes(StandardCharsets.UTF_8)));}
        catch(NoSuchAlgorithmException e) {throw new IllegalStateException("SHA-256 no disponible",e);}
    }
}
