-- ============================================================================
-- SCRIPT SQL 02: CARGA DE DATOS SEMILLA INICIALES (EJECUCIÓN MANUAL EN PGADMIN)
-- Base de datos destino: polleria_integral
-- Nota: Ejecutar DESPUÉS de V1__crear_esquema_inicial.sql
-- ============================================================================

-- 1. Roles del sistema
INSERT INTO roles (nombre, descripcion) VALUES
('ADMIN', 'Administrador general con acceso completo al sistema, catálogo, reportes y personal'),
('MOZO', 'Personal de salón encargado de mesas, reservas, comandas presenciales y cobros'),
('COCINERO', 'Personal de cocina y horno encargado de la preparación de pedidos en el tablero KDS'),
('REPARTIDOR', 'Motorizado encargado de la ruta y entrega de pedidos por delivery'),
('CLIENTE', 'Cliente registrado para pedidos online (delivery/recojo) y reservas de mesa')
ON CONFLICT (nombre) DO NOTHING;

-- 2. Categorías iniciales de la carta
INSERT INTO categorias (nombre, descripcion, orden_visual, activa) VALUES
('Pollos a la Brasa', 'Nuestro tradicional pollo a la brasa horneado al carbón con papas nativas y ensalada fresca', 1, TRUE),
('Parrillas y Especiales', 'Cortes selectos a la parrilla, anticuchos y churascos al carbón', 2, TRUE),
('Guarniciones', 'Porciones adicionales de papas fritas, chaufa, ensaladas y tequeños', 3, TRUE),
('Bebidas', 'Chicha morada artesanal, limonada, gaseosas y bebidas calientes', 4, TRUE),
('Postres', 'Postres tradicionales peruanos para cerrar tu comida', 5, TRUE)
ON CONFLICT (nombre) DO NOTHING;

-- 3. Productos iniciales de la carta
INSERT INTO productos (categoria_id, codigo, nombre, descripcion, precio, stock_diario, tiempo_preparacion_min, imagen_url, disponible) VALUES
(
    (SELECT id FROM categorias WHERE nombre = 'Pollos a la Brasa'),
    'BRASA-1P',
    '1 Pollo a la Brasa Clásico',
    '1 Pollo entero a la brasa + porción familiar de papas fritas + ensalada clásica + cremas de la casa',
    68.00, 50, 20,
    'https://images.unsplash.com/photo-1598515214211-89d3c73ae83b?auto=format&fit=crop&w=800&q=80',
    TRUE
),
(
    (SELECT id FROM categorias WHERE nombre = 'Pollos a la Brasa'),
    'BRASA-1/2P',
    '1/2 Pollo a la Brasa',
    'Medio pollo a la brasa + papas fritas medianas + ensalada fresca + cremas',
    38.00, 60, 15,
    'https://images.unsplash.com/photo-1532550907401-a500c9a57435?auto=format&fit=crop&w=800&q=80',
    TRUE
),
(
    (SELECT id FROM categorias WHERE nombre = 'Pollos a la Brasa'),
    'BRASA-1/4P',
    '1/4 de Pollo a la Brasa (Pecho o Pierna)',
    'Cuarto de pollo a la brasa + papas fritas personales + ensalada + cremas',
    22.00, 80, 12,
    'https://images.unsplash.com/photo-1604908176997-125f25cc6f3d?auto=format&fit=crop&w=800&q=80',
    TRUE
),
(
    (SELECT id FROM categorias WHERE nombre = 'Parrillas y Especiales'),
    'PARR-ANTICUCHO',
    'Porción de Anticuchos de Corazón',
    '2 palitos de anticucho de corazón al carbón con papas doradas, choclo y ají carretillero',
    26.00, 35, 18,
    'https://images.unsplash.com/photo-1544025162-d76694265947?auto=format&fit=crop&w=800&q=80',
    TRUE
),
(
    (SELECT id FROM categorias WHERE nombre = 'Guarniciones'),
    'GUAR-CHAUFA',
    'Porción Familiar de Arroz Chaufa Brasa',
    'Arroz chaufa al wok con trozos de pollo a la brasa, huevo y cebolla china',
    18.00, 45, 10,
    'https://images.unsplash.com/photo-1512058564366-18510be2db19?auto=format&fit=crop&w=800&q=80',
    TRUE
),
(
    (SELECT id FROM categorias WHERE nombre = 'Bebidas'),
    'BEB-CHICHA-1L',
    'Jarra de Chicha Morada Artesanal 1L',
    'Elaborada con maíz morado seleccionado, piña, membrillo, canela y clavo',
    16.00, 60, 5,
    'https://images.unsplash.com/photo-1513558161293-cdaf765ed2fd?auto=format&fit=crop&w=800&q=80',
    TRUE
),
(
    (SELECT id FROM categorias WHERE nombre = 'Bebidas'),
    'BEB-INCA-1.5L',
    'Inca Kola 1.5 Litros',
    'Gaseosa familiar de 1.5L (helada o sin helar)',
    12.00, 70, 3,
    'https://images.unsplash.com/photo-1622483767028-3f66f32aef97?auto=format&fit=crop&w=800&q=80',
    TRUE
),
(
    (SELECT id FROM categorias WHERE nombre = 'Postres'),
    'POST-PICARONES',
    'Porción de Picarones con Miel de Chancaca',
    '5 aros crocantes de zapallo y camote bañados en miel artesanal de hoja de higo',
    14.00, 30, 10,
    'https://images.unsplash.com/photo-1551024709-8f23befc6f87?auto=format&fit=crop&w=800&q=80',
    TRUE
)
ON CONFLICT (codigo) DO NOTHING;

