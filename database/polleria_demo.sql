-- DEMO AUTONOMA: solo para una base nueva y vacia, nunca para produccion.
-- Esquema actual: base + atenciones 3.2 + rol CAJERO y cobro 3.5.
-- Sin propietarios, credenciales PostgreSQL, extensiones ni datos reales.
BEGIN;
SET LOCAL search_path = public;
DO $$ BEGIN
 IF EXISTS (SELECT 1 FROM information_schema.tables WHERE table_schema='public' AND table_type='BASE TABLE') THEN
  RAISE EXCEPTION 'La demo requiere una base vacia. No se modificaron datos.';
 END IF;
END $$;
-- 1. Tabla de Roles
CREATE TABLE IF NOT EXISTS roles (
    id BIGSERIAL PRIMARY KEY,
    nombre VARCHAR(30) NOT NULL,
    descripcion VARCHAR(150) NOT NULL,
    CONSTRAINT uk_roles_nombre UNIQUE (nombre),
    CONSTRAINT chk_roles_nombre CHECK (nombre IN ('ADMIN', 'MOZO', 'COCINERO', 'REPARTIDOR', 'CLIENTE', 'CAJERO'))
);

-- 2. Tabla de Usuarios
CREATE TABLE IF NOT EXISTS usuarios (
    id BIGSERIAL PRIMARY KEY,
    rol_id BIGINT NOT NULL,
    nombres VARCHAR(80) NOT NULL,
    apellidos VARCHAR(80) NOT NULL,
    dni VARCHAR(15) NULL,
    email VARCHAR(120) NOT NULL,
    telefono VARCHAR(20) NOT NULL,
    direccion VARCHAR(250) NULL,
    password_hash VARCHAR(255) NOT NULL,
    activo BOOLEAN NOT NULL DEFAULT TRUE,
    creado_en TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    actualizado_en TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_usuarios_rol FOREIGN KEY (rol_id) REFERENCES roles (id) ON DELETE RESTRICT,
    CONSTRAINT uk_usuarios_email UNIQUE (email),
    CONSTRAINT uk_usuarios_dni UNIQUE (dni)
);

CREATE INDEX IF NOT EXISTS idx_usuarios_rol_id ON usuarios (rol_id);
CREATE INDEX IF NOT EXISTS idx_usuarios_activo ON usuarios (activo);

-- 3. Tabla de Categorías de Productos
CREATE TABLE IF NOT EXISTS categorias (
    id BIGSERIAL PRIMARY KEY,
    nombre VARCHAR(80) NOT NULL,
    descripcion VARCHAR(255) NULL,
    orden_visual INTEGER NOT NULL DEFAULT 1,
    activa BOOLEAN NOT NULL DEFAULT TRUE,
    creado_en TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uk_categorias_nombre UNIQUE (nombre),
    CONSTRAINT chk_categorias_orden CHECK (orden_visual > 0)
);

-- 4. Tabla de Productos
CREATE TABLE IF NOT EXISTS productos (
    id BIGSERIAL PRIMARY KEY,
    categoria_id BIGINT NOT NULL,
    codigo VARCHAR(30) NOT NULL,
    nombre VARCHAR(120) NOT NULL,
    descripcion TEXT NULL,
    precio NUMERIC(10, 2) NOT NULL,
    stock_diario INTEGER NOT NULL DEFAULT 0,
    tiempo_preparacion_min INTEGER NOT NULL DEFAULT 15,
    imagen_url VARCHAR(500) NULL,
    disponible BOOLEAN NOT NULL DEFAULT TRUE,
    creado_en TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    actualizado_en TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_productos_categoria FOREIGN KEY (categoria_id) REFERENCES categorias (id) ON DELETE RESTRICT,
    CONSTRAINT uk_productos_codigo UNIQUE (codigo),
    CONSTRAINT chk_productos_precio CHECK (precio >= 0),
    CONSTRAINT chk_productos_stock CHECK (stock_diario >= 0),
    CONSTRAINT chk_productos_tiempo CHECK (tiempo_preparacion_min > 0)
);

CREATE INDEX IF NOT EXISTS idx_productos_categoria_disponible ON productos (categoria_id, disponible);

