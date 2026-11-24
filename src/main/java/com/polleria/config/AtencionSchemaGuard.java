package com.polleria.config;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** Hibernate validate no valida índices parciales ni triggers: comprobar las protecciones manuales. */
@Component
public class AtencionSchemaGuard implements ApplicationRunner {
    private final JdbcTemplate jdbc;
    public AtencionSchemaGuard(JdbcTemplate jdbc) { this.jdbc = jdbc; }
    @Override public void run(ApplicationArguments args) {
        Integer indices = jdbc.queryForObject("""
            select count(*) from pg_index i join pg_class c on c.oid=i.indexrelid
            join pg_namespace n on n.oid=c.relnamespace
            where n.nspname=current_schema() and c.relname='uk_atencion_activa_mesa'
            and i.indisunique and i.indisvalid and i.indrelid='atenciones_mesa'::regclass
            and pg_get_expr(i.indpred,i.indrelid) like '%ABIERTA%'
            and pg_get_expr(i.indpred,i.indrelid) like '%CUENTA_SOLICITADA%'
            """, Integer.class);
        Integer triggers = jdbc.queryForObject("""
            select count(*) from pg_trigger t join pg_class c on c.oid=t.tgrelid
            join pg_namespace n on n.oid=c.relnamespace
            where n.nspname=current_schema() and not t.tgisinternal and t.tgenabled='O'
            and ((c.relname='mesas' and t.tgname='trg_mesa_atendida')
              or (c.relname='pedidos' and t.tgname='trg_pedido_atencion'))
            """, Integer.class);
        if (!Integer.valueOf(1).equals(indices) || !Integer.valueOf(2).equals(triggers))
            throw new IllegalStateException("Faltan protecciones PostgreSQL de atenciones. Revisar scripts/etapa-3.2-auditoria.sql y aplicar manualmente etapa-3.2-esquema.sql antes de iniciar.");
    }
}