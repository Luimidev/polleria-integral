package com.polleria;

import com.polleria.dto.request.*;
import com.polleria.dto.response.*;
import com.polleria.enums.*;
import com.polleria.exception.*;
import com.polleria.repository.UsuarioRepository;
import com.polleria.security.CustomUserDetails;
import com.polleria.service.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.nio.file.*;
import java.sql.*;
import java.util.*;
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@EnabledIfEnvironmentVariable(named="TEST_PG_URL",matches="jdbc:postgresql://(127\\.0\\.0\\.1|localhost):55432/polleria_test")
class CobroSalonPostgresTest {
    static final String SCHEMA="cobro35_"+UUID.randomUUID().toString().replace("-","");
    @DynamicPropertySource static void configurar(DynamicPropertyRegistry r) throws Exception {
        String url=System.getenv("TEST_PG_URL");
        try(Connection c=DriverManager.getConnection(url,"polleria_test","");Statement s=c.createStatement()) {
            try(ResultSet rs=s.executeQuery("select current_database(),inet_server_port()")) {
                rs.next();assertEquals("polleria_test",rs.getString(1));assertEquals(55432,rs.getInt(2));
            }
            s.execute("create schema "+SCHEMA);s.execute("set search_path to "+SCHEMA);
            for(String file:List.of("src/main/resources/db/migration/V1__crear_esquema_inicial.sql","scripts/etapa-3.2-esquema.sql","scripts/etapa-3.5-rol-cajero.sql","scripts/etapa-3.5-cobro-salon.sql","scripts/etapa-3.5-cobro-salon.sql"))
                s.execute(Files.readString(Path.of(file)));
            s.execute("insert into roles(nombre,descripcion) values ('MOZO','Mozo'),('CLIENTE','Cliente')");
        }
        r.add("spring.datasource.url",()->url+"?currentSchema="+SCHEMA);r.add("spring.datasource.username",()->"polleria_test");r.add("spring.datasource.password",()->"");
        r.add("spring.jpa.hibernate.ddl-auto",()->"validate");r.add("spring.sql.init.mode",()->"never");
    }
    @Autowired JdbcTemplate jdbc;
    @Autowired CajaSalonService caja;
    @Autowired AtencionMesaService atenciones;
    @Autowired PedidoService pedidos;
    @Autowired PagoService pagos;
    @Autowired UsuarioRepository usuarios;
    @Autowired MockMvc mvc;
    long cajero,mozo,cliente,mesa,atencion,p1,p2,cancelado,producto,pagoAnterior;
    @BeforeEach void datos() {
        cajero=usuario("CAJERO");mozo=usuario("MOZO");cliente=usuario("CLIENTE");
        mesa=jdbc.queryForObject("insert into mesas(numero,capacidad,estado) values (?,4,'OCUPADA') returning id",Long.class,"M"+UUID.randomUUID().toString().substring(0,8));
        atencion=jdbc.queryForObject("insert into atenciones_mesa(mesa_id,mozo_id,estado,abierta_en) values (?,?,'ABIERTA',now()) returning id",Long.class,mesa,mozo);
        p1=pedido("ENTREGADO",70);p2=pedido("ENTREGADO",30);cancelado=pedido("CANCELADO",40);
        pagoAnterior=jdbc.queryForObject("insert into pagos(pedido_id,metodo_pago,estado,monto,monto_recibido) values (?,'EFECTIVO','COMPLETADO',20,20) returning id",Long.class,p1);
        jdbc.update("update atenciones_mesa set estado='CUENTA_SOLICITADA',cuenta_solicitada_en=now() where id=?",atencion);
        long categoria=jdbc.queryForObject("insert into categorias(nombre) values (?) returning id",Long.class,"Cat"+UUID.randomUUID());
        producto=jdbc.queryForObject("insert into productos(categoria_id,codigo,nombre,precio,stock_diario) values (?,?,'Producto prueba',10,200) returning id",Long.class,categoria,"P"+UUID.randomUUID().toString().substring(0,8));
        autenticar(cajero);
    }
    long usuario(String rol) {return jdbc.queryForObject("insert into usuarios(rol_id,nombres,apellidos,email,telefono,password_hash) select id,?,'Prueba',?,'999999999','hash' from roles where nombre=? returning id",Long.class,rol,UUID.randomUUID()+"@test.local",rol);}
    long pedido(String estado,int importe) {return jdbc.queryForObject("insert into pedidos(numero_pedido,tipo_pedido,estado,mesa_id,mozo_id,subtotal,total,atencion_id) values (?,'SALON',?,?,?,?,?,?) returning id",Long.class,"PED"+UUID.randomUUID().toString().substring(0,12),estado,mesa,mozo,importe,importe,atencion);}
    CustomUserDetails principal(long id) {return new CustomUserDetails(usuarios.findWithRolById(id).orElseThrow());}
    void autenticar(long id) {var p=principal(id);SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(p,"",p.getAuthorities()));}
    @AfterEach void limpiar() {SecurityContextHolder.clearContext();}
    CobroSalonRequest efectivo(UUID id,String monto,String recibido) {return new CobroSalonRequest(id,MetodoPago.EFECTIVO,new BigDecimal(monto),new BigDecimal(recibido),null,true);}
    long contar() {return jdbc.queryForObject("select count(*) from pagos pg join pedidos p on p.id=pg.pedido_id where p.atencion_id=?",Long.class,atencion);}
    void ocupada() {assertEquals("OCUPADA",jdbc.queryForObject("select estado from mesas where id=?",String.class,mesa));}
    void stockIntacto() {assertEquals(200,jdbc.queryForObject("select stock_diario from productos where id=?",Integer.class,producto));}

    @Test void efectivoDistribuidoVueltoUnicoReintentoYCierre() {
        var request=efectivo(UUID.randomUUID(),"80","100");var res=caja.cobrar(atencion,request);
        assertEquals(new BigDecimal("80.00"),res.monto());assertEquals(new BigDecimal("100.00"),res.montoRecibido());assertEquals(new BigDecimal("20.00"),res.vuelto());
        assertEquals(List.of(p1,p2),res.pagos().stream().map(PagoResponse::pedidoId).toList());
        assertEquals(new BigDecimal("50.00"),res.pagos().getFirst().monto());assertEquals(new BigDecimal("30.00"),res.pagos().getLast().monto());
        assertEquals(1,res.pagos().stream().filter(p->p.vuelto().signum()>0).count());
        assertEquals(0,res.cuenta().saldoPendiente().signum());assertEquals(3,contar());ocupada();stockIntacto();
        var repeat=caja.cobrar(atencion,request);assertEquals(res.pagos().stream().map(PagoResponse::id).toList(),repeat.pagos().stream().map(PagoResponse::id).toList());assertEquals(3,contar());
        var cerrada=atenciones.cerrar(atencion);assertEquals(EstadoAtencion.CERRADA,cerrada.estado());assertEquals("DISPONIBLE",jdbc.queryForObject("select estado from mesas where id=?",String.class,mesa));
        var fechaGuardada=jdbc.queryForObject("select finalizada_en from atenciones_mesa where id=?",java.time.OffsetDateTime.class,atencion);
        atenciones.cerrar(atencion);
        assertEquals(fechaGuardada,jdbc.queryForObject("select finalizada_en from atenciones_mesa where id=?",java.time.OffsetDateTime.class,atencion));
        assertEquals(EstadoAtencion.CERRADA,caja.cobrar(atencion,request).cuenta().estado());assertEquals(3,contar());
        assertEquals(new BigDecimal("20.00"),jdbc.queryForObject("select monto from pagos where id=?",BigDecimal.class,pagoAnterior));
    }
    @ParameterizedTest @EnumSource(value=MetodoPago.class,names={"TARJETA","YAPE_PLIN","TRANSFERENCIA"})
    void metodosExternosConfirmadosSinIntegracion(MetodoPago metodo) {
        String ref="EXT-"+UUID.randomUUID();var res=caja.cobrar(atencion,new CobroSalonRequest(UUID.randomUUID(),metodo,new BigDecimal("80"),null,ref,true));
        assertEquals(new BigDecimal("80.00"),res.montoRecibido());assertEquals(0,res.vuelto().signum());assertEquals(2,res.pagos().size());
        assertTrue(res.pagos().stream().allMatch(p->p.estado()==EstadoPago.COMPLETADO && p.cajeroUsuarioId()==cajero));stockIntacto();
    }
    @Test void parcialNoDuplicaYNoPermiteCambiarClaveNiReferencia() {
        UUID op=UUID.randomUUID();String ref="POS-"+UUID.randomUUID();
        var request=new CobroSalonRequest(op,MetodoPago.TARJETA,new BigDecimal("30"),null,ref,true);
        assertEquals(new BigDecimal("50.00"),caja.cobrar(atencion,request).cuenta().saldoPendiente());
        caja.cobrar(atencion,request);assertEquals(2,contar());
        assertThrows(ConflictException.class,()->caja.cobrar(atencion,new CobroSalonRequest(op,MetodoPago.TARJETA,new BigDecimal("20"),null,ref,true)));
        assertThrows(ConflictException.class,()->caja.cobrar(atencion,new CobroSalonRequest(UUID.randomUUID(),MetodoPago.TARJETA,new BigDecimal("30"),null,"  "+ref.toLowerCase()+"  ",true)));
        assertThrows(ConflictException.class,()->atenciones.cerrar(atencion));ocupada();assertEquals(2,contar());
    }
    @Test void confirmacionImportesYCuentaSolicitadaSonObligatorios() {
        assertThrows(BusinessRuleException.class,()->caja.cobrar(atencion,new CobroSalonRequest(UUID.randomUUID(),MetodoPago.EFECTIVO,new BigDecimal("80"),new BigDecimal("100"),null,false)));
        assertThrows(BusinessRuleException.class,()->caja.cobrar(atencion,efectivo(UUID.randomUUID(),"80","79")));
        assertThrows(ConflictException.class,()->caja.cobrar(atencion,efectivo(UUID.randomUUID(),"81","100")));
        assertThrows(BusinessRuleException.class,()->caja.cobrar(atencion,new CobroSalonRequest(UUID.randomUUID(),MetodoPago.TARJETA,new BigDecimal("80"),null," ",true)));
        jdbc.update("update atenciones_mesa set estado='ABIERTA' where id=?",atencion);
        assertThrows(ConflictException.class,()->caja.cobrar(atencion,efectivo(UUID.randomUUID(),"80","100")));assertEquals(1,contar());ocupada();
    }
    @Test void saldoCeroNoLiberaMesaConPedidosPendientes() {
        jdbc.update("update pedidos set estado='PENDIENTE' where id=?",p1);
        caja.cobrar(atencion,efectivo(UUID.randomUUID(),"80","80"));
        assertThrows(ConflictException.class,()->atenciones.cerrar(atencion));ocupada();
        jdbc.update("update pedidos set estado='ENTREGADO' where id=?",p1);
        assertEquals(EstadoAtencion.CERRADA,atenciones.cerrar(atencion).estado());stockIntacto();
    }
    @Test @Timeout(30) void simultaneosMismaClaveDevuelvenElMismoCobro() throws Exception {
        var request=efectivo(UUID.randomUUID(),"80","100");var results=carrera(request,request);
        assertTrue(results.stream().allMatch(r->r instanceof CobroSalonResponse));
        assertEquals(((CobroSalonResponse)results.getFirst()).pagos().getFirst().id(),((CobroSalonResponse)results.getLast()).pagos().getFirst().id());assertEquals(3,contar());stockIntacto();
    }
    @Test @Timeout(30) void simultaneosDistintasClavesSoloUnoPuedeCobrarElSaldo() throws Exception {
        var results=carrera(efectivo(UUID.randomUUID(),"80","80"),efectivo(UUID.randomUUID(),"80","80"));
        assertEquals(1,results.stream().filter(r->r instanceof CobroSalonResponse).count());assertEquals(1,results.stream().filter(r->r instanceof ConflictException).count());assertEquals(3,contar());ocupada();
    }
    @Test @Timeout(30) void referenciaExternaSimultaneaNoDuplicaUnAbonoParcial() throws Exception {
        String referencia="POS-"+UUID.randomUUID();
        var results=carrera(new CobroSalonRequest(UUID.randomUUID(),MetodoPago.TARJETA,new BigDecimal("30"),null,referencia,true),
                new CobroSalonRequest(UUID.randomUUID(),MetodoPago.TARJETA,new BigDecimal("30"),null,referencia,true));
        assertEquals(1,results.stream().filter(r->r instanceof CobroSalonResponse).count());
        assertEquals(1,results.stream().filter(r->r instanceof ConflictException).count());
        assertEquals(2,contar());assertEquals(new BigDecimal("50.00"),atenciones.consultar(atencion).saldoPendiente());
    }
    List<Object> carrera(CobroSalonRequest first,CobroSalonRequest second) throws Exception {
        var barrier=new CyclicBarrier(2);var pool=Executors.newFixedThreadPool(2);
        try {
            List<Future<Object>> futures=new ArrayList<>();
            for(var request:List.of(first,second)) futures.add(pool.submit(()->{autenticar(cajero);try{barrier.await(10,TimeUnit.SECONDS);return caja.cobrar(atencion,request);}catch(ConflictException e){return e;}finally{SecurityContextHolder.clearContext();}}));
            return List.of(futures.getFirst().get(20,TimeUnit.SECONDS),futures.getLast().get(20,TimeUnit.SECONDS));
        } finally {pool.shutdownNow();}
    }
    @Test void falloEnSegundaComandaRevierteTodoElCobro() {
        String function="fallo_pago_"+p2,trigger="trg_fallo_pago_"+p2;
        jdbc.execute("create function "+function+"() returns trigger language plpgsql as $$ begin if new.pedido_id="+p2+" and new.operacion_id is not null then raise exception 'fallo focalizado'; end if; return new; end $$");
        jdbc.execute("create trigger "+trigger+" before insert on pagos for each row execute function "+function+"()");
        try {assertThrows(RuntimeException.class,()->caja.cobrar(atencion,efectivo(UUID.randomUUID(),"80","100")));assertEquals(1,contar());assertEquals(new BigDecimal("80.00"),atenciones.consultar(atencion).saldoPendiente());ocupada();stockIntacto();}
        finally {jdbc.execute("drop trigger "+trigger+" on pagos");jdbc.execute("drop function "+function+"()");}
    }
    @Test void exclusivosDeCajeroYAntiguoEndpointSalonBloqueado() throws Exception {
        var request=efectivo(UUID.randomUUID(),"80","100");
        autenticar(mozo);assertThrows(AccessDeniedException.class,()->caja.cobrar(atencion,request));assertThrows(AccessDeniedException.class,()->atenciones.cerrar(atencion));
        assertThrows(AccessDeniedException.class,()->pagos.registrarPago(new PagoRequest(p1,MetodoPago.EFECTIVO,new BigDecimal("10"),null,null)));
        mvc.perform(post("/api/atenciones/"+atencion+"/cobros").with(user(principal(cajero))).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"operacionId\":\""+request.operacionId()+"\",\"metodoPago\":\"EFECTIVO\",\"monto\":80,\"montoRecibido\":100,\"confirmado\":true}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.datos.vuelto").value(20));
        mvc.perform(post("/api/atenciones/"+atencion+"/cerrar").with(user(principal(mozo))).with(csrf())).andExpect(status().isForbidden());
    }
    @Test void deliveryYRecojoMantienenPagosOnlineYContratoAnterior() {
        autenticar(cliente);
        for(TipoPedido tipo:List.of(TipoPedido.DELIVERY,TipoPedido.RECOJO_TIENDA)) {
            var p=pedidos.crear(new PedidoRequest(tipo,null,"Cliente",null,null,null,null,null,tipo==TipoPedido.DELIVERY?"Av. Prueba 123":null,null,"999999999",List.of(new DetallePedidoRequest(producto,null,1,null))));
            assertNull(p.atencionId());var pago=pagos.registrarPago(new PagoRequest(p.id(),MetodoPago.YAPE_PLIN,p.total(),null,"ONLINE-"+UUID.randomUUID()));
            assertEquals(EstadoPago.COMPLETADO,pago.estado());assertEquals(p.total(),pago.monto());
            assertNull(jdbc.queryForObject("select operacion_id from pagos where id=?",UUID.class,pago.id()));
        }
        assertEquals(1,contar());assertEquals(198,jdbc.queryForObject("select stock_diario from productos where id=?",Integer.class,producto));
    }
}