-- 5. Tabla de Promociones
CREATE TABLE IF NOT EXISTS promociones (
    id BIGSERIAL PRIMARY KEY,
    codigo VARCHAR(30) NOT NULL,
    nombre VARCHAR(120) NOT NULL,
    descripcion TEXT NOT NULL,
    precio_promocional NUMERIC(10, 2) NOT NULL,
    fecha_inicio DATE NOT NULL,
    fecha_fin DATE NOT NULL,
    imagen_url VARCHAR(500) NULL,
    activa BOOLEAN NOT NULL DEFAULT TRUE,
    creado_en TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uk_promociones_codigo UNIQUE (codigo),
    CONSTRAINT chk_promociones_precio CHECK (precio_promocional > 0),
    CONSTRAINT chk_promociones_fechas CHECK (fecha_fin >= fecha_inicio)
);

CREATE INDEX IF NOT EXISTS idx_promociones_vigencia ON promociones (activa, fecha_inicio, fecha_fin);

-- 6. Tabla Intermedia de Productos por Promoción
CREATE TABLE IF NOT EXISTS promocion_productos (
    id BIGSERIAL PRIMARY KEY,
    promocion_id BIGINT NOT NULL,
    producto_id BIGINT NOT NULL,
    cantidad INTEGER NOT NULL,
    CONSTRAINT fk_promoprod_promocion FOREIGN KEY (promocion_id) REFERENCES promociones (id) ON DELETE CASCADE,
    CONSTRAINT fk_promoprod_producto FOREIGN KEY (producto_id) REFERENCES productos (id) ON DELETE RESTRICT,
    CONSTRAINT uk_promocion_producto UNIQUE (promocion_id, producto_id),
    CONSTRAINT chk_promoprod_cantidad CHECK (cantidad > 0)
);

-- 7. Tabla de Mesas
CREATE TABLE IF NOT EXISTS mesas (
    id BIGSERIAL PRIMARY KEY,
    numero VARCHAR(15) NOT NULL,
    capacidad INTEGER NOT NULL,
    ubicacion VARCHAR(50) NOT NULL DEFAULT 'PRIMER_PISO',
    estado VARCHAR(25) NOT NULL DEFAULT 'DISPONIBLE',
    activa BOOLEAN NOT NULL DEFAULT TRUE,
    CONSTRAINT uk_mesas_numero UNIQUE (numero),
    CONSTRAINT chk_mesas_capacidad CHECK (capacidad > 0),
    CONSTRAINT chk_mesas_estado CHECK (estado IN ('DISPONIBLE', 'OCUPADA', 'RESERVADA', 'MANTENIMIENTO'))
);

CREATE INDEX IF NOT EXISTS idx_mesas_estado ON mesas (estado);

-- 8. Tabla de Reservas
CREATE TABLE IF NOT EXISTS reservas (
    id BIGSERIAL PRIMARY KEY,
    codigo_reserva VARCHAR(25) NOT NULL,
    cliente_id BIGINT NOT NULL,
    mesa_id BIGINT NOT NULL,
    fecha_hora_reserva TIMESTAMPTZ NOT NULL,
    duracion_estimada_min INTEGER NOT NULL DEFAULT 90,
    cantidad_personas INTEGER NOT NULL,
    estado VARCHAR(25) NOT NULL DEFAULT 'PENDIENTE',
    observaciones VARCHAR(300) NULL,
    creado_en TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    actualizado_en TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_reservas_cliente FOREIGN KEY (cliente_id) REFERENCES usuarios (id) ON DELETE RESTRICT,
    CONSTRAINT fk_reservas_mesa FOREIGN KEY (mesa_id) REFERENCES mesas (id) ON DELETE RESTRICT,
    CONSTRAINT uk_reservas_codigo UNIQUE (codigo_reserva),
    CONSTRAINT chk_reservas_duracion CHECK (duracion_estimada_min >= 30),
    CONSTRAINT chk_reservas_personas CHECK (cantidad_personas > 0),
    CONSTRAINT chk_reservas_estado CHECK (estado IN ('PENDIENTE', 'CONFIRMADA', 'COMPLETADA', 'CANCELADA', 'NO_SHOW'))
);

CREATE INDEX IF NOT EXISTS idx_reservas_mesa_fecha ON reservas (mesa_id, fecha_hora_reserva);
CREATE INDEX IF NOT EXISTS idx_reservas_cliente ON reservas (cliente_id);
CREATE INDEX IF NOT EXISTS idx_reservas_estado ON reservas (estado);

