package com.polleria;

import com.polleria.dto.request.*;
import com.polleria.enums.*;
import com.polleria.exception.ConflictException;
import com.polleria.mapper.MesaReservaMapper;
import com.polleria.model.*;
import com.polleria.repository.*;
import com.polleria.security.*;
import com.polleria.service.*;
import org.junit.jupiter.api.*;
import org.springframework.security.access.AccessDeniedException;
import java.math.BigDecimal;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AtencionMesaServiceTest {
    AtencionMesaRepository atenciones;
    MesaRepository mesas;
    PedidoRepository pedidos;
    PagoRepository pagos;
    ReservaRepository reservas;
    UsuarioRepository usuarios;
    SecurityUtils seguridad;
    AtencionMesaService servicio;
    Mesa mesa;
    Usuario mozo;
    AtencionMesa atencion;
    @BeforeEach void preparar() {
        atenciones=mock(AtencionMesaRepository.class); mesas=mock(MesaRepository.class);
        pedidos=mock(PedidoRepository.class); pagos=mock(PagoRepository.class);
        reservas=mock(ReservaRepository.class); usuarios=mock(UsuarioRepository.class); seguridad=mock(SecurityUtils.class);
        servicio=new AtencionMesaService(atenciones,mesas,pedidos,pagos,reservas,usuarios,seguridad);
        mesa=new Mesa(); mesa.setId(1L); mesa.setNumero("M1"); mesa.setActiva(true); mesa.setEstado(EstadoMesa.OCUPADA);
        mozo=usuario(10L,NombreRol.MOZO);
        atencion=new AtencionMesa(); atencion.setId(20L); atencion.setMesa(mesa); atencion.setMozo(mozo);
        when(seguridad.obtenerUsuarioActualOpcional()).thenReturn(Optional.of(new CustomUserDetails(mozo)));
        when(atenciones.findMesaId(20L)).thenReturn(Optional.of(1L));
        when(mesas.findByIdForUpdate(1L)).thenReturn(Optional.of(mesa));
        when(atenciones.findForUpdate(20L)).thenReturn(Optional.of(atencion));
        when(usuarios.findWithRolById(10L)).thenReturn(Optional.of(mozo));
        when(atenciones.save(any())).thenAnswer(i -> i.getArgument(0));
        when(atenciones.saveAndFlush(any())).thenAnswer(i -> { AtencionMesa a=i.getArgument(0); if(a.getId()==null)a.setId(20L); return a; });
    }
    static Usuario usuario(Long id,NombreRol nombre) {
        Rol rol=new Rol(); rol.setNombre(nombre);
        Usuario u=new Usuario(); u.setId(id);u.setRol(rol);u.setActivo(true);return u;
    }
    Pedido pedido(long id,String total,EstadoPedido estado) {
        Pedido p=new Pedido();p.setId(id);p.setNumeroPedido("P"+id);p.setMesa(mesa);p.setMozo(mozo);
        p.setAtencion(atencion);p.setTipoPedido(TipoPedido.SALON);p.setTotal(new BigDecimal(total));p.setEstado(estado);return p;
    }
    Pago pago(long id,String monto) { Pago p=new Pago();p.setId(id);p.setMonto(new BigDecimal(monto));p.setEstado(EstadoPago.COMPLETADO);return p; }
    @Test void consumoIncluyeEntregadosYAbonosSinDuplicar() {
        Pedido a=pedido(1,"80.10",EstadoPedido.ENTREGADO), b=pedido(2,"20.20",EstadoPedido.PENDIENTE), c=pedido(3,"99.99",EstadoPedido.CANCELADO);
        when(pedidos.findByAtencionIdOrderByIdAsc(20L)).thenReturn(List.of(a,b,c));
        Pago abono=pago(1,"30.10");when(pagos.findByPedidoIdAndEstado(1L,EstadoPago.COMPLETADO)).thenReturn(List.of(abono,abono));
        var cuenta=servicio.consultar(20L);
        assertEquals(new BigDecimal("100.30"),cuenta.consumo()); assertEquals(new BigDecimal("30.10"),cuenta.pagosCompletados());
        assertEquals(new BigDecimal("70.20"),cuenta.saldoPendiente());assertEquals(3,cuenta.pedidos().size());
        assertEquals(EstadoPedido.ENTREGADO,a.getEstado()); assertEquals(EstadoPedido.PENDIENTE,b.getEstado());
    }
    @Test void rechazaCancelarConPagosCompletados() {
        when(pedidos.findByAtencionIdOrderByIdAsc(20L)).thenReturn(List.of(pedido(1,"10",EstadoPedido.CANCELADO)));
        when(pagos.findByPedidoIdAndEstado(1L,EstadoPago.COMPLETADO)).thenReturn(List.of(pago(1,"10")));
        assertThrows(ConflictException.class,()->servicio.consultar(20L));
    }
    @Test void rechazaSobrepagoSinOcultarSaldo() {
        when(pedidos.findByAtencionIdOrderByIdAsc(20L)).thenReturn(List.of(pedido(1,"10",EstadoPedido.ENTREGADO)));
        when(pagos.findByPedidoIdAndEstado(1L,EstadoPago.COMPLETADO)).thenReturn(List.of(pago(1,"11")));
        assertThrows(ConflictException.class,()->servicio.consultar(20L));
    }
    @Test void noMezclaMesaAjena() { assertThrows(ConflictException.class,()->servicio.validarNuevoPedido(20L,2L,null)); }
    @Test void adicionalesExigenAtencionExplicita() { assertThrows(ConflictException.class,()->servicio.validarNuevoPedido(null,1L,null)); }
    @Test void solicitudBloqueaAdicionalesHastaReabrir() {
        servicio.solicitarCuenta(20L); assertEquals(EstadoAtencion.CUENTA_SOLICITADA,atencion.getEstado());
        assertThrows(ConflictException.class,()->servicio.validarNuevoPedido(20L,1L,null));
        servicio.reabrir(20L,"Solicitan bebidas"); assertSame(atencion,servicio.validarNuevoPedido(20L,1L,null));
        assertEquals("Solicitan bebidas",atencion.getMotivoReapertura());assertNotNull(atencion.getReabiertaEn());
    }
    @Test void reaperturaExigeMotivo() {atencion.setEstado(EstadoAtencion.CUENTA_SOLICITADA);assertThrows(ConflictException.class,()->servicio.reabrir(20L," "));}
    @Test void noPuedeOperarOtroMozo() {
        when(seguridad.obtenerUsuarioActualOpcional()).thenReturn(Optional.of(new CustomUserDetails(usuario(11L,NombreRol.MOZO))));
        assertThrows(AccessDeniedException.class,()->servicio.consultar(20L));
    }
    @Test void cocinaNoAbreAtenciones() {
        when(seguridad.obtenerUsuarioActualOpcional()).thenReturn(Optional.of(new CustomUserDetails(usuario(11L,NombreRol.COCINERO))));
        assertThrows(AccessDeniedException.class,()->servicio.abrir(new AbrirAtencionRequest(1L,null,null)));
    }
    @Test void noAbreMesaOcupadaLegada() {assertThrows(ConflictException.class,()->servicio.abrir(new AbrirAtencionRequest(1L,null,null)));}
    @Test void noAbreSegundaAtencion() {
        when(atenciones.existsByMesaIdAndEstadoIn(eq(1L),any())).thenReturn(true);
        assertThrows(ConflictException.class,()->servicio.abrir(new AbrirAtencionRequest(1L,null,null)));
    }
    @Test void aperturaSinReservaOcupaMesaSinCambiarPedidosAnteriores() {
        mesa.setEstado(EstadoMesa.DISPONIBLE);
        assertEquals(20L,servicio.abrir(new AbrirAtencionRequest(1L,null,null)).id());
        assertEquals(EstadoMesa.OCUPADA,mesa.getEstado());verify(pedidos,never()).save(any());
    }
    @Test void mesaLibreConPedidoHistoricoImpagoNoAdmiteNuevaVisita() {
        mesa.setEstado(EstadoMesa.DISPONIBLE);when(pedidos.existsSalonLegadoPendiente(1L)).thenReturn(true);
        assertThrows(ConflictException.class,()->servicio.abrir(new AbrirAtencionRequest(1L,null,null)));
    }
    @Test void proteccionManualIncluyeAdminYDesactivacion() {
        when(atenciones.existsByMesaIdAndEstadoIn(eq(1L),any())).thenReturn(true);
        MesaService mesasServicio=new MesaService(mesas,pedidos,mock(MesaReservaMapper.class));mesasServicio.configurarAtenciones(servicio);
        assertThrows(ConflictException.class,()->mesasServicio.cambiarEstado(1L,EstadoMesa.DISPONIBLE));
    }
    @Test void cierreRechazaDeuda() {
        atencion.setEstado(EstadoAtencion.CUENTA_SOLICITADA);
        when(pedidos.findByAtencionIdOrderByIdAsc(20L)).thenReturn(List.of(pedido(1,"10",EstadoPedido.ENTREGADO)));
        assertThrows(ConflictException.class,()->servicio.prepararCierre(20L));
    }
    @Test void cierreRechazaComandaPagadaPendienteDeServicio() {
        atencion.setEstado(EstadoAtencion.CUENTA_SOLICITADA);
        when(pedidos.findByAtencionIdOrderByIdAsc(20L)).thenReturn(List.of(pedido(1,"10",EstadoPedido.LISTO)));
        when(pagos.findByPedidoIdAndEstado(1L,EstadoPago.COMPLETADO)).thenReturn(List.of(pago(1,"10")));
        assertThrows(ConflictException.class,()->servicio.prepararCierre(20L));
    }
    @Test void cierreTransaccionalPreparadoLiberaSoloAlFinalizar() {
        atencion.setEstado(EstadoAtencion.CUENTA_SOLICITADA);
        when(pedidos.findByAtencionIdOrderByIdAsc(20L)).thenReturn(List.of(pedido(1,"10",EstadoPedido.ENTREGADO)));
        when(pagos.findByPedidoIdAndEstado(1L,EstadoPago.COMPLETADO)).thenReturn(List.of(pago(1,"10")));
        servicio.prepararCierre(20L);assertEquals(EstadoMesa.OCUPADA,mesa.getEstado());
        Usuario cajero=usuario(30L,NombreRol.CAJERO);
        when(seguridad.obtenerUsuarioActualOpcional()).thenReturn(Optional.of(new CustomUserDetails(cajero)));
        when(usuarios.findWithRolById(30L)).thenReturn(Optional.of(cajero));
        servicio.cerrar(20L); assertEquals(EstadoAtencion.CERRADA,atencion.getEstado());assertEquals(EstadoMesa.DISPONIBLE,mesa.getEstado());
        assertNotNull(atencion.getFinalizadaEn());
    }
    @Test void cancelarAtencionVaciaLiberaMesa() {servicio.cancelar(20L);assertEquals(EstadoAtencion.CANCELADA,atencion.getEstado());assertEquals(EstadoMesa.DISPONIBLE,mesa.getEstado());}
    @Test void noCancelaAtencionConComandasEntregadas() {
        when(pedidos.findByAtencionIdOrderByIdAsc(20L)).thenReturn(List.of(pedido(1,"0",EstadoPedido.ENTREGADO)));
        assertThrows(ConflictException.class,()->servicio.cancelar(20L));
    }
    @Test void finalizadaNoSeReabreNiAceptaPedidos() {
        atencion.setEstado(EstadoAtencion.CERRADA);
        assertThrows(ConflictException.class,()->servicio.reabrir(20L,"Más platos"));
        assertThrows(ConflictException.class,()->servicio.validarNuevoPedido(20L,1L,null));
    }
    @Test void bloqueoMantieneOrdenMesaAntesDeAtencion() {
        servicio.validarNuevoPedido(20L,1L,null);
        var orden=inOrder(mesas,atenciones);orden.verify(mesas).findByIdForUpdate(1L);orden.verify(atenciones).findForUpdate(20L);
    }
}
