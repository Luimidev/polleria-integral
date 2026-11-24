package com.polleria;

import com.polleria.enums.NombreRol;
import com.polleria.mapper.UsuarioMapper;
import com.polleria.repository.UsuarioRepository;
import com.polleria.security.CustomUserDetails;
import com.polleria.service.AtencionMesaService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.*;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@EnabledIfEnvironmentVariable(named="TEST_PG_URL", matches="jdbc:postgresql://(127\\.0\\.0\\.1|localhost):55432/polleria_test")
class CajeroAccesoPostgresTest {
    static final String SCHEMA="cajero35_"+UUID.randomUUID().toString().replace("-","");
    @DynamicPropertySource static void configurar(DynamicPropertyRegistry properties) throws Exception {
        String url=System.getenv("TEST_PG_URL");
        try(Connection c=DriverManager.getConnection(url,"polleria_test","");Statement s=c.createStatement()) {
            try(ResultSet r=s.executeQuery("select current_database(),inet_server_port()")) {
                r.next();assertEquals("polleria_test",r.getString(1));assertEquals(55432,r.getInt(2));
            }
            s.execute("create schema "+SCHEMA);s.execute("set search_path to "+SCHEMA);
            s.execute(Files.readString(Path.of("src/main/resources/db/migration/V1__crear_esquema_inicial.sql")));
            s.execute(Files.readString(Path.of("scripts/etapa-3.2-esquema.sql")));
            s.execute("insert into roles(nombre,descripcion) values ('ADMIN','Administrador'),('MOZO','Mozo'),('COCINERO','Cocina'),('REPARTIDOR','Repartidor'),('CLIENTE','Cliente')");
            String anteriores;
            try(ResultSet r=s.executeQuery("select jsonb_agg(to_jsonb(r) order by id)::text from roles r")) {r.next();anteriores=r.getString(1);}
            // Probar tambien la denominacion de restriccion creada por Hibernate.
            s.execute("alter table roles rename constraint chk_roles_nombre to roles_nombre_check");
            String migration=Files.readString(Path.of("scripts/etapa-3.5-rol-cajero.sql"));
            s.execute(migration);s.execute(migration);
            s.execute(Files.readString(Path.of("scripts/etapa-3.5-cobro-salon.sql")));
            try(ResultSet r=s.executeQuery("select count(*),jsonb_agg(to_jsonb(r) order by id) filter(where nombre<>'CAJERO')::text from roles r")) {
                r.next();assertEquals(6,r.getInt(1));assertEquals(anteriores,r.getString(2));
            }
            // El rol nuevo no elimina la validacion de nombres desconocidos.
            assertThrows(SQLException.class,()->s.execute("insert into roles(nombre,descripcion) values ('INVALIDO','No permitido')"));
            String password=new BCryptPasswordEncoder().encode("prueba-cajero");
            try(PreparedStatement p=c.prepareStatement("insert into usuarios(id,rol_id,nombres,apellidos,email,telefono,password_hash) select ?,id,?,'Prueba',?,'999999999',? from roles where nombre=?")) {
                int id=1;
                for(String role:new String[]{"CAJERO","MOZO","ADMIN","CLIENTE","COCINERO","REPARTIDOR"}) {
                    p.setInt(1,id++);p.setString(2,role);p.setString(3,role.toLowerCase()+"@cajero-test.local");p.setString(4,password);p.setString(5,role);p.executeUpdate();
                }
            }
            s.execute("""
                insert into mesas(id,numero,capacidad,estado) values (1,'C01',4,'OCUPADA');
                insert into atenciones_mesa(id,mesa_id,mozo_id,estado,abierta_en) values (1,1,2,'ABIERTA',now());
                insert into pedidos(id,numero_pedido,tipo_pedido,estado,mesa_id,mozo_id,subtotal,total,atencion_id)
                values (1,'C-001','SALON','PENDIENTE',1,2,70,70,1);
                """);
        }
        properties.add("spring.datasource.url",()->url+"?currentSchema="+SCHEMA);
        properties.add("spring.datasource.username",()->"polleria_test");properties.add("spring.datasource.password",()->"");
        properties.add("spring.jpa.hibernate.ddl-auto",()->"validate");properties.add("spring.sql.init.mode",()->"never");
    }
    @Autowired MockMvc mvc;
    @Autowired UsuarioRepository usuarios;
    @Autowired UsuarioMapper mapper;
    @Autowired AtencionMesaService atenciones;