-- 9. Tabla de Pedidos
CREATE TABLE IF NOT EXISTS pedidos (
    id BIGSERIAL PRIMARY KEY,
    numero_pedido VARCHAR(25) NOT NULL,
    tipo_pedido VARCHAR(25) NOT NULL,
    estado VARCHAR(25) NOT NULL DEFAULT 'PENDIENTE',
    cliente_id BIGINT NULL,
    nombre_cliente_eventual VARCHAR(120) NULL,
    mozo_id BIGINT NULL,
    mesa_id BIGINT NULL,
    reserva_id BIGINT NULL,
    subtotal NUMERIC(10, 2) NOT NULL,
    descuento NUMERIC(10, 2) NOT NULL DEFAULT 0.00,
    costo_envio NUMERIC(10, 2) NOT NULL DEFAULT 0.00,
    total NUMERIC(10, 2) NOT NULL,
    observaciones_generales VARCHAR(400) NULL,
    creado_en TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    actualizado_en TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_pedidos_cliente FOREIGN KEY (cliente_id) REFERENCES usuarios (id) ON DELETE RESTRICT,
    CONSTRAINT fk_pedidos_mozo FOREIGN KEY (mozo_id) REFERENCES usuarios (id) ON DELETE RESTRICT,
    CONSTRAINT fk_pedidos_mesa FOREIGN KEY (mesa_id) REFERENCES mesas (id) ON DELETE RESTRICT,
    CONSTRAINT fk_pedidos_reserva FOREIGN KEY (reserva_id) REFERENCES reservas (id) ON DELETE SET NULL,
    CONSTRAINT uk_pedidos_numero UNIQUE (numero_pedido),
    CONSTRAINT chk_pedidos_tipo CHECK (tipo_pedido IN ('SALON', 'RECOJO_TIENDA', 'DELIVERY')),
    CONSTRAINT chk_pedidos_estado CHECK (estado IN ('PENDIENTE', 'CONFIRMADO', 'EN_PREPARACION', 'LISTO', 'EN_CAMINO', 'ENTREGADO', 'CANCELADO')),
    CONSTRAINT chk_pedidos_salon_mesa CHECK (tipo_pedido <> 'SALON' OR mesa_id IS NOT NULL),
    CONSTRAINT chk_pedidos_importes CHECK (subtotal >= 0 AND descuento >= 0 AND costo_envio >= 0 AND total >= 0),
    CONSTRAINT chk_pedidos_total_exacto CHECK (total = (subtotal - descuento + costo_envio))
);

CREATE INDEX IF NOT EXISTS idx_pedidos_estado_tipo ON pedidos (estado, tipo_pedido);
CREATE INDEX IF NOT EXISTS idx_pedidos_creado_en ON pedidos (creado_en DESC);
CREATE INDEX IF NOT EXISTS idx_pedidos_cliente ON pedidos (cliente_id);
CREATE INDEX IF NOT EXISTS idx_pedidos_mesa ON pedidos (mesa_id);

-- 10. Tabla de Detalles de Pedido
CREATE TABLE IF NOT EXISTS detalles_pedido (
    id BIGSERIAL PRIMARY KEY,
    pedido_id BIGINT NOT NULL,
    producto_id BIGINT NULL,
    promocion_id BIGINT NULL,
    descripcion_item VARCHAR(160) NOT NULL,
    cantidad INTEGER NOT NULL,
    precio_unitario NUMERIC(10, 2) NOT NULL,
    subtotal NUMERIC(10, 2) NOT NULL,
    notas_cocina VARCHAR(250) NULL,
    CONSTRAINT fk_detalles_pedido FOREIGN KEY (pedido_id) REFERENCES pedidos (id) ON DELETE CASCADE,
    CONSTRAINT fk_detalles_producto FOREIGN KEY (producto_id) REFERENCES productos (id) ON DELETE RESTRICT,
    CONSTRAINT fk_detalles_promocion FOREIGN KEY (promocion_id) REFERENCES promociones (id) ON DELETE RESTRICT,
    CONSTRAINT chk_detalles_origen_exclusivo CHECK (
        (producto_id IS NOT NULL AND promocion_id IS NULL) OR
        (producto_id IS NULL AND promocion_id IS NOT NULL)
    ),
    CONSTRAINT chk_detalles_cantidad CHECK (cantidad > 0),
    CONSTRAINT chk_detalles_precio CHECK (precio_unitario >= 0),
    CONSTRAINT chk_detalles_subtotal CHECK (subtotal = (cantidad * precio_unitario))
);

