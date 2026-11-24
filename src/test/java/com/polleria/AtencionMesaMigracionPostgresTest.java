package com.polleria;

import com.polleria.dto.request.CambioEstadoPedidoRequest;
import com.polleria.dto.request.PagoRequest;
import com.polleria.enums.*;
import com.polleria.repository.UsuarioRepository;
import com.polleria.security.CustomUserDetails;
import com.polleria.service.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.boot.SpringApplication;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.*;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

/** Nunca conecta a desarrollo. Cada caso conserva su esquema aislado para inspeccion. */
@EnabledIfEnvironmentVariable(named="TEST_PG_URL", matches="jdbc:postgresql://(127\\.0\\.0\\.1|localhost):55432/polleria_test")
class AtencionMesaMigracionPostgresTest {
    static final String MIGRACION="scripts/etapa-3.2-migracion-compatible.sql";

    Connection preparar() throws Exception {
        Connection c=DriverManager.getConnection(System.getenv("TEST_PG_URL"),"polleria_test","");
        try (Statement s=c.createStatement()) {
            try (ResultSet r=s.executeQuery("select current_database(),inet_server_port()")) {
                r.next(); assertEquals("polleria_test",r.getString(1)); assertEquals(55432,r.getInt(2));
            }
            String esquema="migracion32_"+UUID.randomUUID().toString().replace("-","");
            s.execute("create schema "+esquema); s.execute("set search_path to "+esquema);
            s.execute(Files.readString(Path.of("src/main/resources/db/migration/V1__crear_esquema_inicial.sql")));
            s.execute("""
                insert into roles(id,nombre,descripcion) values (1,'MOZO','Mozo'),(2,'COCINERO','Cocina');
                insert into usuarios(id,rol_id,nombres,apellidos,email,telefono,password_hash)
                values (1,1,'Mozo','Prueba','mozo@test.local','999999999','hash'),
                       (2,2,'Cocina','Prueba','cocina@test.local','999999998','hash');
                insert into mesas(id,numero,capacidad,estado) values (1,'M1',4,'OCUPADA'),(2,'M2',4,'DISPONIBLE');
                insert into categorias(id,nombre) values (1,'Prueba');
                insert into productos(id,categoria_id,codigo,nombre,precio,stock_diario) values (1,1,'P1','Pollo',70,180);
                insert into pedidos(id,numero_pedido,tipo_pedido,estado,mesa_id,mozo_id,subtotal,total)
                values (1,'PENDIENTE','SALON','PENDIENTE',1,1,70,70),
                       (2,'HISTORICO','SALON','ENTREGADO',2,1,70,70),
                       (3,'DELIVERY','DELIVERY','PENDIENTE',null,null,70,70),
                       (4,'RECOJO','RECOJO_TIENDA','PENDIENTE',null,null,70,70),
                       (5,'CANCELADO','SALON','CANCELADO',2,1,70,70);
                insert into pagos(pedido_id,metodo_pago,estado,monto) values (1,'EFECTIVO','COMPLETADO',20),(2,'EFECTIVO','COMPLETADO',70);
                insert into detalles_pedido(pedido_id,producto_id,descripcion_item,cantidad,precio_unitario,subtotal)
                values (1,1,'Pollo',1,70,70);
                """);
        }
        try(Statement s=c.createStatement()) {
            s.execute("select setval(pg_get_serial_sequence('roles','id'),(select max(id) from roles))");
            s.execute(Files.readString(Path.of("scripts/etapa-3.5-rol-cajero.sql")));
            s.execute("insert into usuarios(id,rol_id,nombres,apellidos,email,telefono,password_hash) select 3,id,'Cajero','Prueba','cajero@test.local','999999997','hash' from roles where nombre='CAJERO'");
        }
        return c;
    }

    static Map<String,String> contenido(Connection c) throws SQLException {
        List<String> tablas=new ArrayList<>(); Map<String,String> resultado=new TreeMap<>();
        try (Statement s=c.createStatement(); ResultSet r=s.executeQuery("select tablename from pg_tables where schemaname=current_schema() and tablename<>'atenciones_mesa' order by tablename")) {
            while(r.next()) tablas.add(r.getString(1));
        }
        for(String tabla:tablas) {
            String fila=tabla.equals("pedidos")?"to_jsonb(t)-'atencion_id'":tabla.equals("pagos")?"to_jsonb(t)-'operacion_id'-'huella_solicitud'":"to_jsonb(t)";
            try (Statement s=c.createStatement(); ResultSet r=s.executeQuery("select coalesce(jsonb_agg(f order by f::text),'[]'::jsonb)::text from (select "+fila+" as f from \""+tabla+"\" t) x")) {
                r.next(); resultado.put(tabla,r.getString(1));
            }
        }
        return resultado;
    }

    void migrar(Connection c) throws Exception {
        try (Statement s=c.createStatement()) {
            s.execute(Files.readString(Path.of(MIGRACION)));
            s.execute(Files.readString(Path.of("scripts/etapa-3.5-cobro-salon.sql")));
        }
    }