    CustomUserDetails actor(long id) {return new CustomUserDetails(usuarios.findWithRolById(id).orElseThrow());}
    RequestPostProcessor cajero() {return user(actor(1));}

    @Test void loginRedirigeAlAccesoBasicoYSesionConsultaCuenta() throws Exception {
        var result=mvc.perform(post("/api/auth/login").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"cajero@cajero-test.local\",\"password\":\"prueba-cajero\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.datos.rol").value("CAJERO"))
                .andExpect(jsonPath("$.datos.rutaDestino").value("/cajero/index.html")).andReturn();
        var session=(MockHttpSession)result.getRequest().getSession(false);assertNotNull(session);
        mvc.perform(get("/cajero/index.html").session(session)).andExpect(status().isOk());
        mvc.perform(get("/api/atenciones/1/cuenta").session(session)).andExpect(status().isOk()).andExpect(jsonPath("$.datos.consumo").value(70));
    }
    @Test void consultaAtencionDeOtroResponsableYSusMesas() throws Exception {
        for(String path:new String[]{"/api/atenciones/1","/api/atenciones/1/cuenta","/api/atenciones/mesa/1/vigente"})
            mvc.perform(get(path).with(cajero())).andExpect(status().isOk()).andExpect(jsonPath("$.datos.mozoId").value(2));
        mvc.perform(get("/api/mesas/activas").with(cajero())).andExpect(status().isOk());
        assertEquals(1,actor(1).getAuthorities().size());
        assertEquals("ROLE_CAJERO",actor(1).getAuthorities().iterator().next().getAuthority());
    }
    @Test void cajeroNoPuedeOperarNiCobrarNiLeerOtrosModulos() throws Exception {
        for(String path:new String[]{"/api/atenciones","/api/atenciones/1/solicitar-cuenta","/api/atenciones/1/reabrir","/api/atenciones/1/cancelar"})
            mvc.perform(post(path).with(cajero()).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"mesaId\":1,\"motivo\":\"No permitido\"}")).andExpect(status().isForbidden());
        mvc.perform(post("/api/pagos").with(cajero()).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"pedidoId\":1,\"metodoPago\":\"EFECTIVO\",\"monto\":70}")).andExpect(status().isForbidden());
        mvc.perform(patch("/api/mesas/1/estado").with(cajero()).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"estado\":\"DISPONIBLE\"}")).andExpect(status().isForbidden());
        for(String path:new String[]{"/api/pagos","/api/pedidos","/api/reservas","/api/usuarios"})
            mvc.perform(get(path).with(cajero())).andExpect(status().isForbidden());
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(actor(1),"",actor(1).getAuthorities()));
        try {
            assertThrows(com.polleria.exception.ConflictException.class,()->atenciones.cerrar(1L));
            assertThrows(AccessDeniedException.class,()->atenciones.solicitarCuenta(1L));
        } finally {SecurityContextHolder.clearContext();}
    }
    @Test void accesoRestringidoYRolesAnterioresConservados() throws Exception {
        mvc.perform(get("/cajero/index.html")).andExpect(status().isUnauthorized());
        mvc.perform(get("/cajero/index.html").with(user(actor(3)))).andExpect(status().isOk());
        for(long id:new long[]{2,4,5,6}) mvc.perform(get("/cajero/index.html").with(user(actor(id)))).andExpect(status().isForbidden());
        Map<NombreRol,String> paths=Map.of(NombreRol.ADMIN,"/admin/index.html",NombreRol.MOZO,"/mozo/index.html",
                NombreRol.COCINERO,"/cocina/index.html",NombreRol.REPARTIDOR,"/delivery/index.html",NombreRol.CLIENTE,"/cliente/index.html");
        paths.forEach((role,path)->assertEquals(path,mapper.resolverRutaDestinoPorRol(role)));
        mvc.perform(get("/api/atenciones/1").with(user(actor(2)))).andExpect(status().isOk());
        mvc.perform(get("/api/atenciones/1").with(user(actor(3)))).andExpect(status().isOk());
        for(long id:new long[]{4,5,6}) mvc.perform(get("/api/atenciones/1").with(user(actor(id)))).andExpect(status().isForbidden());
    }
}