CREATE INDEX IF NOT EXISTS idx_detalles_pedido_id ON detalles_pedido (pedido_id);

-- 11. Tabla de Pagos
CREATE TABLE IF NOT EXISTS pagos (
    id BIGSERIAL PRIMARY KEY,
    pedido_id BIGINT NOT NULL,
    cajero_usuario_id BIGINT NULL,
    metodo_pago VARCHAR(25) NOT NULL,
    estado VARCHAR(25) NOT NULL DEFAULT 'PENDIENTE',
    monto NUMERIC(10, 2) NOT NULL,
    monto_recibido NUMERIC(10, 2) NULL,
    vuelto NUMERIC(10, 2) NOT NULL DEFAULT 0.00,
    referencia_transaccion VARCHAR(80) NULL,
    fecha_pago TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_pagos_pedido FOREIGN KEY (pedido_id) REFERENCES pedidos (id) ON DELETE RESTRICT,
    CONSTRAINT fk_pagos_cajero FOREIGN KEY (cajero_usuario_id) REFERENCES usuarios (id) ON DELETE RESTRICT,
    CONSTRAINT chk_pagos_metodo CHECK (metodo_pago IN ('EFECTIVO', 'TARJETA', 'YAPE_PLIN', 'TRANSFERENCIA')),
    CONSTRAINT chk_pagos_estado CHECK (estado IN ('PENDIENTE', 'COMPLETADO', 'RECHAZADO', 'REEMBOLSADO')),
    CONSTRAINT chk_pagos_monto CHECK (monto > 0),
    CONSTRAINT chk_pagos_recibido CHECK (monto_recibido IS NULL OR monto_recibido >= monto),
    CONSTRAINT chk_pagos_vuelto CHECK (vuelto >= 0)
);

CREATE INDEX IF NOT EXISTS idx_pagos_pedido_estado ON pagos (pedido_id, estado);
CREATE INDEX IF NOT EXISTS idx_pagos_fecha ON pagos (fecha_pago DESC);

-- 12. Tabla de Entregas (Delivery)
CREATE TABLE IF NOT EXISTS entregas (
    id BIGSERIAL PRIMARY KEY,
    pedido_id BIGINT NOT NULL,
    repartidor_id BIGINT NULL,
    direccion_entrega VARCHAR(250) NOT NULL,
    referencia_direccion VARCHAR(250) NULL,
    telefono_destinatario VARCHAR(20) NOT NULL,
    estado_entrega VARCHAR(25) NOT NULL DEFAULT 'PENDIENTE_ASIGNACION',
    hora_asignacion TIMESTAMPTZ NULL,
    hora_salida TIMESTAMPTZ NULL,
    hora_entrega_real TIMESTAMPTZ NULL,
    observaciones_entrega VARCHAR(300) NULL,
    CONSTRAINT fk_entregas_pedido FOREIGN KEY (pedido_id) REFERENCES pedidos (id) ON DELETE CASCADE,
    CONSTRAINT fk_entregas_repartidor FOREIGN KEY (repartidor_id) REFERENCES usuarios (id) ON DELETE RESTRICT,
    CONSTRAINT uk_entregas_pedido UNIQUE (pedido_id),
    CONSTRAINT chk_entregas_estado CHECK (estado_entrega IN ('PENDIENTE_ASIGNACION', 'ASIGNADO', 'EN_RUTA', 'ENTREGADO', 'INCIDENCIA'))
);

CREATE INDEX IF NOT EXISTS idx_entregas_repartidor_estado ON entregas (repartidor_id, estado_entrega);

-- 13. Tabla de Historial de Pedidos
CREATE TABLE IF NOT EXISTS historial_pedidos (
    id BIGSERIAL PRIMARY KEY,
    pedido_id BIGINT NOT NULL,
    estado_anterior VARCHAR(25) NULL,
    estado_nuevo VARCHAR(25) NOT NULL,
    usuario_responsable_id BIGINT NULL,
    comentario VARCHAR(255) NULL,
    fecha_cambio TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_historial_pedido FOREIGN KEY (pedido_id) REFERENCES pedidos (id) ON DELETE CASCADE,
    CONSTRAINT fk_historial_usuario FOREIGN KEY (usuario_responsable_id) REFERENCES usuarios (id) ON DELETE SET NULL
);

