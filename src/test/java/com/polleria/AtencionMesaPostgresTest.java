package com.polleria;

import com.polleria.dto.request.*;
import com.polleria.enums.*;
import com.polleria.exception.ConflictException;
import com.polleria.model.*;
import com.polleria.repository.UsuarioRepository;
import com.polleria.security.CustomUserDetails;
import com.polleria.service.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import java.math.BigDecimal;
import java.nio.file.*;
import java.sql.*;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@EnabledIfEnvironmentVariable(named="TEST_PG_URL", matches="jdbc:postgresql://(127\\.0\\.0\\.1|localhost):55432/polleria_test")
class AtencionMesaPostgresTest {
    static final String ESQUEMA="atencion_test_"+UUID.randomUUID().toString().replace("-","");
    @DynamicPropertySource static void propiedades(DynamicPropertyRegistry r) throws Exception {
        String url=System.getenv("TEST_PG_URL");
        try(Connection c=DriverManager.getConnection(url,"polleria_test",""); Statement s=c.createStatement()) {
            try(ResultSet rs=s.executeQuery("select current_database(),inet_server_port()")) {
                rs.next();if(!rs.getString(1).equals("polleria_test")||rs.getInt(2)!=55432)throw new IllegalStateException("Base de pruebas no aislada");
            }
            s.execute("create schema "+ESQUEMA);s.execute("set search_path to "+ESQUEMA);
            s.execute(Files.readString(Path.of("src/main/resources/db/migration/V1__crear_esquema_inicial.sql")));
            s.execute(Files.readString(Path.of("scripts/etapa-3.2-esquema.sql")));
            s.execute(Files.readString(Path.of("scripts/etapa-3.5-rol-cajero.sql")));
            s.execute(Files.readString(Path.of("scripts/etapa-3.5-cobro-salon.sql")));
        }
        r.add("spring.datasource.url",()->url+"?currentSchema="+ESQUEMA);
        r.add("spring.datasource.username",()->"polleria_test");r.add("spring.datasource.password",()->"");
        r.add("spring.jpa.hibernate.ddl-auto",()->"validate");r.add("spring.sql.init.mode",()->"never");
    }
    @Autowired JdbcTemplate jdbc;
    @Autowired AtencionMesaService atenciones;
    @Autowired PedidoService pedidos;
    @Autowired PagoService pagos;
    @Autowired CajaSalonService caja;
    @Autowired MesaService mesas;
    @Autowired UsuarioRepository usuarios;
    long mesaId,usuarioId,productoId;
    @BeforeEach void datos() {
        String suf=UUID.randomUUID().toString().substring(0,8);
        Long rol=jdbc.queryForObject("insert into roles(nombre,descripcion) values ('MOZO','Mozo') on conflict(nombre) do update set descripcion=excluded.descripcion returning id",Long.class);
        usuarioId=jdbc.queryForObject("insert into usuarios(rol_id,nombres,apellidos,email,telefono,password_hash) values (?,'Mozo','Prueba',?,'999999999','hash') returning id",Long.class,rol,suf+"@test.local");
        mesaId=jdbc.queryForObject("insert into mesas(numero,capacidad,ubicacion,estado,activa) values (?,4,'PRIMER_PISO','DISPONIBLE',true) returning id",Long.class,"M"+suf);
        Long cat=jdbc.queryForObject("insert into categorias(nombre) values (?) returning id",Long.class,"C"+suf);
        productoId=jdbc.queryForObject("insert into productos(categoria_id,codigo,nombre,precio,stock_diario) values (?,?,'Pollo',10.10,100) returning id",Long.class,cat,"P"+suf);
        autenticar(false);
    }
    @AfterEach void limpiarSesion() { SecurityContextHolder.clearContext(); }
    void autenticar(boolean cierre) {
        var u=new CustomUserDetails(usuarios.findWithRolById(usuarioId).orElseThrow());
        var authorities=new ArrayList<org.springframework.security.core.GrantedAuthority>(u.getAuthorities());if(cierre)authorities.add(new SimpleGrantedAuthority("CIERRE_ATENCION"));
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(u,"",authorities));
    }
    long abrir() {return atenciones.abrir(new AbrirAtencionRequest(mesaId,null,null)).id();}
    com.polleria.dto.response.PedidoResponse pedir(long atencion) {
        return pedidos.crear(new PedidoRequest(TipoPedido.SALON,null,null,mesaId,null,null,null,"Sin ají",null,null,null,List.of(new DetallePedidoRequest(productoId,null,1,"Pecho")),atencion));
    }
    void cocina(long pedido) {
        // Simular actor cocina real, manteniendo al mozo responsable de la atención.
        var u=usuarios.findWithRolById(usuarioId).orElseThrow();var rol=new Rol();rol.setNombre(NombreRol.COCINERO);u.setRol(rol);
        var principal=new CustomUserDetails(u);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(principal,"",principal.getAuthorities()));
        pedidos.cambiarEstado(pedido,new CambioEstadoPedidoRequest(EstadoPedido.CONFIRMADO,"Recibido"));
        pedidos.cambiarEstado(pedido,new CambioEstadoPedidoRequest(EstadoPedido.EN_PREPARACION,"Preparando"));
        pedidos.cambiarEstado(pedido,new CambioEstadoPedidoRequest(EstadoPedido.LISTO,"Listo"));
        autenticar(false);
    }
    @Test void multiplesComandasEntregaPagoYCierreSinMezclarVisitas() {
        long a=abrir();var p1=pedir(a);var p2=pedir(a);
        assertNotEquals(p1.id(),p2.id());assertEquals(a,p1.atencionId());
        cocina(p1.id());pedidos.cambiarEstado(p1.id(),new CambioEstadoPedidoRequest(EstadoPedido.ENTREGADO,"Entregado"));
        pedidos.cambiarEstado(p2.id(),new CambioEstadoPedidoRequest(EstadoPedido.CANCELADO,"No solicitado"));
        assertEquals("OCUPADA",jdbc.queryForObject("select estado from mesas where id=?",String.class,mesaId));
        var cuenta=atenciones.consultar(a);assertEquals(new BigDecimal("10.10"),cuenta.consumo());
        atenciones.solicitarCuenta(a);assertThrows(ConflictException.class,()->pedir(a));
        atenciones.reabrir(a,"Nuevo consumo");assertEquals(EstadoPedido.ENTREGADO,pedidos.obtenerPorId(p1.id()).estado());
        Long cajero=jdbc.queryForObject("insert into usuarios(rol_id,nombres,apellidos,email,telefono,password_hash) select id,'Cajero','Prueba',?,'999999999','hash' from roles where nombre='CAJERO' returning id",Long.class,UUID.randomUUID()+"@test.local");
        var actorCaja=new CustomUserDetails(usuarios.findWithRolById(cajero).orElseThrow());
        atenciones.solicitarCuenta(a);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(actorCaja,"",actorCaja.getAuthorities()));
        caja.cobrar(a,new CobroSalonRequest(UUID.randomUUID(),MetodoPago.EFECTIVO,new BigDecimal("4.10"),new BigDecimal("4.10"),null,true));
        assertEquals(new BigDecimal("6.00"),atenciones.consultar(a).saldoPendiente());
        autenticar(false);
        atenciones.solicitarCuenta(a);assertThrows(ConflictException.class,()->atenciones.prepararCierre(a));
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(actorCaja,"",actorCaja.getAuthorities()));
        caja.cobrar(a,new CobroSalonRequest(UUID.randomUUID(),MetodoPago.EFECTIVO,new BigDecimal("6.00"),new BigDecimal("6.00"),null,true));
        autenticar(false);
        assertThrows(org.springframework.security.access.AccessDeniedException.class,()->atenciones.cerrar(a));
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(actorCaja,"",actorCaja.getAuthorities()));
        atenciones.cerrar(a);assertEquals("DISPONIBLE",jdbc.queryForObject("select estado from mesas where id=?",String.class,mesaId));
        autenticar(false);
        long siguiente=abrir();assertNotEquals(a,siguiente);assertEquals(0,atenciones.consultar(siguiente).pedidos().size());
        assertEquals(2,atenciones.consultar(a).pedidos().size());
    }
    @Test void baseProtegeUnicidadEstadoYPertenencia() {
        long a=abrir();var p=pedir(a);
        assertThrows(org.springframework.dao.DataIntegrityViolationException.class,()->jdbc.update("insert into atenciones_mesa(mesa_id,mozo_id,estado,abierta_en) values (?,?,'ABIERTA',now())",mesaId,usuarioId));
        assertThrows(org.springframework.dao.DataAccessException.class,()->jdbc.update("update mesas set estado='DISPONIBLE' where id=?",mesaId));
        assertThrows(org.springframework.dao.DataAccessException.class,()->jdbc.update("update mesas set activa=false where id=?",mesaId));
        assertThrows(org.springframework.dao.DataAccessException.class,()->jdbc.update("update pedidos set atencion_id=null where id=?",p.id()));
        assertThrows(ConflictException.class,()->mesas.actualizar(mesaId,new MesaRequest("NoLibre",4,"PRIMER_PISO",EstadoMesa.OCUPADA,false)));
        assertEquals("OCUPADA",jdbc.queryForObject("select estado from mesas where id=?",String.class,mesaId));
    }
    @Test @Timeout(20) void aperturaConcurrenteSoloUnaGana() throws Exception {
        var barrera=new CyclicBarrier(2);var executor=Executors.newFixedThreadPool(2);
        try {
            Callable<Boolean> tarea=()->{autenticar(false);barrera.await(5,TimeUnit.SECONDS);try{abrir();return true;}catch(ConflictException e){return false;}finally{SecurityContextHolder.clearContext();}};
            var uno=executor.submit(tarea);var dos=executor.submit(tarea);
            assertNotEquals(uno.get(10,TimeUnit.SECONDS),dos.get(10,TimeUnit.SECONDS));
            assertEquals(1,jdbc.queryForObject("select count(*) from atenciones_mesa where mesa_id=?",Integer.class,mesaId));
        } finally {executor.shutdownNow();}
    }
    @Test void otrosCanalesNoExigenAtencion() {
        var p=pedidos.crear(new PedidoRequest(TipoPedido.RECOJO_TIENDA,null,"Mostrador",null,null,null,null,null,null,null,null,List.of(new DetallePedidoRequest(productoId,null,1,null))));
        assertNull(p.atencionId());pagos.registrarPago(new PagoRequest(p.id(),MetodoPago.EFECTIVO,new BigDecimal("10.10"),null,null));
        var d=pedidos.crear(new PedidoRequest(TipoPedido.DELIVERY,null,"Domicilio",null,null,null,null,null,"Av. Prueba 1",null,"999999999",List.of(new DetallePedidoRequest(productoId,null,1,null))));
        assertNull(d.atencionId());assertEquals(new BigDecimal("16.10"),d.total());
    }
    @Test void reservaSeVinculaALaVisitaYSeHeredaEnAdicionales() {
        Long reserva=jdbc.queryForObject("insert into reservas(codigo_reserva,cliente_id,mesa_id,fecha_hora_reserva,cantidad_personas,estado) values (?,?,?,now(),2,'CONFIRMADA') returning id",Long.class,"R"+mesaId,usuarioId,mesaId);
        jdbc.update("update mesas set estado='RESERVADA' where id=?",mesaId);
        long a=atenciones.abrir(new AbrirAtencionRequest(mesaId,null,reserva)).id();
        assertEquals(reserva,pedir(a).reservaId());assertEquals(reserva,pedir(a).reservaId());
        assertEquals("COMPLETADA",jdbc.queryForObject("select estado from reservas where id=?",String.class,reserva));
    }
    @Test void migracionAmbiguaAbortaAntesDeCambiarEsquemaOPerderDatos() throws Exception {
        String esquema="auditoria_test_"+UUID.randomUUID().toString().replace("-","");
        try(Connection c=DriverManager.getConnection(System.getenv("TEST_PG_URL"),"polleria_test","");Statement s=c.createStatement()) {
            s.execute("create schema "+esquema);s.execute("set search_path to "+esquema);
            s.execute(Files.readString(Path.of("src/main/resources/db/migration/V1__crear_esquema_inicial.sql")));
            s.execute("insert into mesas(numero,capacidad,ubicacion,estado) values ('AMBIGUA',4,'PRIMER_PISO','OCUPADA')");
            SQLException error=assertThrows(SQLException.class,()->s.execute(Files.readString(Path.of("scripts/etapa-3.2-esquema.sql"))));
            assertTrue(error.getMessage().contains("TRANSICION AMBIGUA"));s.execute("rollback");
            try(ResultSet rs=s.executeQuery("select to_regclass('atenciones_mesa'),(select count(*) from mesas where numero='AMBIGUA' and estado='OCUPADA')")) {
                rs.next();assertNull(rs.getString(1));assertEquals(1,rs.getInt(2));
            }
        }
    }
}
