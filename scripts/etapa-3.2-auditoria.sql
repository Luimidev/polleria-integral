-- SOLO LECTURA. Ejecutar en polleria_integral antes de aplicar etapa-3.2-esquema.sql.
BEGIN READ ONLY;
SELECT current_database() AS base, current_user AS usuario;
SELECT m.id AS mesa_id, m.numero, m.estado, p.id AS pedido_id, p.numero_pedido,
       p.estado AS estado_pedido, p.total,
       COALESCE(SUM(pg.monto) FILTER (WHERE pg.estado = 'COMPLETADO'), 0) AS pagado
FROM pedidos p LEFT JOIN mesas m ON m.id = p.mesa_id
LEFT JOIN pagos pg ON pg.pedido_id = p.id
WHERE p.tipo_pedido = 'SALON'
GROUP BY m.id, m.numero, m.estado, p.id, p.numero_pedido, p.estado, p.total
HAVING p.estado NOT IN ('ENTREGADO','CANCELADO')
    OR (p.estado = 'ENTREGADO' AND p.total <> COALESCE(SUM(pg.monto) FILTER (WHERE pg.estado = 'COMPLETADO'),0))
    OR (p.estado = 'CANCELADO' AND COALESCE(SUM(pg.monto) FILTER (WHERE pg.estado = 'COMPLETADO'),0) <> 0)
ORDER BY m.id,p.id;
SELECT id, numero, estado FROM mesas WHERE estado = 'OCUPADA' ORDER BY id;
-- Cualquier fila anterior bloquea la transición automática. No agrupar por fecha ni por mesa.
COMMIT;