CREATE INDEX IF NOT EXISTS idx_historial_pedido_fecha ON historial_pedidos (pedido_id, fecha_cambio ASC);

-- 14. Tabla de Notificaciones
CREATE TABLE IF NOT EXISTS notificaciones (
    id BIGSERIAL PRIMARY KEY,
    usuario_destino_id BIGINT NOT NULL,
    pedido_id BIGINT NULL,
    tipo VARCHAR(30) NOT NULL,
    titulo VARCHAR(120) NOT NULL,
    mensaje VARCHAR(350) NOT NULL,
    leida BOOLEAN NOT NULL DEFAULT FALSE,
    creada_en TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_notificaciones_usuario FOREIGN KEY (usuario_destino_id) REFERENCES usuarios (id) ON DELETE CASCADE,
    CONSTRAINT fk_notificaciones_pedido FOREIGN KEY (pedido_id) REFERENCES pedidos (id) ON DELETE SET NULL,
    CONSTRAINT chk_notificaciones_tipo CHECK (tipo IN ('NUEVO_PEDIDO', 'CAMBIO_ESTADO', 'PEDIDO_LISTO', 'ASIGNACION_DELIVERY', 'RESERVA', 'SISTEMA'))
);

CREATE INDEX IF NOT EXISTS idx_notificaciones_usuario_leida ON notificaciones (usuario_destino_id, leida, creada_en DESC);

CREATE TABLE atenciones_mesa (
    id BIGINT GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY,
    mesa_id BIGINT NOT NULL REFERENCES mesas(id),
    mozo_id BIGINT NOT NULL REFERENCES usuarios(id),
    reserva_id BIGINT UNIQUE REFERENCES reservas(id),
    estado VARCHAR(25) NOT NULL CHECK (estado IN ('ABIERTA','CUENTA_SOLICITADA','CERRADA','CANCELADA')),
    abierta_en TIMESTAMPTZ NOT NULL,
    cuenta_solicitada_en TIMESTAMPTZ,
    reabierta_en TIMESTAMPTZ,
    motivo_reapertura VARCHAR(250),
    reabierta_por_id BIGINT REFERENCES usuarios(id),
    finalizada_en TIMESTAMPTZ,
    finalizada_por_id BIGINT REFERENCES usuarios(id),
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT uk_atenciones_id_mesa UNIQUE (id,mesa_id),
    CONSTRAINT chk_atencion_finalizada CHECK (
        (estado IN ('ABIERTA','CUENTA_SOLICITADA') AND finalizada_en IS NULL)
        OR (estado IN ('CERRADA','CANCELADA') AND finalizada_en IS NOT NULL AND finalizada_por_id IS NOT NULL))
);
CREATE UNIQUE INDEX uk_atencion_activa_mesa ON atenciones_mesa(mesa_id)
    WHERE estado IN ('ABIERTA','CUENTA_SOLICITADA');