    @Test void conservaTodasLasFilasYPermiteCocinaYPagoDelPendiente() throws Exception {
        try(Connection c=preparar()) {
            Map<String,String> antes=contenido(c); migrar(c); assertEquals(antes,contenido(c));
            String esquema;
            try(Statement s=c.createStatement();ResultSet r=s.executeQuery("select current_schema(),(select count(*) from pedidos where atencion_id is not null)")) {
                r.next();esquema=r.getString(1);assertEquals(1,r.getInt(2));
            }
            try(var app=SpringApplication.run(PolleriaIntegralApplication.class,
                    "--spring.datasource.url="+System.getenv("TEST_PG_URL")+"?currentSchema="+esquema,
                    "--spring.datasource.username=polleria_test","--spring.datasource.password=",
                    "--spring.jpa.hibernate.ddl-auto=validate","--spring.sql.init.mode=never","--server.port=0")) {
                assertTrue(app.isActive()); assertEquals(antes,contenido(c));
                var usuarios=app.getBean(UsuarioRepository.class);
                var cocina=new CustomUserDetails(usuarios.findWithRolById(2L).orElseThrow());
                SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(cocina,"",cocina.getAuthorities()));
                var pedidos=app.getBean(PedidoService.class);
                pedidos.cambiarEstado(1L,new CambioEstadoPedidoRequest(EstadoPedido.CONFIRMADO,"Recibido"));
                pedidos.cambiarEstado(1L,new CambioEstadoPedidoRequest(EstadoPedido.EN_PREPARACION,"Preparando"));
                pedidos.cambiarEstado(1L,new CambioEstadoPedidoRequest(EstadoPedido.LISTO,"Listo"));
                var mozo=new CustomUserDetails(usuarios.findWithRolById(1L).orElseThrow());
                SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(mozo,"",mozo.getAuthorities()));
                pedidos.cambiarEstado(1L,new CambioEstadoPedidoRequest(EstadoPedido.ENTREGADO,"Entregado"));
                app.getBean(AtencionMesaService.class).solicitarCuenta(1L);
                var cajero=new CustomUserDetails(usuarios.findWithRolById(3L).orElseThrow());
                SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(cajero,"",cajero.getAuthorities()));
                app.getBean(CajaSalonService.class).cobrar(1L,new CobroSalonRequest(UUID.randomUUID(),MetodoPago.EFECTIVO,new BigDecimal("50.00"),new BigDecimal("50.00"),null,true));
                var cuenta=app.getBean(AtencionMesaService.class).vigente(1L);
                assertEquals(0,cuenta.saldoPendiente().signum()); assertEquals(new BigDecimal("70.00"),cuenta.pagosCompletados());
                try(Statement s=c.createStatement();ResultSet r=s.executeQuery("select stock_diario from productos where id=1")) {
                    r.next();assertEquals(180,r.getInt(1));
                }
            } finally {SecurityContextHolder.clearContext();}
        }
    }

    @Test void variosPendientesMismaMesaAbortanSinCambiarDatosNiEsquema() throws Exception {
        try(Connection c=preparar();Statement s=c.createStatement()) {
            s.execute("insert into pedidos(id,numero_pedido,tipo_pedido,estado,mesa_id,mozo_id,subtotal,total) values (6,'AMBIGUO','SALON','PENDIENTE',1,1,10,10)");
            comprobarAborto(c,"TRANSICION AMBIGUA");
        }
    }

    @Test void sobrepagoAbortaSinCambiarDatosNiEsquema() throws Exception {
        try(Connection c=preparar();Statement s=c.createStatement()) {
            s.execute("insert into pagos(pedido_id,metodo_pago,estado,monto) values (1,'EFECTIVO','COMPLETADO',80)");
            comprobarAborto(c,"Revision financiera");
        }
    }

    @Test void segundaEjecucionAbortaSinModificarLaMigracionAplicada() throws Exception {
        try(Connection c=preparar()) {
            migrar(c); Map<String,String> antes=contenido(c);
            assertTrue(assertThrows(SQLException.class,()->migrar(c)).getMessage().contains("ya existe"));
            try(Statement s=c.createStatement()) {s.execute("rollback");}
            assertEquals(antes,contenido(c));
        }
    }

    void comprobarAborto(Connection c,String mensaje) throws Exception {
        Map<String,String> antes=contenido(c);
        assertTrue(assertThrows(SQLException.class,()->migrar(c)).getMessage().contains(mensaje));
        try(Statement s=c.createStatement()) {
            s.execute("rollback");
            try(ResultSet r=s.executeQuery("select to_regclass('atenciones_mesa'),count(*) from information_schema.columns where table_schema=current_schema() and table_name='pedidos' and column_name='atencion_id'")) {
                r.next();assertNull(r.getString(1));assertEquals(0,r.getInt(2));
            }
        }
        assertEquals(antes,contenido(c));
    }
}