-- 4. Promociones iniciales y su composición
INSERT INTO promociones (codigo, nombre, descripcion, precio_promocional, fecha_inicio, fecha_fin, imagen_url, activa) VALUES
(
    'PROMO-FAMILIAR',
    'Banquete Familiar Pollero',
    '1 Pollo a la Brasa Clásico + Porción Familiar de Arroz Chaufa + Jarra de Chicha Morada 1L',
    89.90,
    CURRENT_DATE - 7,
    CURRENT_DATE + 180,
    'https://images.unsplash.com/photo-1555939594-58d7cb561ad1?auto=format&fit=crop&w=800&q=80',
    TRUE
),
(
    'PROMO-DUO',
    'Combo Dúo Brasero',
    '1/2 Pollo a la Brasa + Porción de Anticuchos + Inca Kola 1.5L',
    66.90,
    CURRENT_DATE - 7,
    CURRENT_DATE + 180,
    'https://images.unsplash.com/photo-1594212699903-ec8a3eca50f5?auto=format&fit=crop&w=800&q=80',
    TRUE
)
ON CONFLICT (codigo) DO NOTHING;

INSERT INTO promocion_productos (promocion_id, producto_id, cantidad) VALUES
(
    (SELECT id FROM promociones WHERE codigo = 'PROMO-FAMILIAR'),
    (SELECT id FROM productos WHERE codigo = 'BRASA-1P'),
    1
),
(
    (SELECT id FROM promociones WHERE codigo = 'PROMO-FAMILIAR'),
    (SELECT id FROM productos WHERE codigo = 'GUAR-CHAUFA'),
    1
),
(
    (SELECT id FROM promociones WHERE codigo = 'PROMO-FAMILIAR'),
    (SELECT id FROM productos WHERE codigo = 'BEB-CHICHA-1L'),
    1
),
(
    (SELECT id FROM promociones WHERE codigo = 'PROMO-DUO'),
    (SELECT id FROM productos WHERE codigo = 'BRASA-1/2P'),
    1
),
(
    (SELECT id FROM promociones WHERE codigo = 'PROMO-DUO'),
    (SELECT id FROM productos WHERE codigo = 'PARR-ANTICUCHO'),
    1
),
(
    (SELECT id FROM promociones WHERE codigo = 'PROMO-DUO'),
    (SELECT id FROM productos WHERE codigo = 'BEB-INCA-1.5L'),
    1
)
ON CONFLICT (promocion_id, producto_id) DO NOTHING;

-- 5. Mesas del restaurante
INSERT INTO mesas (numero, capacidad, ubicacion, estado, activa) VALUES
('M-01', 4, 'PRIMER_PISO', 'DISPONIBLE', TRUE),
('M-02', 4, 'PRIMER_PISO', 'DISPONIBLE', TRUE),
('M-03', 6, 'PRIMER_PISO', 'DISPONIBLE', TRUE),
('M-04', 2, 'PRIMER_PISO', 'DISPONIBLE', TRUE),
('M-05', 8, 'SEGUNDO_PISO', 'DISPONIBLE', TRUE),
('M-06', 6, 'SEGUNDO_PISO', 'DISPONIBLE', TRUE),
('M-07', 4, 'TERRAZA', 'DISPONIBLE', TRUE),
('M-08', 10, 'SEGUNDO_PISO', 'DISPONIBLE', TRUE)
ON CONFLICT (numero) DO NOTHING;

-- 6. Usuarios iniciales por cada rol (Hash BCrypt de 'password')
INSERT INTO usuarios (rol_id, nombres, apellidos, dni, email, telefono, direccion, password_hash, activo) VALUES
(
    (SELECT id FROM roles WHERE nombre = 'ADMIN'),
    'Carlos', 'Mendoza Vargas', '44102030', 'admin@polleria.com', '999111222',
    'Av. Principal 100, Lima',
    '$2a$10$pE84Ny3gIHUbcz2Eh.q3ZOPbRSMQ9giay0OHwPdCq9WQOcCpSV6LG', TRUE
),
(
    (SELECT id FROM roles WHERE nombre = 'MOZO'),
    'Luis', 'Paredes Soto', '46203040', 'mozo@polleria.com', '999222333',
    'Jr. Los Olivos 240, Lima',
    '$2a$10$pE84Ny3gIHUbcz2Eh.q3ZOPbRSMQ9giay0OHwPdCq9WQOcCpSV6LG', TRUE
),
(
    (SELECT id FROM roles WHERE nombre = 'COCINERO'),
    'Roberto', 'Huamán Quispe', '41506070', 'cocina@polleria.com', '999333444',
    'Av. Las Brasas 320, Lima',
    '$2a$10$pE84Ny3gIHUbcz2Eh.q3ZOPbRSMQ9giay0OHwPdCq9WQOcCpSV6LG', TRUE
),
(
    (SELECT id FROM roles WHERE nombre = 'REPARTIDOR'),
    'Jorge', 'Rojas Chávez', '48708090', 'delivery@polleria.com', '999444555',
    'Calle San Martín 510, Lima',
    '$2a$10$pE84Ny3gIHUbcz2Eh.q3ZOPbRSMQ9giay0OHwPdCq9WQOcCpSV6LG', TRUE
),
(
    (SELECT id FROM roles WHERE nombre = 'CLIENTE'),
    'María', 'Torres Gómez', '72103050', 'cliente@polleria.com', '999555666',
    'Av. Arequipa 1450 Dpto 302, Lince',
    '$2a$10$pE84Ny3gIHUbcz2Eh.q3ZOPbRSMQ9giay0OHwPdCq9WQOcCpSV6LG', TRUE
)
ON CONFLICT (email) DO NOTHING;