CREATE INDEX idx_atenciones_mozo_estado ON atenciones_mesa(mozo_id,estado);
ALTER TABLE pedidos ADD COLUMN atencion_id BIGINT;
ALTER TABLE pedidos ADD CONSTRAINT fk_pedidos_atencion FOREIGN KEY (atencion_id) REFERENCES atenciones_mesa(id);
ALTER TABLE pedidos ADD CONSTRAINT fk_pedidos_atencion_mesa FOREIGN KEY (atencion_id,mesa_id) REFERENCES atenciones_mesa(id,mesa_id);
ALTER TABLE pedidos ADD CONSTRAINT chk_atencion_solo_salon CHECK (atencion_id IS NULL OR (tipo_pedido='SALON' AND mesa_id IS NOT NULL));
CREATE INDEX idx_pedidos_atencion ON pedidos(atencion_id);
CREATE FUNCTION validar_pedido_atencion() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE a atenciones_mesa;
BEGIN
    IF TG_OP='UPDATE' THEN
        IF NEW.atencion_id IS DISTINCT FROM OLD.atencion_id THEN
            RAISE EXCEPTION 'No se puede reasignar un pedido a otra atencion ni incorporar historicos automaticamente';
        END IF;
        IF OLD.atencion_id IS NOT NULL AND (NEW.mesa_id IS DISTINCT FROM OLD.mesa_id OR NEW.tipo_pedido IS DISTINCT FROM OLD.tipo_pedido
           OR NEW.mozo_id IS DISTINCT FROM OLD.mozo_id OR NEW.reserva_id IS DISTINCT FROM OLD.reserva_id) THEN
            RAISE EXCEPTION 'No se puede cambiar la pertenencia de una comanda';
        END IF;
        RETURN NEW;
    END IF;
    IF NEW.tipo_pedido='SALON' THEN
        IF NEW.atencion_id IS NULL THEN RAISE EXCEPTION 'Todo nuevo pedido SALON requiere atencion_id'; END IF;
        PERFORM 1 FROM mesas WHERE id=NEW.mesa_id FOR UPDATE;
        SELECT * INTO a FROM atenciones_mesa WHERE id=NEW.atencion_id FOR UPDATE;
        IF NOT FOUND OR a.estado <> 'ABIERTA' OR a.mesa_id IS DISTINCT FROM NEW.mesa_id
           OR a.mozo_id IS DISTINCT FROM NEW.mozo_id OR a.reserva_id IS DISTINCT FROM NEW.reserva_id THEN
            RAISE EXCEPTION 'Atencion no abierta o pertenencia incorrecta de la comanda';
        END IF;
    ELSIF NEW.atencion_id IS NOT NULL THEN RAISE EXCEPTION 'Solo SALON utiliza atenciones';
    END IF;
    RETURN NEW;
END $$;
CREATE TRIGGER trg_pedido_atencion BEFORE INSERT OR UPDATE ON pedidos FOR EACH ROW EXECUTE FUNCTION validar_pedido_atencion();
CREATE FUNCTION proteger_mesa_atendida() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF (NEW.estado <> 'OCUPADA' OR NOT NEW.activa) AND EXISTS (
        SELECT 1 FROM atenciones_mesa WHERE mesa_id=OLD.id AND estado IN ('ABIERTA','CUENTA_SOLICITADA')
    ) THEN RAISE EXCEPTION 'Mesa con atencion activa: no se puede liberar ni desactivar'; END IF;
    RETURN NEW;
END $$;
CREATE TRIGGER trg_mesa_atendida BEFORE UPDATE ON mesas FOR EACH ROW EXECUTE FUNCTION proteger_mesa_atendida();

ALTER TABLE pagos ADD COLUMN IF NOT EXISTS operacion_id UUID;
ALTER TABLE pagos ADD COLUMN IF NOT EXISTS huella_solicitud VARCHAR(64);
DO $$ BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conrelid='pagos'::regclass AND conname='chk_pago_operacion_huella') THEN
        ALTER TABLE pagos ADD CONSTRAINT chk_pago_operacion_huella CHECK (
            (operacion_id IS NULL AND huella_solicitud IS NULL)
            OR (operacion_id IS NOT NULL AND huella_solicitud IS NOT NULL AND huella_solicitud ~ '^[a-f0-9]{64}$')
        );
    END IF;
END $$;
CREATE UNIQUE INDEX IF NOT EXISTS uk_pagos_operacion_pedido ON pagos(operacion_id,pedido_id);
CREATE INDEX IF NOT EXISTS idx_pagos_metodo_referencia ON pagos(metodo_pago,upper(btrim(referencia_transaccion)));


INSERT INTO roles(nombre,descripcion) VALUES
('ADMIN','Administrador demo'),('CLIENTE','Cliente demo'),('MOZO','Mozo demo'),
('COCINERO','Cocinero demo'),('CAJERO','Cajero demo'),('REPARTIDOR','Repartidor demo');
INSERT INTO usuarios(rol_id,nombres,apellidos,email,telefono,direccion,password_hash) SELECT id,'ADMIN','Demo','admin@demo.example','000000000','Calle ficticia 123','$2a$10$laqDbIyOIAsZTao4FAruCud.xRvTvVqSQ0Eev9XUPcVyUDXxAulMO' FROM roles WHERE nombre='ADMIN';
INSERT INTO usuarios(rol_id,nombres,apellidos,email,telefono,direccion,password_hash) SELECT id,'CLIENTE','Demo','cliente@demo.example','000000000','Calle ficticia 123','$2a$10$tNCYPx64R05Fl81LA.pgXO1VabTDbCXxOCblOC/ZyNM8vJhGXXPqq' FROM roles WHERE nombre='CLIENTE';
INSERT INTO usuarios(rol_id,nombres,apellidos,email,telefono,direccion,password_hash) SELECT id,'MOZO','Demo','mozo@demo.example','000000000','Calle ficticia 123','$2a$10$t4edDYlK89N/oWt90RIeK.Xhlz9sz3MHC2bPXtUBfBnbqZWQ1TVC.' FROM roles WHERE nombre='MOZO';
INSERT INTO usuarios(rol_id,nombres,apellidos,email,telefono,direccion,password_hash) SELECT id,'COCINERO','Demo','cocinero@demo.example','000000000','Calle ficticia 123','$2a$10$W6PVt8Y8YUJDKIIRZuD/rOgjsTb/vWiP9wiuPkJqe6Gq6bkrI05DW' FROM roles WHERE nombre='COCINERO';
INSERT INTO usuarios(rol_id,nombres,apellidos,email,telefono,direccion,password_hash) SELECT id,'CAJERO','Demo','cajero@demo.example','000000000','Calle ficticia 123','$2a$10$Z6McUy1PfQmoH78705GcY.PNkeRZHfX980bTV9fxRhswB07mh/Ane' FROM roles WHERE nombre='CAJERO';
INSERT INTO usuarios(rol_id,nombres,apellidos,email,telefono,direccion,password_hash) SELECT id,'REPARTIDOR','Demo','repartidor@demo.example','000000000','Calle ficticia 123','$2a$10$elKElSqeILj3SRg58Oui5Ouzo6iJudbs2ljqN/KDNUO/f5cM65OjW' FROM roles WHERE nombre='REPARTIDOR';
INSERT INTO categorias(nombre,descripcion,orden_visual) VALUES
('Pollos','Platos ficticios de demostracion',1),('Complementos','Guarniciones demo',2),('Bebidas','Bebidas demo',3);
INSERT INTO productos(categoria_id,codigo,nombre,descripcion,precio,stock_diario,tiempo_preparacion_min)
SELECT c.id,v.codigo,v.nombre,'Producto ficticio',v.precio,100,v.minutos FROM
(VALUES ('Pollos','POL-01','Pollo entero',65.00,25),('Pollos','POL-02','Medio pollo',35.00,20),
('Complementos','COM-01','Papas familiares',15.00,10),('Complementos','COM-02','Ensalada',10.00,5),
('Bebidas','BEB-01','Chicha morada',12.00,2),('Bebidas','BEB-02','Limonada',10.00,2))
AS v(categoria,codigo,nombre,precio,minutos) JOIN categorias c ON c.nombre=v.categoria;
INSERT INTO promociones(codigo,nombre,descripcion,precio_promocional,fecha_inicio,fecha_fin) VALUES
('DEMO-FAMILIA','Combo familiar demo','Pollo entero, papas y chicha',85.00,CURRENT_DATE-1,CURRENT_DATE+365),
('DEMO-DUO','Combo duo demo','Medio pollo y limonada',40.00,CURRENT_DATE-1,CURRENT_DATE+365);
INSERT INTO promocion_productos(promocion_id,producto_id,cantidad)
SELECT pr.id,p.id,1 FROM (VALUES ('DEMO-FAMILIA','POL-01'),('DEMO-FAMILIA','COM-01'),
('DEMO-FAMILIA','BEB-01'),('DEMO-DUO','POL-02'),('DEMO-DUO','BEB-02')) v(promo,producto)
JOIN promociones pr ON pr.codigo=v.promo JOIN productos p ON p.codigo=v.producto;
INSERT INTO mesas(numero,capacidad,ubicacion)
VALUES ('M01',4,'PRIMER_PISO'),('M02',4,'PRIMER_PISO'),('M03',2,'PRIMER_PISO'),
('M04',6,'SEGUNDO_PISO'),('M05',4,'SEGUNDO_PISO'),('M06',2,'TERRAZA');
COMMIT;