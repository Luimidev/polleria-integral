import { ApiClient } from '/shared/js/api-client.js';
import { AuthGuard } from '/shared/js/auth-guard.js';
import { UI } from '/shared/js/ui-components.js';

const METADATOS_SECCIONES = {
    dashboard: {
        titulo: 'Dashboard General',
        subtitulo: 'Indicadores operativos en tiempo real de Pollería Fusión 4 Sabores'
    },
    categorias: {
        titulo: 'Gestión de Categorías',
        subtitulo: 'Familias de platos y orden de presentación en la carta'
    },
    productos: {
        titulo: 'Gestión de Productos',
        subtitulo: 'Catálogo de platos, precios, disponibilidad y stock diario'
    },
    promociones: {
        titulo: 'Gestión de Promociones',
        subtitulo: 'Combos especiales y ofertas vigentes para clientes'
    },
    pedidos: {
        titulo: 'Supervisión de Pedidos',
        subtitulo: 'Monitoreo de órdenes en salón, delivery y recojo en tienda'
    },
    'mesas-reservas': {
        titulo: 'Mesas y Reservas',
        subtitulo: 'Disponibilidad de salón principal, terraza y reservas agendadas'
    },
    personal: {
        titulo: 'Gestión de Personal',
        subtitulo: 'Cuentas de usuarios y asignación de roles operativos'
    },
    reportes: {
        titulo: 'Reportes de Gestión',
        subtitulo: 'Consolidado de ventas cobradas y actividad operativa'
    }
};

const estadoAdmin = {
    sesion: null,
    seccionActiva: 'dashboard',
    cargando: false,
    categorias: [],
    categoriaEditandoId: null,
    categoriasOcupadas: false,
    productos: [],
    productoEditandoId: null,
    productosOcupados: false,
    busquedaProductos: '',
    promociones: [],
    promocionEditandoId: null,
    promocionesOcupadas: false,
    busquedaPromociones: '',
    pedidos: [],
    pedidosCargando: false,
    pedidosError: '',
    pedidosActualizadoEn: null,
    pedidoDetalleId: null,
    pedidoDetalleSolicitud: 0,
    pagos: [],
    reservas: [],
    usuarios: []
};

function obtenerIniciales(nombreCompleto = '') {
    const partes = String(nombreCompleto || '').trim().split(/\s+/).filter(Boolean);
    if (partes.length === 0) return 'AD';
    if (partes.length === 1) return partes[0].slice(0, 2).toUpperCase();
    return (partes[0][0] + partes[1][0]).toUpperCase();
}

function abrirSidebarMovil() {
    const sidebar = document.getElementById('admin-sidebar');
    const backdrop = document.getElementById('admin-sidebar-backdrop');
    sidebar?.classList.remove('-translate-x-full');
    backdrop?.classList.remove('hidden');
}

function cerrarSidebarMovil() {
    const sidebar = document.getElementById('admin-sidebar');
    const backdrop = document.getElementById('admin-sidebar-backdrop');
    sidebar?.classList.add('-translate-x-full');
    backdrop?.classList.add('hidden');
}

function cambiarSeccion(seccion) {
    const clave = METADATOS_SECCIONES[seccion] ? seccion : 'dashboard';
    estadoAdmin.seccionActiva = clave;

    Object.keys(METADATOS_SECCIONES).forEach(id => {
        const panel = document.getElementById(`seccion-${id}`);
        if (panel) {
            panel.classList.toggle('hidden', id !== clave);
        }
    });

    document.querySelectorAll('.nav-admin-item').forEach(btn => {
        const activo = btn.getAttribute('data-seccion') === clave;
        if (activo) {
            btn.className = 'nav-admin-item w-full flex items-center justify-between gap-3 px-3.5 py-2.5 rounded-xl text-xs sm:text-sm font-bold transition text-left bg-[#7c6034] text-white shadow-sm';
        } else {
            btn.className = 'nav-admin-item w-full flex items-center justify-between gap-3 px-3.5 py-2.5 rounded-xl text-xs sm:text-sm font-semibold transition text-left text-[#e6dac8] hover:bg-[#38271e] hover:text-white';
        }
    });

    const meta = METADATOS_SECCIONES[clave];
    const elTitulo = document.getElementById('admin-header-titulo');
    const elSubtitulo = document.getElementById('admin-header-subtitulo');
    if (elTitulo) elTitulo.textContent = meta.titulo;
    if (elSubtitulo) elSubtitulo.textContent = meta.subtitulo;

    cerrarSidebarMovil();
    if (clave === 'mesas-reservas') cargarSalonAdmin();
    if (clave === 'personal') cargarPersonalAdmin();
    if (clave === 'reportes') iniciarReportes();
}

function pintarDatosSesionAdmin(sesion) {
    const elNombre = document.getElementById('admin-usuario-nombre');
    const elEmail = document.getElementById('admin-usuario-email');
    const elIniciales = document.getElementById('admin-usuario-iniciales');

    if (elNombre) elNombre.textContent = sesion.nombreCompleto || 'Administrador';
    if (elEmail) elEmail.textContent = sesion.email || AuthGuard.etiquetaRol(sesion.rol);
    if (elIniciales) elIniciales.textContent = obtenerIniciales(sesion.nombreCompleto);
}

async function consultarEndpointSeguro(ruta) {
    try {
        const res = await ApiClient.get(ruta);
        return Array.isArray(res?.datos) ? res.datos : [];
    } catch (_) {
        return [];
    }
}

async function cargarDatosPanelAdmin({ mostrarNotificacion = false } = {}) {
    if (salonAdmin.ocupado || personalAdmin.ocupado) return;
    if (estadoAdmin.cargando || estadoAdmin.categoriasOcupadas || estadoAdmin.productosOcupados || estadoAdmin.promocionesOcupadas || estadoAdmin.pedidosCargando) return;
    estadoAdmin.cargando = true;

    const elSync = document.getElementById('admin-indicador-sync');
    if (elSync) elSync.textContent = 'Actualizando...';

    try {
        const [categorias, productos, promociones, pedidos, pagos, reservas, usuarios] = await Promise.all([
            cargarCategorias(),
            cargarProductos(),
            cargarPromociones(),
            consultarPedidosAdmin(),
            consultarEndpointSeguro('/api/pagos'),
            consultarEndpointSeguro('/api/reservas'),
            consultarEndpointSeguro('/api/usuarios')
        ]);

        estadoAdmin.categorias = categorias;
        estadoAdmin.productos = productos;
        estadoAdmin.promociones = promociones;
        estadoAdmin.pedidos = pedidos;
        estadoAdmin.pagos = pagos;
        estadoAdmin.reservas = reservas;
        estadoAdmin.usuarios = usuarios;
        actualizarSelectorCategoriasProducto();

        renderizarIndicadoresDashboard();
        renderizarBadgesSidebar();
        renderizarTablasVistaPrevia();
        renderizarPromociones();
        renderizarPedidosAdmin();
        if (estadoAdmin.pedidoDetalleId !== null) cargarDetallePedidoAdmin(estadoAdmin.pedidoDetalleId, false);

        if (elSync) {
            const hora = new Date().toLocaleTimeString('es-PE', { hour: '2-digit', minute: '2-digit' });
            elSync.textContent = `Actualizado ${hora}`;
        }
        if (mostrarNotificacion) {
            UI.mostrarToast('Indicadores actualizados desde PostgreSQL', 'exito');
        }
    } finally {
        estadoAdmin.cargando = false;
    }
}

function renderizarBadgesSidebar() {
    const asignar = (id, valor) => {
        const el = document.getElementById(id);
        if (el) el.textContent = String(valor);
    };
    asignar('sidebar-badge-categorias', estadoAdmin.categorias.length);
    asignar('sidebar-badge-productos', estadoAdmin.productos.length);
    asignar('sidebar-badge-promociones', estadoAdmin.promociones.length);
    asignar('sidebar-badge-pedidos', estadoAdmin.pedidos.length);
    asignar('sidebar-badge-reservas', estadoAdmin.reservas.length);
    asignar('sidebar-badge-personal', estadoAdmin.usuarios.filter(u => ROLES_PERSONAL.includes(u.rol)).length);
}

function renderizarIndicadoresDashboard() {
    // 1. Indicador de Pedidos
    const totalPedidos = estadoAdmin.pedidos.length;
    const pedidosActivos = estadoAdmin.pedidos.filter(
        p => !['ENTREGADO', 'CANCELADO'].includes(p.estado)
    ).length;
    document.getElementById('kpi-pedidos-total').textContent = String(totalPedidos);
    document.getElementById('kpi-pedidos-activos').textContent = `${pedidosActivos} ${pedidosActivos === 1 ? 'activo' : 'activos'}`;

    // 2. Indicador de Ventas (basado en pagos completados reales)
    const pagosCompletados = estadoAdmin.pagos.filter(p => p.estado === 'COMPLETADO');
    const sumaVentas = pagosCompletados.reduce((acc, p) => acc + Number(p.monto || 0), 0);
    document.getElementById('kpi-ventas-total').textContent = UI.formatearMoneda(sumaVentas);
    document.getElementById('kpi-ventas-pagos').textContent = `${pagosCompletados.length} ${pagosCompletados.length === 1 ? 'transacción' : 'transacciones'}`;

    // 3. Indicador de Productos
    const totalProductos = estadoAdmin.productos.length;
    const productosDisponibles = estadoAdmin.productos.filter(
        p => p.disponible && Number(p.stockDiario ?? 0) > 0
    ).length;
    document.getElementById('kpi-productos-total').textContent = String(totalProductos);
    document.getElementById('kpi-productos-disponibles').textContent = `${productosDisponibles} disponibles`;

    // 4. Indicador de Reservas
    const totalReservas = estadoAdmin.reservas.length;
    const reservasVigentes = estadoAdmin.reservas.filter(
        r => ['PENDIENTE', 'CONFIRMADA'].includes(r.estado)
    ).length;
    document.getElementById('kpi-reservas-total').textContent = String(totalReservas);
    document.getElementById('kpi-reservas-activas').textContent = `${reservasVigentes} vigentes`;

    // Tabla de últimos pedidos en Dashboard
    const tbodyPedidos = document.getElementById('dashboard-tabla-pedidos-recientes');
    if (tbodyPedidos) {
        if (estadoAdmin.pedidos.length === 0) {
            tbodyPedidos.innerHTML = `
                <tr>
                    <td colspan="5" class="py-8 px-4 text-center text-[#8c8278]">
                        No existen pedidos registrados actualmente.
                    </td>
                </tr>
            `;
        } else {
            const recientes = estadoAdmin.pedidos.slice(0, 6);
            tbodyPedidos.innerHTML = recientes.map(p => `
                <tr class="hover:bg-[#faf6f0]/70 transition">
                    <td class="py-3 px-4 font-bold text-[#231f1d] tabular-nums">${UI.escaparHtml(p.numeroPedido)}</td>
                    <td class="py-3 px-4 text-[#665e57]">${UI.escaparHtml(p.tipoPedido)}</td>
                    <td class="py-3 px-4">
                        <span class="px-2 py-0.5 rounded-full bg-[#f3ece1] border border-[#d4c6b4] text-[10px] font-bold text-[#4a423b]">
                            ${UI.escaparHtml(p.estado)}
                        </span>
                    </td>
                    <td class="py-3 px-4">
                        <span class="text-[11px] font-bold ${p.pagadoCompletamente ? 'text-emerald-700' : 'text-amber-700'}">
                            ${p.pagadoCompletamente ? 'Pagado' : 'Pendiente'}
                        </span>
                    </td>
                    <td class="py-3 px-4 text-right font-extrabold text-[#231f1d] tabular-nums">${UI.formatearMoneda(p.total)}</td>
                </tr>
            `).join('');
        }
    }

    // Resumen de catálogo y alertas de stock en Dashboard
    const contCatalogo = document.getElementById('dashboard-resumen-catalogo');
    if (contCatalogo) {
        const categoriasActivas = estadoAdmin.categorias.filter(c => c.activa).length;
        const agotados = estadoAdmin.productos.filter(p => !p.disponible || Number(p.stockDiario ?? 0) <= 0);
        const stockBajo = estadoAdmin.productos.filter(p => p.disponible && Number(p.stockDiario ?? 0) > 0 && Number(p.stockDiario) <= 5);

        contCatalogo.innerHTML = `
            <div class="grid grid-cols-2 gap-2.5">
                <div class="p-3 rounded-xl bg-[#faf6f0] border border-[#e5dccf]">
                    <span class="text-[10px] font-bold uppercase text-[#665e57] block">Categorías activas</span>
                    <span class="text-lg font-extrabold text-[#231f1d] tabular-nums">${categoriasActivas} / ${estadoAdmin.categorias.length}</span>
                </div>
                <div class="p-3 rounded-xl bg-[#faf6f0] border border-[#e5dccf]">
                    <span class="text-[10px] font-bold uppercase text-[#665e57] block">Promos vigentes</span>
                    <span class="text-lg font-extrabold text-[#231f1d] tabular-nums">${estadoAdmin.promociones.filter(pr => pr.vigenteHoy).length}</span>
                </div>
            </div>
            <div class="pt-2 space-y-1.5">
                <p class="text-[11px] font-bold uppercase tracking-wider text-[#4a423b]">Alertas de Stock Diario</p>
                ${estadoAdmin.productos.length === 0 ? `
                    <p class="p-3 rounded-xl bg-[#faf6f0] border border-[#e5dccf] text-[#665e57]">
                        Aún no hay productos registrados en la carta.
                    </p>
                ` : (agotados.length === 0 && stockBajo.length === 0) ? `
                    <p class="p-3 rounded-xl bg-emerald-50 border border-emerald-200 text-emerald-800 font-medium">
                        Todos los productos cuentan con stock operativo suficiente.
                    </p>
                ` : `
                    <div class="space-y-1.5 max-h-40 overflow-y-auto pr-1">
                        ${agotados.map(prod => `
                            <div class="px-3 py-2 rounded-xl bg-red-50 border border-red-200 flex items-center justify-between gap-2">
                                <span class="font-semibold text-red-950 truncate">${UI.escaparHtml(prod.nombre)}</span>
                                <span class="text-[10px] font-bold uppercase px-2 py-0.5 rounded bg-red-100 text-red-800 shrink-0">Agotado (${prod.stockDiario})</span>
                            </div>
                        `).join('')}
                        ${stockBajo.map(prod => `
                            <div class="px-3 py-2 rounded-xl bg-amber-50 border border-amber-200 flex items-center justify-between gap-2">
                                <span class="font-semibold text-amber-950 truncate">${UI.escaparHtml(prod.nombre)}</span>
                                <span class="text-[10px] font-bold uppercase px-2 py-0.5 rounded bg-amber-100 text-amber-800 shrink-0">Stock: ${prod.stockDiario}</span>
                            </div>
                        `).join('')}
                    </div>
                `}
            </div>
        `;
    }
}

function renderizarTablasVistaPrevia() {
    const tbodyCategorias = document.getElementById('admin-tabla-categorias-preview');
    if (tbodyCategorias) {
        if (estadoAdmin.categorias.length === 0) {
            tbodyCategorias.innerHTML = `
                <tr>
                    <td colspan="6" class="py-8 px-4 text-center text-[#8c8278]">
                        No hay categorías para mostrar.
                    </td>
                </tr>
            `;
        } else {
            tbodyCategorias.innerHTML = estadoAdmin.categorias.map(cat => `
                <tr class="hover:bg-[#faf6f0]/70 transition">
                    <td class="py-3 px-4 font-bold text-[#665e57] tabular-nums">#${cat.id}</td>
                    <td class="py-3 px-4 font-bold text-[#231f1d]">${UI.escaparHtml(cat.nombre)}</td>
                    <td class="py-3 px-4 text-[#665e57]">${UI.escaparHtml(cat.descripcion || '—')}</td>
                    <td class="py-3 px-4 text-center font-semibold tabular-nums">${cat.ordenVisual ?? 1}</td>
                    <td class="py-3 px-4 text-center">
                        <span class="px-2.5 py-0.5 rounded-full text-[10px] font-bold ${cat.activa ? 'bg-emerald-50 text-emerald-800 border border-emerald-200' : 'bg-stone-100 text-stone-600 border border-stone-300'}">
                            ${cat.activa ? 'Activa' : 'Inactiva'}
                        </span>
                    </td>
                    <td class="py-3 px-4 text-center whitespace-nowrap">
                        <button type="button" data-categoria-editar="${cat.id}" class="px-3 py-2 rounded-lg border border-[#d4c6b4] font-bold disabled:opacity-50">Editar</button>
                        <button type="button" data-categoria-estado="${cat.id}" class="px-3 py-2 rounded-lg border border-[#d4c6b4] font-bold disabled:opacity-50">${cat.activa ? 'Desactivar' : 'Activar'}</button>
                    </td>
                </tr>
            `).join('');
        }
    }

    renderizarProductos();
}

function renderizarProductos() {
    const consulta = normalizarBusquedaProducto(estadoAdmin.busquedaProductos);
    const productos = estadoAdmin.productos.filter(prod =>
        normalizarBusquedaProducto(`${prod.codigo} ${prod.nombre} ${prod.categoriaNombre || ''}`).includes(consulta));
    const tbodyProductos = document.getElementById('admin-tabla-productos-preview');
    if (tbodyProductos) {
        if (productos.length === 0) {
            tbodyProductos.innerHTML = `
                <tr>
                    <td colspan="7" class="py-8 px-4 text-center text-[#8c8278]">
                        ${estadoAdmin.productos.length ? 'No hay productos que coincidan con la búsqueda.' : 'No hay productos para mostrar.'}
                    </td>
                </tr>
            `;
        } else {
            tbodyProductos.innerHTML = productos.map(prod => `
                <tr class="hover:bg-[#faf6f0]/70 transition">
                    <td class="py-3 px-4 font-bold text-[#7c6034] tabular-nums">${UI.escaparHtml(prod.codigo)}</td>
                    <td class="py-3 px-4 font-bold text-[#231f1d]">${UI.escaparHtml(prod.nombre)}</td>
                    <td class="py-3 px-4 text-[#665e57]">${UI.escaparHtml(prod.categoriaNombre || '—')}</td>
                    <td class="py-3 px-4 text-right font-extrabold text-[#231f1d] tabular-nums">${UI.formatearMoneda(prod.precio)}</td>
                    <td class="py-3 px-4 text-center font-bold tabular-nums">${prod.stockDiario ?? 0}</td>
                    <td class="py-3 px-4 text-center">
                        <span class="px-2.5 py-0.5 rounded-full text-[10px] font-bold ${prod.disponible ? 'bg-emerald-50 text-emerald-800 border border-emerald-200' : 'bg-red-50 text-red-800 border border-red-200'}">
                            ${prod.disponible ? 'Disponible' : 'No disponible'}
                        </span>
                    </td>
                    <td class="py-3 px-4 text-center whitespace-nowrap">
                        <button type="button" data-producto-editar="${prod.id}" ${estadoAdmin.productosOcupados ? 'disabled' : ''} class="px-3 py-2 rounded-lg border border-[#d4c6b4] font-bold disabled:opacity-50">Editar</button>
                        <button type="button" data-producto-disponibilidad="${prod.id}" ${estadoAdmin.productosOcupados ? 'disabled' : ''} class="px-3 py-2 rounded-lg border border-[#d4c6b4] font-bold disabled:opacity-50">${prod.disponible ? 'Deshabilitar' : 'Habilitar'}</button>
                    </td>
                </tr>
            `).join('');
        }
    }
}

function normalizarBusquedaProducto(texto) {
    return texto.normalize('NFD').replace(/[\u0300-\u036f]/g, '').toLocaleLowerCase('es').trim();
}

function mostrarMensajeProductos(mensaje = '') {
    const el = document.getElementById('productos-mensaje');
    el.textContent = mensaje;
    el.classList.toggle('hidden', !mensaje);
}

async function cargarProductos() {
    mostrarMensajeProductos('Cargando productos...');
    try {
        const res = await ApiClient.get('/api/productos');
        if (!Array.isArray(res?.datos)) throw new Error('Respuesta de productos no válida.');
        mostrarMensajeProductos();
        return res.datos;
    } catch (error) {
        mostrarMensajeProductos(`No se pudieron actualizar los productos. ${error.message} Use Actualizar para reintentar.`);
        return estadoAdmin.productos;
    }
}

function actualizarSelectorCategoriasProducto() {
    const selector = document.getElementById('producto-categoria');
    const seleccionado = selector.value;
    selector.replaceChildren(new Option('Seleccione una categoría', ''));
    estadoAdmin.categorias.forEach(cat => {
        selector.add(new Option(`${cat.nombre}${cat.activa ? '' : ' (inactiva)'}`, String(cat.id)));
    });
    selector.value = seleccionado;
}

function abrirFormularioProducto(producto = null) {
    if (estadoAdmin.cargando || estadoAdmin.productosOcupados || estadoAdmin.categoriasOcupadas) return;
    if (!estadoAdmin.categorias.length) {
        mostrarMensajeProductos('Se necesita una categoría registrada. Si ya existe, use Actualizar para cargarla.');
        return;
    }
    const form = document.getElementById('admin-form-producto');
    form.reset();
    actualizarSelectorCategoriasProducto();
    estadoAdmin.productoEditandoId = producto?.id ?? null;
    document.getElementById('producto-form-titulo').textContent = producto ? 'Editar producto' : 'Nuevo producto';
    const valores = {
        categoria: producto?.categoriaId ?? '', codigo: producto?.codigo ?? '',
        nombre: producto?.nombre ?? '', descripcion: producto?.descripcion ?? '',
        precio: producto?.precio ?? '', stock: producto?.stockDiario ?? 0,
        tiempo: producto?.tiempoPreparacionMin ?? 15, imagen: producto?.imagenUrl ?? ''
    };
    Object.entries(valores).forEach(([campo, valor]) => {
        document.getElementById(`producto-${campo}`).value = valor;
    });
    document.getElementById('producto-disponible').checked = producto?.disponible ?? true;
    form.classList.remove('hidden');
    document.getElementById('producto-categoria').focus();
}

function cerrarFormularioProducto() {
    document.getElementById('admin-form-producto').classList.add('hidden');
    document.getElementById('admin-form-producto').reset();
    estadoAdmin.productoEditandoId = null;
}

function bloquearProductos(ocupados) {
    estadoAdmin.productosOcupados = ocupados;
    document.getElementById('producto-form-campos').disabled = ocupados;
    document.querySelectorAll('#btn-nuevo-producto, #admin-tabla-productos-preview button').forEach(btn => {
        btn.disabled = ocupados;
    });
}

async function ejecutarCambioProducto(operacion, mensaje, cerrarFormulario = false) {
    if (estadoAdmin.cargando || estadoAdmin.productosOcupados || estadoAdmin.categoriasOcupadas || estadoAdmin.promocionesOcupadas) return;
    bloquearProductos(true);
    try {
        const res = await operacion();
        const producto = res?.datos;
        if (!producto?.id) throw new Error('No se recibió el producto actualizado. Use Actualizar para verificar el resultado.');
        estadoAdmin.productos = estadoAdmin.productos.filter(p => p.id !== producto.id).concat(producto)
            .sort((a, b) => {
                const orden = id => estadoAdmin.categorias.find(c => c.id === id)?.ordenVisual ?? 1;
                return orden(a.categoriaId) - orden(b.categoriaId) || a.nombre.localeCompare(b.nombre, 'es');
            });
        if (cerrarFormulario) cerrarFormularioProducto();
        renderizarProductos();
        renderizarBadgesSidebar();
        renderizarIndicadoresDashboard();
        mostrarMensajeProductos(mensaje);
        UI.mostrarToast(mensaje, 'exito');
    } catch (error) {
        const detalles = Object.values(error.erroresValidacion || {}).flat().join(' ');
        mostrarMensajeProductos([error.message, detalles].filter(Boolean).join(' '));
        UI.mostrarToast(error.message, 'error');
    } finally {
        bloquearProductos(false);
    }
}

async function guardarProducto(event) {
    event.preventDefault();
    const valor = campo => document.getElementById(`producto-${campo}`).value;
    ['codigo', 'nombre', 'descripcion', 'imagen'].forEach(campo => {
        const input = document.getElementById(`producto-${campo}`);
        input.value = input.value.trim();
    });
    if (!event.currentTarget.reportValidity()) return;
    const categoriaId = Number(valor('categoria'));
    if (!estadoAdmin.categorias.some(c => c.id === categoriaId)) {
        mostrarMensajeProductos('Seleccione una categoría registrada.');
        return;
    }
    const datos = {
        categoriaId, codigo: valor('codigo'), nombre: valor('nombre'), descripcion: valor('descripcion'),
        precio: Number(valor('precio')), stockDiario: Number(valor('stock')),
        tiempoPreparacionMin: Number(valor('tiempo')), imagenUrl: valor('imagen'),
        disponible: document.getElementById('producto-disponible').checked
    };
    const id = estadoAdmin.productoEditandoId;
    await ejecutarCambioProducto(
        () => id === null ? ApiClient.post('/api/productos', datos) : ApiClient.put(`/api/productos/${id}`, datos),
        id === null ? 'Producto registrado.' : 'Producto actualizado.', true
    );
}

function mostrarMensajeCategorias(mensaje = '') {
    const el = document.getElementById('categorias-mensaje');
    el.textContent = mensaje;
    el.classList.toggle('hidden', !mensaje);
}

async function cargarCategorias() {
    mostrarMensajeCategorias('Cargando categorías...');
    try {
        const res = await ApiClient.get('/api/categorias');
        if (!Array.isArray(res?.datos)) throw new Error('Respuesta de categorías no válida.');
        mostrarMensajeCategorias();
        return res.datos;
    } catch (error) {
        mostrarMensajeCategorias(`No se pudieron actualizar las categorías. ${error.message} Use Actualizar para reintentar.`);
        return estadoAdmin.categorias;
    }
}

function abrirFormularioCategoria(categoria = null) {
    if (estadoAdmin.cargando || estadoAdmin.categoriasOcupadas) return;
    estadoAdmin.categoriaEditandoId = categoria?.id ?? null;
    document.getElementById('admin-form-categoria').reset();
    document.getElementById('categoria-form-titulo').textContent = categoria ? 'Editar categoría' : 'Nueva categoría';
    document.getElementById('categoria-nombre').value = categoria?.nombre ?? '';
    document.getElementById('categoria-descripcion').value = categoria?.descripcion ?? '';
    document.getElementById('categoria-orden').value = categoria?.ordenVisual ?? 1;
    document.getElementById('categoria-activa').checked = categoria?.activa ?? true;
    document.getElementById('admin-form-categoria').classList.remove('hidden');
    document.getElementById('categoria-nombre').focus();
}

function cerrarFormularioCategoria() {
    document.getElementById('admin-form-categoria').classList.add('hidden');
    document.getElementById('admin-form-categoria').reset();
    estadoAdmin.categoriaEditandoId = null;
}

function bloquearCategorias(ocupadas) {
    estadoAdmin.categoriasOcupadas = ocupadas;
    document.getElementById('categoria-form-campos').disabled = ocupadas;
    document.querySelectorAll('#btn-nueva-categoria, #admin-tabla-categorias-preview button').forEach(btn => {
        btn.disabled = ocupadas;
    });
}

async function ejecutarCambioCategoria(operacion, mensaje, cerrarFormulario = false) {
    if (estadoAdmin.cargando || estadoAdmin.categoriasOcupadas || estadoAdmin.productosOcupados || estadoAdmin.promocionesOcupadas) return;
    bloquearCategorias(true);
    try {
        const res = await operacion();
        const categoria = res?.datos;
        if (!categoria?.id) throw new Error('No se recibió la categoría actualizada. Use Actualizar para verificar el resultado.');
        estadoAdmin.categorias = estadoAdmin.categorias.filter(c => c.id !== categoria.id).concat(categoria)
            .sort((a, b) => a.ordenVisual - b.ordenVisual || a.nombre.localeCompare(b.nombre, 'es'));
        actualizarSelectorCategoriasProducto();
        if (cerrarFormulario) cerrarFormularioCategoria();
        renderizarTablasVistaPrevia();
        renderizarBadgesSidebar();
        renderizarIndicadoresDashboard();
        mostrarMensajeCategorias(mensaje);
        UI.mostrarToast(mensaje, 'exito');
    } catch (error) {
        const detalles = Object.values(error.erroresValidacion || {}).flat().join(' ');
        mostrarMensajeCategorias([error.message, detalles].filter(Boolean).join(' '));
        UI.mostrarToast(error.message, 'error');
    } finally {
        bloquearCategorias(false);
    }
}

async function guardarCategoria(event) {
    event.preventDefault();
    const nombre = document.getElementById('categoria-nombre');
    nombre.value = nombre.value.trim();
    if (!event.currentTarget.reportValidity()) return;
    const datos = {
        nombre: nombre.value,
        descripcion: document.getElementById('categoria-descripcion').value.trim(),
        ordenVisual: Number(document.getElementById('categoria-orden').value),
        activa: document.getElementById('categoria-activa').checked
    };
    const id = estadoAdmin.categoriaEditandoId;
    await ejecutarCambioCategoria(
        () => id === null ? ApiClient.post('/api/categorias', datos) : ApiClient.put(`/api/categorias/${id}`, datos),
        id === null ? 'Categoría registrada.' : 'Categoría actualizada.', true
    );
}

function mostrarMensajePromociones(mensaje = '') {
    const el = document.getElementById('promociones-mensaje');
    el.textContent = mensaje;
    el.classList.toggle('hidden', !mensaje);
}

async function cargarPromociones() {
    mostrarMensajePromociones('Cargando promociones...');
    try {
        const res = await ApiClient.get('/api/promociones');
        if (!Array.isArray(res?.datos)) throw new Error('Respuesta de promociones no válida.');
        mostrarMensajePromociones();
        return res.datos;
    } catch (error) {
        mostrarMensajePromociones(`No se pudieron actualizar las promociones. ${error.message} Use Actualizar para reintentar.`);
        return estadoAdmin.promociones;
    }
}

function vigenciaPromocion(promocion) {
    // La vigencia efectiva la determina el backend; las fechas de calendario se muestran en Lima.
    if (promocion.vigenteHoy) return 'Vigente';
    const partes = new Intl.DateTimeFormat('en', {
        timeZone: 'America/Lima', year: 'numeric', month: '2-digit', day: '2-digit'
    }).formatToParts(new Date());
    const parte = tipo => partes.find(p => p.type === tipo).value;
    const hoy = `${parte('year')}-${parte('month')}-${parte('day')}`;
    if (promocion.fechaInicio > hoy) return 'Futura';
    if (promocion.fechaFin < hoy) return 'Vencida';
    return promocion.activa ? 'Sin vigencia confirmada' : 'Inactiva (dentro de fechas)';
}

function renderizarPromociones() {
    const consulta = normalizarBusquedaProducto(estadoAdmin.busquedaPromociones);
    const promociones = estadoAdmin.promociones.filter(p => normalizarBusquedaProducto(
        `${p.codigo} ${p.nombre} ${(p.items || []).map(i => `${i.productoCodigo} ${i.productoNombre}`).join(' ')}`
    ).includes(consulta));
    document.getElementById('admin-tabla-promociones').innerHTML = promociones.length ? promociones.map(p => `
        <tr class="hover:bg-[#faf6f0]/70 transition">
            <td class="py-3 px-4"><span class="block font-bold text-[#7c6034]">${UI.escaparHtml(p.codigo)}</span><span class="block font-bold">${UI.escaparHtml(p.nombre)}</span><span class="block text-[#665e57] break-words">${UI.escaparHtml(p.descripcion)}</span></td>
            <td class="py-3 px-4">${(p.items || []).map(i => `<div>${UI.escaparHtml(i.cantidad)} × ${UI.escaparHtml(i.productoNombre)}</div>`).join('')}</td>
            <td class="py-3 px-4 whitespace-nowrap"><div class="font-bold">Promo: ${UI.formatearMoneda(p.precioPromocional)}</div><div>Regular: ${UI.formatearMoneda(p.precioRegularReferencial)}</div><div class="text-emerald-800">Ahorro: ${UI.formatearMoneda(p.ahorroEstimado)}</div></td>
            <td class="py-3 px-4 whitespace-nowrap">${UI.escaparHtml(p.fechaInicio)}<br>al ${UI.escaparHtml(p.fechaFin)}</td>
            <td class="py-3 px-4"><span class="block font-bold ${p.activa ? 'text-emerald-800' : 'text-stone-600'}">${p.activa ? 'Activa' : 'Inactiva'}</span><span>${vigenciaPromocion(p)}</span></td>
            <td class="py-3 px-4 whitespace-nowrap">
                <button type="button" data-promocion-editar="${p.id}" ${estadoAdmin.promocionesOcupadas ? 'disabled' : ''} class="px-3 py-2 rounded-lg border border-[#d4c6b4] font-bold disabled:opacity-50">Editar</button>
                <button type="button" data-promocion-estado="${p.id}" ${estadoAdmin.promocionesOcupadas ? 'disabled' : ''} class="px-3 py-2 rounded-lg border border-[#d4c6b4] font-bold disabled:opacity-50">${p.activa ? 'Desactivar' : 'Activar'}</button>
            </td>
        </tr>`).join('') : `<tr><td colspan="6" class="py-8 px-4 text-center text-[#8c8278]">${estadoAdmin.promociones.length ? 'No hay coincidencias con la búsqueda.' : 'No hay promociones para mostrar.'}</td></tr>`;
}

function abrirFormularioPromocion(promocion = null) {
    if (estadoAdmin.cargando || estadoAdmin.promocionesOcupadas || estadoAdmin.productosOcupados) return;
    if (!estadoAdmin.productos.length && !promocion?.items?.length) {
        mostrarMensajePromociones('Se necesita al menos un producto registrado. Si ya existe, use Actualizar para cargarlo.');
        return;
    }
    const form = document.getElementById('admin-form-promocion');
    form.reset();
    estadoAdmin.promocionEditandoId = promocion?.id ?? null;
    document.getElementById('promocion-form-titulo').textContent = promocion ? 'Editar promoción' : 'Nueva promoción';
    const valores = {codigo: promocion?.codigo ?? '', nombre: promocion?.nombre ?? '',
        descripcion: promocion?.descripcion ?? '', precio: promocion?.precioPromocional ?? '',
        inicio: promocion?.fechaInicio ?? '', fin: promocion?.fechaFin ?? '', imagen: promocion?.imagenUrl ?? ''};
    Object.entries(valores).forEach(([campo, valor]) => { document.getElementById(`promocion-${campo}`).value = valor; });
    document.getElementById('promocion-fin').setCustomValidity('');
    document.getElementById('promocion-activa').checked = promocion?.activa ?? true;
    // Conservar también los componentes del detalle si el catálogo no se pudo actualizar.
    const productos = new Map(estadoAdmin.productos.map(p => [p.id, p]));
    (promocion?.items || []).forEach(i => {
        if (!productos.has(i.productoId)) productos.set(i.productoId, {
            id: i.productoId, codigo: i.productoCodigo, nombre: i.productoNombre, precio: i.productoPrecioUnitario
        });
    });
    document.getElementById('promocion-productos').innerHTML = [...productos.values()].map(p => {
        const item = promocion?.items?.find(i => i.productoId === p.id);
        return `<div class="flex flex-col sm:flex-row sm:items-center gap-2 p-3 rounded-xl border border-[#e5dccf]" data-promocion-producto="${p.id}" data-precio="${p.precio}">
            <label class="flex items-center gap-2 flex-1 text-xs"><input type="checkbox" data-promocion-seleccion ${item ? 'checked' : ''}><span>${UI.escaparHtml(p.codigo)} — ${UI.escaparHtml(p.nombre)} (${UI.formatearMoneda(p.precio)})${p.disponible === false ? ' · No disponible' : ''}</span></label>
            <label class="text-xs">Cantidad <input type="number" data-promocion-cantidad required min="1" max="2147483647" step="1" value="${item?.cantidad ?? 1}" ${item ? '' : 'disabled'} class="w-24 rounded-lg border border-[#d4c6b4] px-2 py-1"></label>
        </div>`;
    }).join('');
    actualizarResumenPromocion();
    form.classList.remove('hidden');
    document.getElementById('promocion-codigo').focus();
}

function actualizarResumenPromocion() {
    let regularCentavos = 0;
    document.querySelectorAll('[data-promocion-producto]').forEach(fila => {
        const cantidad = fila.querySelector('[data-promocion-cantidad]');
        const seleccionada = fila.querySelector('[data-promocion-seleccion]').checked;
        cantidad.disabled = !seleccionada;
        if (seleccionada) regularCentavos += Math.round(Number(fila.dataset.precio) * 100) * (Number(cantidad.value) || 0);
    });
    const precioCentavos = Math.round(Number(document.getElementById('promocion-precio').value) * 100) || 0;
    document.getElementById('promocion-resumen').textContent = `Precio regular referencial: ${UI.formatearMoneda(regularCentavos / 100)} · Ahorro estimado: ${UI.formatearMoneda(Math.max(0, regularCentavos - precioCentavos) / 100)}. Calculados con los precios actuales; el servidor confirma los importes al guardar.`;
}

function cerrarFormularioPromocion() {
    document.getElementById('admin-form-promocion').classList.add('hidden');
    document.getElementById('admin-form-promocion').reset();
    estadoAdmin.promocionEditandoId = null;
}

function bloquearPromociones(ocupadas) {
    estadoAdmin.promocionesOcupadas = ocupadas;
    document.getElementById('promocion-form-campos').disabled = ocupadas;
    document.querySelectorAll('#btn-nueva-promocion, #admin-tabla-promociones button').forEach(btn => { btn.disabled = ocupadas; });
}

async function ejecutarCambioPromocion(operacion, mensaje, cerrarFormulario = false) {
    if (estadoAdmin.cargando || estadoAdmin.promocionesOcupadas || estadoAdmin.productosOcupados || estadoAdmin.categoriasOcupadas) return;
    bloquearPromociones(true);
    try {
        const res = await operacion();
        const promocion = res?.datos;
        if (!promocion?.id) throw new Error('No se recibió la promoción actualizada. Use Actualizar para verificar el resultado.');
        estadoAdmin.promociones = estadoAdmin.promociones.filter(p => p.id !== promocion.id).concat(promocion)
            .sort((a, b) => String(b.creadoEn).localeCompare(String(a.creadoEn)));
        if (cerrarFormulario) cerrarFormularioPromocion();
        renderizarPromociones();
        renderizarBadgesSidebar();
        renderizarIndicadoresDashboard();
        mostrarMensajePromociones(mensaje);
        UI.mostrarToast(mensaje, 'exito');
    } catch (error) {
        const detalles = Object.values(error.erroresValidacion || {}).flat().join(' ');
        mostrarMensajePromociones([error.message, detalles].filter(Boolean).join(' '));
        UI.mostrarToast(error.message, 'error');
    } finally {
        bloquearPromociones(false);
    }
}

async function guardarPromocion(event) {
    event.preventDefault();
    const valor = campo => document.getElementById(`promocion-${campo}`).value;
    ['codigo', 'nombre', 'descripcion', 'imagen'].forEach(campo => {
        const input = document.getElementById(`promocion-${campo}`);
        input.value = input.value.trim();
    });
    const fin = document.getElementById('promocion-fin');
    fin.setCustomValidity(valor('fin') < valor('inicio') ? 'La fecha de fin no puede ser anterior al inicio.' : '');
    if (!event.currentTarget.reportValidity()) return;
    const items = [];
    document.querySelectorAll('[data-promocion-producto]').forEach(fila => {
        if (fila.querySelector('[data-promocion-seleccion]').checked) items.push({
            productoId: Number(fila.dataset.promocionProducto), cantidad: Number(fila.querySelector('[data-promocion-cantidad]').value)
        });
    });
    if (!items.length) {
        mostrarMensajePromociones('Seleccione al menos un producto con su cantidad.');
        document.querySelector('[data-promocion-seleccion]')?.focus();
        return;
    }
    const datos = {codigo: valor('codigo'), nombre: valor('nombre'), descripcion: valor('descripcion'),
        precioPromocional: Number(valor('precio')), fechaInicio: valor('inicio'), fechaFin: valor('fin'),
        imagenUrl: valor('imagen'), activa: document.getElementById('promocion-activa').checked, items};
    const id = estadoAdmin.promocionEditandoId;
    await ejecutarCambioPromocion(
        () => id === null ? ApiClient.post('/api/promociones', datos) : ApiClient.put(`/api/promociones/${id}`, datos),
        id === null ? 'Promoción registrada.' : 'Promoción actualizada.', true
    );
}

function nombreClientePedido(pedido) {
    return pedido.clienteNombreCompleto || pedido.nombreClienteEventual || 'Sin cliente registrado';
}

async function consultarPedidosAdmin() {
    estadoAdmin.pedidosCargando = true;
    document.getElementById('btn-actualizar-pedidos').disabled = true;
    document.getElementById('pedidos-mensaje').textContent = 'Actualizando pedidos...';
    try {
        const res = await ApiClient.get('/api/pedidos');
        if (!Array.isArray(res?.datos)) throw new Error('Respuesta de pedidos no válida.');
        estadoAdmin.pedidosError = '';
        estadoAdmin.pedidosActualizadoEn = new Date().toISOString();
        return res.datos;
    } catch (error) {
        estadoAdmin.pedidosError = `No se pudieron actualizar los pedidos. ${error.message} Use Actualizar pedidos para reintentar.`;
        return estadoAdmin.pedidos;
    } finally {
        estadoAdmin.pedidosCargando = false;
        document.getElementById('btn-actualizar-pedidos').disabled = false;
    }
}

function renderizarPedidosAdmin() {
    const estado = document.getElementById('pedidos-filtro-estado').value;
    const modalidad = document.getElementById('pedidos-filtro-modalidad').value;
    const consulta = normalizarBusquedaProducto(document.getElementById('pedidos-busqueda').value);
    const pedidos = estadoAdmin.pedidos.filter(p => (!estado || p.estado === estado)
        && (!modalidad || p.tipoPedido === modalidad)
        && normalizarBusquedaProducto(`${p.numeroPedido} ${nombreClientePedido(p)}`).includes(consulta))
        .sort((a, b) => String(b.creadoEn).localeCompare(String(a.creadoEn)));
    const ultima = estadoAdmin.pedidosActualizadoEn
        ? `Última actualización: ${UI.formatearFechaHora(estadoAdmin.pedidosActualizadoEn)}.` : '';
    document.getElementById('pedidos-mensaje').textContent = estadoAdmin.pedidosCargando ? 'Actualizando pedidos...'
        : estadoAdmin.pedidosError ? `${estadoAdmin.pedidosError} ${ultima ? `Se conservan los datos anteriores. ${ultima}` : ''}`
        : `${pedidos.length} de ${estadoAdmin.pedidos.length} pedidos. ${ultima}`;
    document.getElementById('admin-tabla-pedidos').innerHTML = pedidos.length ? pedidos.map(p => `
        <tr class="hover:bg-[#faf6f0]/70 transition">
            <td class="py-3 px-4"><span class="block font-bold text-[#7c6034]">${UI.escaparHtml(p.numeroPedido)}</span><span class="block whitespace-nowrap">${UI.escaparHtml(UI.formatearFechaHora(p.creadoEn))}</span></td>
            <td class="py-3 px-4">${UI.escaparHtml(p.tipoPedido)}</td>
            <td class="py-3 px-4"><span class="block">${UI.escaparHtml(nombreClientePedido(p))}</span><span class="block text-[#665e57]">${p.mesaNumero ? `Mesa ${UI.escaparHtml(p.mesaNumero)}` : 'Sin mesa'}</span></td>
            <td class="py-3 px-4 font-bold">${UI.escaparHtml(p.estado)}</td>
            <td class="py-3 px-4 whitespace-nowrap"><span class="block font-bold">${UI.formatearMoneda(p.total)}</span><span class="${p.pagadoCompletamente ? 'text-emerald-800' : 'text-amber-800'}">${p.pagadoCompletamente ? 'Pagado' : 'Pago pendiente'}</span></td>
            <td class="py-3 px-4"><button type="button" data-pedido-detalle="${p.id}" class="px-3 py-2 rounded-lg border border-[#d4c6b4] font-bold whitespace-nowrap">Ver detalle</button></td>
        </tr>`).join('') : `<tr><td colspan="6" class="py-8 px-4 text-center text-[#8c8278]">${estadoAdmin.pedidosCargando ? 'Cargando pedidos...' : estadoAdmin.pedidosError && !estadoAdmin.pedidosActualizadoEn ? 'No se pudo cargar el listado.' : estadoAdmin.pedidos.length ? 'No hay pedidos que coincidan con los filtros.' : 'No hay pedidos registrados.'}</td></tr>`;
}

async function actualizarPedidosAdmin() {
    if (estadoAdmin.cargando || estadoAdmin.pedidosCargando) return;
    estadoAdmin.pedidos = await consultarPedidosAdmin();
    renderizarPedidosAdmin();
    renderizarIndicadoresDashboard();
    renderizarBadgesSidebar();
    if (estadoAdmin.pedidoDetalleId !== null) await cargarDetallePedidoAdmin(estadoAdmin.pedidoDetalleId, false);
}

function cerrarDetallePedidoAdmin() {
    estadoAdmin.pedidoDetalleId = null;
    estadoAdmin.pedidoDetalleSolicitud++;
    document.getElementById('admin-detalle-pedido').classList.add('hidden');
    document.querySelector('[data-pedido-detalle]')?.focus();
}

async function cargarDetallePedidoAdmin(id, enfocar = true) {
    const solicitud = ++estadoAdmin.pedidoDetalleSolicitud;
    estadoAdmin.pedidoDetalleId = id;
    const panel = document.getElementById('admin-detalle-pedido');
    panel.classList.remove('hidden');
    const titulo = document.getElementById('pedido-detalle-titulo');
    titulo.textContent = 'Detalle del pedido';
    document.getElementById('pedido-detalle-contenido').innerHTML = '';
    document.getElementById('pedido-detalle-mensaje').textContent = 'Cargando detalle e historial...';
    if (enfocar) titulo.focus();
    const [detalle, historial] = await Promise.allSettled([
        ApiClient.get(`/api/pedidos/${id}`), ApiClient.get(`/api/pedidos/${id}/historial`)
    ]);
    // Evitar que una respuesta antigua reabra o sustituya otro pedido seleccionado.
    if (solicitud !== estadoAdmin.pedidoDetalleSolicitud) return;
    if (detalle.status === 'rejected' || !detalle.value?.datos?.id) {
        document.getElementById('pedido-detalle-mensaje').textContent = `No se pudo cargar el detalle. ${detalle.reason?.message || 'Respuesta no válida.'} Pulse Ver detalle o Actualizar pedidos para reintentar.`;
        return;
    }
    const p = detalle.value.datos;
    const historialValido = historial.status === 'fulfilled' && Array.isArray(historial.value?.datos);
    titulo.textContent = `Pedido ${p.numeroPedido}`;
    document.getElementById('pedido-detalle-mensaje').textContent = historialValido ? 'Consulta de solo lectura.'
        : `El detalle se cargó, pero no se pudo actualizar el historial. ${historial.reason?.message || 'Respuesta no válida.'} Use Actualizar pedidos para reintentar.`;
    renderizarDetallePedidoAdmin(p, historialValido ? historial.value.datos : null);
}

function renderizarDetallePedidoAdmin(p, historial) {
    const texto = valor => UI.escaparHtml(valor ?? '—');
    const fecha = valor => texto(UI.formatearFechaHora(valor));
    const campo = (nombre, valor) => `<div><dt class="font-semibold text-[#665e57]">${nombre}</dt><dd class="break-words whitespace-pre-wrap">${texto(valor)}</dd></div>`;
    const detalles = Array.isArray(p.detalles) ? p.detalles : [];
    const pagos = Array.isArray(p.pagos) ? p.pagos : [];
    const totalPagado = pagos.filter(pg => pg.estado === 'COMPLETADO').reduce((total, pg) => total + Math.round(Number(pg.monto) * 100), 0) / 100;
    const entrega = p.entrega;
    document.getElementById('pedido-detalle-contenido').innerHTML = `
        <dl class="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-3">
            ${campo('Estado', p.estado)}${campo('Modalidad', p.tipoPedido)}${campo('Cliente', nombreClientePedido(p))}
            ${campo('Teléfono del cliente', p.clienteTelefono)}${campo('Mesa', p.mesaNumero)}${campo('Mozo', p.mozoNombreCompleto)}
            ${campo('Reserva', p.codigoReserva)}${campo('Creado', UI.formatearFechaHora(p.creadoEn))}${campo('Actualizado', UI.formatearFechaHora(p.actualizadoEn))}
        </dl>
        <div><h5 class="font-bold mb-2">Observaciones generales</h5><p class="whitespace-pre-wrap break-words">${texto(p.observacionesGenerales || 'Sin observaciones.')}</p></div>
        <div><h5 class="font-bold mb-2">Productos y promociones</h5><div class="overflow-x-auto"><table class="w-full text-left">
            <thead class="bg-[#faf6f0]"><tr><th class="p-2">Ítem</th><th class="p-2">Cantidad</th><th class="p-2">Precio unitario</th><th class="p-2">Importe</th><th class="p-2">Notas de cocina</th></tr></thead>
            <tbody class="divide-y divide-[#f3ece1]">${detalles.length ? detalles.map(d => `<tr><td class="p-2">${d.promocionId ? 'Promoción' : 'Producto'} ${texto(d.promocionCodigo || d.productoCodigo)}<br>${texto(d.descripcionItem)}</td><td class="p-2">${texto(d.cantidad)}</td><td class="p-2 whitespace-nowrap">${UI.formatearMoneda(d.precioUnitario)}</td><td class="p-2 whitespace-nowrap">${UI.formatearMoneda(d.subtotal)}</td><td class="p-2 whitespace-pre-wrap">${texto(d.notasCocina || 'Sin notas.')}</td></tr>`).join('') : '<tr><td colspan="5" class="p-3">Sin ítems disponibles.</td></tr>'}</tbody>
        </table></div></div>
        <dl class="grid grid-cols-2 sm:grid-cols-3 gap-3 rounded-xl bg-[#faf6f0] p-3">
            ${campo('Subtotal', UI.formatearMoneda(p.subtotal))}${campo('Descuento', UI.formatearMoneda(p.descuento))}${campo('Envío', UI.formatearMoneda(p.costoEnvio))}${campo('Total', UI.formatearMoneda(p.total))}${campo('Pagado (completados)', UI.formatearMoneda(totalPagado))}${campo('Saldo pendiente', UI.formatearMoneda(Math.max(0, Number(p.total) - totalPagado)))}${campo('Situación de pago', p.pagadoCompletamente ? 'Pagado' : 'Pago pendiente')}
        </dl>
        <div><h5 class="font-bold mb-2">Pagos registrados</h5>${pagos.length ? `<div class="grid grid-cols-1 lg:grid-cols-2 gap-3">${pagos.map(pg => `<dl class="grid grid-cols-1 sm:grid-cols-2 gap-2 border border-[#e5dccf] rounded-xl p-3">${campo('Método', pg.metodoPago)}${campo('Estado', pg.estado)}${campo('Monto', UI.formatearMoneda(pg.monto))}${campo('Recibido', UI.formatearMoneda(pg.montoRecibido))}${campo('Vuelto', UI.formatearMoneda(pg.vuelto))}${campo('Referencia', pg.referenciaTransaccion)}${campo('Registrado por', pg.cajeroNombreCompleto)}${campo('Fecha', UI.formatearFechaHora(pg.fechaPago))}</dl>`).join('')}</div>` : '<p class="text-[#665e57]">Sin pagos registrados.</p>'}</div>
        <div><h5 class="font-bold mb-2">Datos de entrega</h5>${entrega ? `<dl class="grid grid-cols-1 sm:grid-cols-2 gap-3">${campo('Dirección', entrega.direccionEntrega)}${campo('Referencia', entrega.referenciaDireccion)}${campo('Teléfono destinatario', entrega.telefonoDestinatario)}${campo('Estado de entrega', entrega.estadoEntrega)}${campo('Repartidor', entrega.repartidorNombreCompleto || 'Sin asignar')}${campo('Asignación', UI.formatearFechaHora(entrega.horaAsignacion))}${campo('Salida', UI.formatearFechaHora(entrega.horaSalida))}${campo('Entrega real', UI.formatearFechaHora(entrega.horaEntregaReal))}${campo('Observaciones de entrega', entrega.observacionesEntrega)}</dl>` : '<p class="text-[#665e57]">Sin datos de entrega asociados.</p>'}</div>
        <div><h5 class="font-bold mb-2">Historial de estados</h5>${historial === null ? '<p class="text-amber-800">Historial no disponible. Actualice para reintentar.</p>' : historial.length ? `<ol class="space-y-3">${[...historial].sort((a, b) => new Date(a.fechaCambio) - new Date(b.fechaCambio)).map(h => `<li class="border-l-2 border-[#7c6034] pl-3"><p class="font-bold">${texto(h.estadoAnterior || 'Inicio')} → ${texto(h.estadoNuevo)}</p><p>${fecha(h.fechaCambio)} · ${texto(h.usuarioResponsableNombre || 'Sin responsable registrado')}</p><p class="text-[#665e57] whitespace-pre-wrap break-words">${texto(h.comentario || 'Sin comentario.')}</p></li>`).join('')}</ol>` : '<p class="text-[#665e57]">Sin cambios de estado registrados.</p>'}</div>`;
}

function configurarEventosAdmin() {
    document.getElementById('btn-actualizar-pedidos').addEventListener('click', actualizarPedidosAdmin);
    ['pedidos-filtro-estado', 'pedidos-filtro-modalidad'].forEach(id => document.getElementById(id).addEventListener('change', renderizarPedidosAdmin));
    document.getElementById('pedidos-busqueda').addEventListener('input', renderizarPedidosAdmin);
    document.getElementById('btn-cerrar-detalle-pedido').addEventListener('click', cerrarDetallePedidoAdmin);
    document.getElementById('admin-tabla-pedidos').addEventListener('click', event => {
        const btn = event.target.closest('[data-pedido-detalle]');
        if (!btn) return;
        const pedido = estadoAdmin.pedidos.find(p => String(p.id) === btn.dataset.pedidoDetalle);
        if (pedido) cargarDetallePedidoAdmin(pedido.id);
    });
    document.getElementById('btn-nueva-promocion').addEventListener('click', () => abrirFormularioPromocion());
    document.getElementById('btn-cancelar-promocion').addEventListener('click', cerrarFormularioPromocion);
    document.getElementById('admin-form-promocion').addEventListener('submit', guardarPromocion);
    document.getElementById('promocion-productos').addEventListener('input', actualizarResumenPromocion);
    document.getElementById('promocion-precio').addEventListener('input', actualizarResumenPromocion);
    ['promocion-inicio', 'promocion-fin'].forEach(id => document.getElementById(id).addEventListener('input', () => {
        document.getElementById('promocion-fin').setCustomValidity('');
    }));
    document.getElementById('promociones-busqueda').addEventListener('input', event => {
        estadoAdmin.busquedaPromociones = event.target.value;
        renderizarPromociones();
    });
    document.getElementById('admin-tabla-promociones').addEventListener('click', event => {
        const btn = event.target.closest('button');
        if (!btn || estadoAdmin.cargando || estadoAdmin.promocionesOcupadas) return;
        const id = btn.dataset.promocionEditar ?? btn.dataset.promocionEstado;
        const promocion = estadoAdmin.promociones.find(p => String(p.id) === id);
        if (!promocion) return;
        if (btn.hasAttribute('data-promocion-editar')) abrirFormularioPromocion(promocion);
        else ejecutarCambioPromocion(
            () => ApiClient.patch(`/api/promociones/${promocion.id}/estado?activa=${!promocion.activa}`),
            promocion.activa ? 'Promoción desactivada.' : 'Promoción activada.', estadoAdmin.promocionEditandoId === promocion.id
        );
    });
    document.getElementById('btn-nuevo-producto').addEventListener('click', () => abrirFormularioProducto());
    document.getElementById('btn-cancelar-producto').addEventListener('click', cerrarFormularioProducto);
    document.getElementById('admin-form-producto').addEventListener('submit', guardarProducto);
    document.getElementById('productos-busqueda').addEventListener('input', event => {
        estadoAdmin.busquedaProductos = event.target.value;
        renderizarProductos();
    });
    document.getElementById('admin-tabla-productos-preview').addEventListener('click', async event => {
        const btn = event.target.closest('button');
        if (!btn || estadoAdmin.cargando || estadoAdmin.productosOcupados || estadoAdmin.categoriasOcupadas) return;
        const id = btn.dataset.productoEditar ?? btn.dataset.productoDisponibilidad;
        const producto = estadoAdmin.productos.find(p => String(p.id) === id);
        if (!producto) return;
        if (btn.hasAttribute('data-producto-editar')) {
            abrirFormularioProducto(producto);
        } else {
            await ejecutarCambioProducto(async () => {
                // El PATCH exige stock: consultarlo justo antes evita reenviar el del listado antiguo.
                const actual = await ApiClient.get(`/api/productos/${producto.id}`);
                if (!actual?.datos || !Number.isInteger(actual.datos.stockDiario)) {
                    throw new Error('No se pudo consultar el stock actual. Use Actualizar para reintentar.');
                }
                return ApiClient.patch(`/api/productos/${producto.id}/stock?stockDiario=${actual.datos.stockDiario}&disponible=${!producto.disponible}`);
            }, producto.disponible ? 'Producto no disponible.' : 'Producto disponible.',
            estadoAdmin.productoEditandoId === producto.id);
        }
    });
    document.getElementById('btn-nueva-categoria').addEventListener('click', () => abrirFormularioCategoria());
    document.getElementById('btn-cancelar-categoria').addEventListener('click', cerrarFormularioCategoria);
    document.getElementById('admin-form-categoria').addEventListener('submit', guardarCategoria);
    document.getElementById('admin-tabla-categorias-preview').addEventListener('click', event => {
        const btn = event.target.closest('button');
        if (!btn || estadoAdmin.cargando || estadoAdmin.categoriasOcupadas) return;
        const id = btn.dataset.categoriaEditar ?? btn.dataset.categoriaEstado;
        const categoria = estadoAdmin.categorias.find(c => String(c.id) === id);
        if (!categoria) return;
        if (btn.hasAttribute('data-categoria-editar')) {
            abrirFormularioCategoria(categoria);
        } else {
            ejecutarCambioCategoria(
                () => ApiClient.patch(`/api/categorias/${categoria.id}/estado?activa=${!categoria.activa}`),
                categoria.activa ? 'Categoría desactivada.' : 'Categoría activada.',
                estadoAdmin.categoriaEditandoId === categoria.id
            );
        }
    });
    document.querySelectorAll('.nav-admin-item').forEach(btn => {
        btn.addEventListener('click', () => {
            const destino = btn.getAttribute('data-seccion');
            cambiarSeccion(destino);
        });
    });

    document.querySelectorAll('[data-ir-seccion]').forEach(btn => {
        btn.addEventListener('click', () => {
            cambiarSeccion(btn.getAttribute('data-ir-seccion'));
        });
    });

    document.getElementById('btn-abrir-sidebar-movil')?.addEventListener('click', abrirSidebarMovil);
    document.getElementById('btn-cerrar-sidebar-movil')?.addEventListener('click', cerrarSidebarMovil);
    document.getElementById('admin-sidebar-backdrop')?.addEventListener('click', cerrarSidebarMovil);

    document.getElementById('btn-refrescar-admin')?.addEventListener('click', () => {
        if (estadoAdmin.seccionActiva === 'personal') {
            cargarPersonalAdmin();
            return;
        }
        if (estadoAdmin.seccionActiva === 'mesas-reservas') {
            cargarSalonAdmin();
            return;
        }
        if (estadoAdmin.seccionActiva === 'pedidos') {
            actualizarPedidosAdmin();
            return;
        }
        cargarDatosPanelAdmin({ mostrarNotificacion: true });
    });

    document.getElementById('btn-logout-admin')?.addEventListener('click', () => {
        AuthGuard.cerrarSesion('/login.html');
    });
}

// Gestión de salón: los estados actuales nunca se interpretan como disponibilidad futura.
const salonAdmin = { mesas: [], reservas: [], clientes: [], ocupado: false, listo: false, mesaId: null, detalleId: null };
const salonEl = id => document.getElementById(id);
const salonTexto = valor => UI.escaparHtml(String(valor ?? '—'));
const salonBoton = (accion, id, texto, estado = '') => `<button type="button" data-salon-accion="${accion}" data-id="${id}" data-estado="${estado}" class="px-3 py-2 rounded-xl border text-sm font-bold">${texto}</button>`;
const salonFecha = fecha => new Intl.DateTimeFormat('sv-SE', { timeZone: 'America/Lima', year: 'numeric', month: '2-digit', day: '2-digit' }).format(new Date(fecha));
const salonHora = fecha => new Intl.DateTimeFormat('es-PE', { timeZone: 'America/Lima', dateStyle: 'medium', timeStyle: 'short' }).format(new Date(fecha));

function bloquearSalon(valor) {
    salonAdmin.ocupado = valor;
    salonEl('admin-contenedor-mesas-reservas').setAttribute('aria-busy', String(valor));
    salonEl('admin-contenedor-mesas-reservas').querySelectorAll('button, input, select, textarea, fieldset').forEach(el => {
        el.disabled = valor;
    });
}

async function obtenerListaSalon(ruta) {
    const respuesta = await ApiClient.get(ruta);
    if (!Array.isArray(respuesta?.datos)) throw new Error('Respuesta del servidor no válida.');
    return respuesta.datos;
}

async function refrescarSalon() {
    const [mesas, reservas, clientes] = await Promise.all([
        obtenerListaSalon('/api/mesas'), obtenerListaSalon('/api/reservas'),
        obtenerListaSalon('/api/usuarios?rol=CLIENTE')
    ]);
    salonAdmin.mesas = mesas;
    salonAdmin.reservas = reservas;
    salonAdmin.clientes = clientes.filter(c => c.rol === 'CLIENTE' && c.activo);
    salonAdmin.listo = true;
    estadoAdmin.reservas = reservas;
    const filtro = salonEl('mr-reserva-mesa');
    const seleccion = filtro.value;
    filtro.innerHTML = '<option value="">Todas</option>' + mesas.map(m => `<option value="${m.id}">${salonTexto(m.numero)}</option>`).join('');
    filtro.value = seleccion;
    renderizarSalon();
    renderizarIndicadoresDashboard();
    renderizarBadgesSidebar();
}

async function cargarSalonAdmin() {
    if (salonAdmin.ocupado) return;
    bloquearSalon(true);
    salonEl('mr-mensaje').textContent = 'Cargando mesas, reservas y clientes...';
    try {
        await refrescarSalon();
        salonEl('mr-mensaje').textContent = 'Salón actualizado. Horarios mostrados en hora de Lima.';
    } catch (error) {
        salonEl('mr-mensaje').textContent = `No se pudo actualizar el salón. ${error.message} Pulse Actualizar salón para reintentar. Los datos anteriores pueden estar desactualizados.`;
    } finally { bloquearSalon(false); }
}

async function ejecutarOperacionSalon(operacion, mensaje, cerrarId) {
    if (salonAdmin.ocupado || estadoAdmin.cargando) return;
    bloquearSalon(true);
    salonEl('mr-mensaje').textContent = 'Guardando cambios...';
    let guardado = false;
    try {
        await operacion();
        guardado = true;
        if (cerrarId) salonEl(cerrarId).hidden = true;
        UI.mostrarToast(mensaje, 'exito');
        await refrescarSalon();
        salonEl('mr-mensaje').textContent = mensaje;
    } catch (error) {
        const mensajeError = guardado
            ? `El cambio se guardó, pero no se pudieron actualizar los datos. ${error.message} Pulse Actualizar salón; no repita el registro.`
            : `No se guardó el cambio. ${error.message}`;
        salonEl('mr-mensaje').textContent = mensajeError;
        UI.mostrarToast(mensajeError, 'error');
    } finally { bloquearSalon(false); }
}

function renderizarSalon() {
    const estado = salonEl('mr-mesa-estado').value;
    const activa = salonEl('mr-mesa-activa').value;
    const mesas = salonAdmin.mesas.filter(m => (!estado || m.estado === estado) && (!activa || String(m.activa) === activa));
    salonEl('mr-lista-mesas').innerHTML = mesas.map(renderizarGestionMesa).join('') || '<p>No hay mesas para estos filtros.</p>';
    renderizarPlanoMesas(mesas);
    const busqueda = salonEl('mr-reserva-busqueda').value.trim().toLocaleLowerCase('es');
    const fecha = salonEl('mr-reserva-fecha').value;
    const mesa = salonEl('mr-reserva-mesa').value;
    const filtroEstado = salonEl('mr-reserva-estado').value;
    const reservas = salonAdmin.reservas.filter(r => (!busqueda || `${r.codigoReserva} ${r.clienteNombreCompleto} ${r.clienteTelefono || ''}`.toLocaleLowerCase('es').includes(busqueda))
        && (!fecha || salonFecha(r.fechaHoraReserva) === fecha) && (!mesa || String(r.mesaId) === mesa) && (!filtroEstado || r.estado === filtroEstado));
    salonEl('mr-lista-reservas').innerHTML = reservas.map(r => {
        const abierta = ['PENDIENTE', 'CONFIRMADA'].includes(r.estado);
        return `<article class="border rounded-xl p-4 space-y-3"><h4 class="font-bold">${salonTexto(r.codigoReserva)} · ${salonTexto(r.estado)}</h4>
            <p>${salonTexto(r.clienteNombreCompleto)} · Mesa ${salonTexto(r.mesaNumero)}</p><p>${salonTexto(salonHora(r.fechaHoraReserva))} · ${r.cantidadPersonas} personas</p>
            <div class="flex flex-wrap gap-2">${salonBoton('detalle', r.id, 'Ver detalle')}
            ${r.estado === 'PENDIENTE' ? salonBoton('estado-reserva', r.id, 'Confirmar', 'CONFIRMADA') : ''}
            ${abierta ? salonBoton('estado-reserva', r.id, 'Cancelar', 'CANCELADA') + salonBoton('estado-reserva', r.id, 'Inasistencia', 'NO_SHOW') + salonBoton('estado-reserva', r.id, 'Completar', 'COMPLETADA') : ''}</div></article>`;
    }).join('') || '<p>No hay reservas para estos filtros.</p>';
    if (salonAdmin.detalleId !== null) mostrarDetalleSalon(salonAdmin.detalleId, false);
}

function renderizarGestionMesa(m) {
    return `<article class="border rounded-xl p-4 space-y-3">
        <h4 class="font-bold">Mesa ${salonTexto(m.numero)} · ${salonTexto(m.capacidad)} personas</h4>
        <p>${salonTexto(m.ubicacion)} · ${salonTexto(m.estado)} · ${m.activa ? 'Activa' : 'Inactiva'}</p>
        <div class="flex flex-wrap gap-2">${salonBoton('editar-mesa', m.id, 'Editar')}${salonBoton('activar-mesa', m.id, m.activa ? 'Desactivar' : 'Activar')}</div>
        <label class="block text-sm">Cambiar estado<select data-mesa-cambio="${m.id}" class="p-2 ml-2">${['DISPONIBLE', 'OCUPADA', 'RESERVADA', 'MANTENIMIENTO'].map(e => `<option ${e === m.estado ? 'selected' : ''}>${e}</option>`).join('')}</select></label>
        <p class="text-xs text-[#665e57]">El servidor impide desactivar o liberar mesas con pedidos activos.</p>
    </article>`;
}

function mostrarDetalleSalon(id, enfocar = true) {
    const r = salonAdmin.reservas.find(r => String(r.id) === String(id));
    if (!r) { salonEl('mr-detalle').hidden = true; return; }
    salonAdmin.detalleId = r.id;
    const campos = [['Código', r.codigoReserva], ['Estado', r.estado], ['Cliente', r.clienteNombreCompleto], ['Teléfono', r.clienteTelefono], ['Mesa', r.mesaNumero], ['Ubicación', r.mesaUbicacion], ['Fecha y hora (Lima)', salonHora(r.fechaHoraReserva)], ['Duración (min)', r.duracionEstimadaMin], ['Personas', r.cantidadPersonas], ['Observaciones', r.observaciones]];
    salonEl('mr-detalle-contenido').innerHTML = `<dl class="grid sm:grid-cols-2 gap-3">${campos.map(([etiqueta, valor]) => `<div><dt class="font-bold">${etiqueta}</dt><dd class="whitespace-pre-wrap break-words">${salonTexto(valor)}</dd></div>`).join('')}</dl>`;
    salonEl('mr-detalle').hidden = false;
    if (enfocar) salonEl('mr-detalle').scrollIntoView({ behavior: 'smooth', block: 'nearest' });
}

function abrirMesaSalon(mesa = null) {
    const form = salonEl('mr-form-mesa');
    form.reset();
    salonAdmin.mesaId = mesa?.id ?? null;
    salonEl('mr-mesa-titulo').textContent = mesa ? 'Editar mesa' : 'Registrar mesa';
    if (mesa) ['numero', 'capacidad', 'ubicacion', 'estado'].forEach(campo => { form.elements[campo].value = mesa[campo]; });
    form.hidden = false;
    form.elements.numero.focus();
}

function configurarSalonAdmin() {
    document.querySelectorAll('[data-mr-tab]').forEach(btn => btn.addEventListener('click', () => {
        document.querySelectorAll('[data-mr-tab]').forEach(tab => tab.setAttribute('aria-selected', String(tab === btn)));
        ['mesas', 'reservas'].forEach(tab => { salonEl(`mr-${tab}`).hidden = tab !== btn.dataset.mrTab; });
    }));
    document.querySelectorAll('[data-mr-tab]').forEach(btn => btn.addEventListener('keydown', event => {
        if (!['ArrowLeft', 'ArrowRight', 'Home', 'End'].includes(event.key)) return;
        event.preventDefault();
        const tab = event.key === 'Home' ? 'mesas' : event.key === 'End' ? 'reservas' : btn.dataset.mrTab === 'mesas' ? 'reservas' : 'mesas';
        salonEl(`mr-tab-${tab}`).click();
        salonEl(`mr-tab-${tab}`).focus();
    }));
    document.querySelectorAll('[data-mr-cerrar]').forEach(btn => btn.addEventListener('click', () => {
        salonEl(btn.dataset.mrCerrar).hidden = true;
        if (btn.dataset.mrCerrar === 'mr-detalle') salonAdmin.detalleId = null;
    }));
    ['mr-mesa-estado', 'mr-mesa-activa', 'mr-reserva-fecha', 'mr-reserva-mesa', 'mr-reserva-estado'].forEach(id => salonEl(id).addEventListener('change', renderizarSalon));
    salonEl('mr-reserva-busqueda').addEventListener('input', renderizarSalon);
    salonEl('mr-actualizar').addEventListener('click', cargarSalonAdmin);
    salonEl('mr-nueva-mesa').addEventListener('click', () => {
        if (salonAdmin.listo) abrirMesaSalon();
        else salonEl('mr-mensaje').textContent = 'Actualice el salón antes de registrar una mesa.';
    });
    salonEl('mr-nueva-reserva').addEventListener('click', () => {
        if (!salonAdmin.listo) { salonEl('mr-mensaje').textContent = 'Actualice el salón antes de registrar una reserva.'; return; }
        const form = salonEl('mr-form-reserva');
        form.reset();
        form.elements.clienteId.innerHTML = '<option value="">Seleccione cliente</option>' + salonAdmin.clientes.map(c => `<option value="${c.id}">${salonTexto(c.nombreCompleto)} · ${salonTexto(c.email)}</option>`).join('');
        form.elements.mesaId.innerHTML = '<option value="">Seleccione mesa</option>' + salonAdmin.mesas.filter(m => m.activa && m.estado !== 'MANTENIMIENTO').map(m => `<option value="${m.id}">Mesa ${salonTexto(m.numero)} · ${m.capacidad} personas · Estado actual: ${salonTexto(m.estado)}</option>`).join('');
        form.hidden = false;
        form.elements.clienteId.focus();
        if (!salonAdmin.clientes.length) salonEl('mr-mensaje').textContent = 'No hay clientes activos registrados para seleccionar.';
    });
    salonEl('mr-form-mesa').addEventListener('submit', event => {
        event.preventDefault();
        const form = event.currentTarget;
        const numero = form.elements.numero.value.trim();
        const ubicacion = form.elements.ubicacion.value.trim();
        if (!numero || !ubicacion) { UI.mostrarToast('Complete número y ubicación sin usar solo espacios.', 'error'); return; }
        const id = salonAdmin.mesaId;
        const anterior = salonAdmin.mesas.find(m => m.id === id);
        if (anterior?.activa === false && form.elements.estado.value === 'OCUPADA') { UI.mostrarToast('Active la mesa antes de ocuparla.', 'error'); return; }
        const payload = { numero, capacidad: Number(form.elements.capacidad.value), ubicacion, estado: form.elements.estado.value, activa: anterior?.activa ?? true };
        ejecutarOperacionSalon(() => id === null ? ApiClient.post('/api/mesas', payload) : ApiClient.put(`/api/mesas/${id}`, payload), 'Mesa guardada.', 'mr-form-mesa');
    });
    salonEl('mr-form-reserva').addEventListener('submit', event => {
        event.preventDefault();
        const form = event.currentTarget;
        const mesaId = Number(form.elements.mesaId.value);
        const clienteId = Number(form.elements.clienteId.value);
        const mesa = salonAdmin.mesas.find(m => m.id === mesaId);
        const personas = Number(form.elements.personas.value);
        const fechaHoraReserva = `${form.elements.fecha.value}:00-05:00`;
        if (!salonAdmin.clientes.some(c => c.id === clienteId) || !mesa?.activa || mesa.estado === 'MANTENIMIENTO') { UI.mostrarToast('Seleccione un cliente y una mesa operativa.', 'error'); return; }
        if (!Number.isInteger(personas) || personas < 1 || personas > mesa.capacidad) { UI.mostrarToast(`La mesa admite entre 1 y ${mesa.capacidad} personas.`, 'error'); return; }
        if (!Number.isFinite(Date.parse(fechaHoraReserva)) || Date.parse(fechaHoraReserva) < Date.now()) { UI.mostrarToast('Seleccione una fecha y hora futura en hora de Lima.', 'error'); return; }
        const payload = { clienteId, mesaId, cantidadPersonas: personas, fechaHoraReserva, duracionEstimadaMin: Number(form.elements.duracion.value), observaciones: form.elements.observaciones.value.trim() || null };
        ejecutarOperacionSalon(() => ApiClient.post('/api/reservas', payload), 'Reserva registrada y confirmada.', 'mr-form-reserva');
    });
    salonEl('admin-contenedor-mesas-reservas').addEventListener('click', async event => {
        const btn = event.target.closest('[data-salon-accion]');
        if (!btn || salonAdmin.ocupado || estadoAdmin.cargando) return;
        const id = Number(btn.dataset.id);
        const accion = btn.dataset.salonAccion;
        if (accion === 'detalle') { mostrarDetalleSalon(id); return; }
        const mesa = salonAdmin.mesas.find(m => m.id === id);
        if (accion === 'editar-mesa' && mesa) { abrirMesaSalon(mesa); return; }
        if (accion === 'activar-mesa' && mesa) {
            const activar = !mesa.activa;
            if (!window.confirm(`${activar ? 'Activar' : 'Desactivar'} mesa ${mesa.numero}?`)) return;
            ejecutarOperacionSalon(async () => {
                const respuesta = await ApiClient.get(`/api/mesas/${id}`);
                const actual = respuesta?.datos;
                if (!actual) throw new Error('No se pudo consultar la mesa actual.');
                return ApiClient.put(`/api/mesas/${id}`, { numero: actual.numero, capacidad: actual.capacidad, ubicacion: actual.ubicacion, activa: activar });
            }, activar ? 'Mesa activada.' : 'Mesa desactivada.');
        } else if (accion === 'estado-reserva') {
            const estado = btn.dataset.estado;
            const advertencia = estado === 'COMPLETADA'
                ? 'Completar indica que el cliente ya está en mesa y la dejará OCUPADA. Esta acción es final e impedirá asociar posteriormente esta reserva a un pedido con el backend actual. ¿Desea continuar?'
                : `¿Cambiar la reserva a ${estado}?`;
            if (!window.confirm(advertencia)) return;
            ejecutarOperacionSalon(() => ApiClient.patch(`/api/reservas/${id}/estado`, { estado }), 'Estado de reserva actualizado.');
        }
    });
    salonEl('mr-mesas').addEventListener('change', event => {
        const select = event.target.closest('[data-mesa-cambio]');
        if (!select || salonAdmin.ocupado || estadoAdmin.cargando) return;
        const mesa = salonAdmin.mesas.find(m => String(m.id) === select.dataset.mesaCambio);
        if (!mesa || select.value === mesa.estado) return;
        const estado = select.value;
        if (!mesa.activa && estado === 'OCUPADA') { select.value = mesa.estado; UI.mostrarToast('Active la mesa antes de ocuparla.', 'error'); return; }
        select.value = mesa.estado;
        ejecutarOperacionSalon(() => ApiClient.patch(`/api/mesas/${mesa.id}/estado`, { estado }), 'Estado de mesa actualizado.');
    });
}

// La geometría del plano es local; las entidades y sus estados siempre vienen de la API.
const PLANO_CLAVE = 'polleria_admin_plano_v1';
const PLANO_COLUMNAS = 12;
const PLANO_FILA = 52;
const PLANO_TIPOS = { pasillo: [2, 3, 'Pasillo'], pared: [1, 3, 'Pared'], entrada: [2, 1, 'Entrada'], cocina: [3, 2, 'Cocina'], caja: [2, 1, 'Caja'] };
const planoMesas = { guardado: null, borrador: null, seleccionado: null, arrastre: null, vista: 'plano' };
const copiarPlano = items => items.map(item => ({ ...item }));
const itemsPlano = () => planoMesas.borrador ?? planoMesas.guardado ?? [];
const filasPlano = items => Math.max(8, ...items.map(i => i.y + i.h + 1));
const chocaPlano = (a, b) => a.x < b.x + b.w && a.x + a.w > b.x && a.y < b.y + b.h && a.y + a.h > b.y;
const cabePlano = (item, items, filas = Infinity) => item.x >= 0 && item.y >= 0 && item.x + item.w <= PLANO_COLUMNAS && item.y + item.h <= filas && !items.some(otro => otro.key !== item.key && chocaPlano(item, otro));

function ubicarPlano(item, items) {
    // Siempre hay una fila libre después del último objeto; no se ocultan mesas por falta de espacio.
    const limite = filasPlano(items);
    for (let y = 0; y <= limite; y++) {
        for (let x = 0; x <= PLANO_COLUMNAS - item.w; x++) {
            const candidato = { ...item, x, y };
            if (cabePlano(candidato, items)) return candidato;
        }
    }
    return { ...item, x: 0, y: limite };
}

function conciliarPlano(datos, mesas) {
    const reales = new Map(mesas.map(m => [String(m.id), m]));
    const items = [], pendientes = [], claves = new Set();
    const lista = Array.isArray(datos) ? datos : [];
    for (const dato of lista) {
        if (!dato || typeof dato !== 'object') continue;
        const esMesa = dato.tipo === 'mesa';
        if (esMesa ? !reales.has(String(dato.id)) : !Object.hasOwn(PLANO_TIPOS, dato.tipo)) continue;
        if (!esMesa && items.filter(i => i.tipo !== 'mesa').length + pendientes.filter(i => i.tipo !== 'mesa').length >= 100) continue;
        const key = esMesa ? `mesa-${dato.id}` : String(dato.key || '');
        if (!/^mesa-\d+$|^visual-[a-zA-Z0-9-]+$/.test(key) || claves.has(key) || (!esMesa && !key.startsWith('visual-'))) continue;
        claves.add(key);
        const w = esMesa ? 2 : Math.min(12, Math.max(1, Number.isInteger(dato.w) ? dato.w : 2));
        const h = esMesa ? 2 : Math.min(6, Math.max(1, Number.isInteger(dato.h) ? dato.h : 1));
        const item = { key, tipo: dato.tipo, ...(esMesa ? { id: String(dato.id) } : {}), nombre: esMesa ? '' : String(dato.nombre || PLANO_TIPOS[dato.tipo][2]).slice(0, 40), w, h, x: dato.x, y: dato.y };
        if (Number.isInteger(item.x) && Number.isInteger(item.y) && item.y <= (mesas.length + Math.min(lista.length, 100) + 1) * 6 && cabePlano(item, items)) items.push(item);
        else pendientes.push(item);
    }
    pendientes.forEach(item => items.push(ubicarPlano(item, items)));
    for (const mesa of mesas) {
        const key = `mesa-${mesa.id}`;
        if (!claves.has(key)) items.push(ubicarPlano({ key, tipo: 'mesa', id: String(mesa.id), nombre: '', w: 2, h: 2 }, items));
    }
    return items;
}

function mensajePlano(texto) { salonEl('plano-mensaje').textContent = texto; }

function sincronizarPlano() {
    if (planoMesas.guardado === null) {
        let datos = [];
        try {
            const raw = localStorage.getItem(PLANO_CLAVE);
            if (!raw) mensajePlano('Distribución inicial automática. Use Editar distribución para ajustarla al restaurante y guardarla en este navegador.');
            if (raw) {
                const guardado = JSON.parse(raw);
                if (guardado.version !== 1 || !Array.isArray(guardado.items)) throw new Error('Formato inválido');
                datos = guardado.items;
            }
        } catch (_) { mensajePlano('No se pudo leer la distribución local. Se muestra una distribución automática; puede editarla y guardarla.'); }
        planoMesas.guardado = datos;
    }
    planoMesas.guardado = conciliarPlano(planoMesas.guardado, salonAdmin.mesas);
    if (planoMesas.borrador !== null) planoMesas.borrador = conciliarPlano(planoMesas.borrador, salonAdmin.mesas);
    if (!itemsPlano().some(i => i.key === planoMesas.seleccionado)) planoMesas.seleccionado = null;
}

function colorMesaPlano(mesa) {
    if (!mesa.activa || mesa.estado === 'MANTENIMIENTO') return 'inactiva';
    return ({ DISPONIBLE: 'disponible', OCUPADA: 'ocupada', RESERVADA: 'reservada' })[mesa.estado] || 'inactiva';
}

function renderizarPlanoMesas(mesasFiltradas) {
    if (!salonAdmin.listo) return;
    sincronizarPlano();
    const editando = planoMesas.borrador !== null;
    const items = itemsPlano();
    const visibles = new Set((mesasFiltradas ?? salonAdmin.mesas.filter(m => (!salonEl('mr-mesa-estado').value || m.estado === salonEl('mr-mesa-estado').value) && (!salonEl('mr-mesa-activa').value || String(m.activa) === salonEl('mr-mesa-activa').value))).map(m => String(m.id)));
    const area = salonEl('plano-area');
    area.style.height = `${filasPlano(items) * PLANO_FILA}px`;
    area.classList.toggle('plano-editando', editando);
    area.innerHTML = items.filter(i => i.tipo !== 'mesa' || editando || visibles.has(i.id)).map(item => {
        const mesa = item.tipo === 'mesa' ? salonAdmin.mesas.find(m => String(m.id) === item.id) : null;
        const nombre = mesa ? `Mesa ${mesa.numero}` : item.nombre;
        const estado = mesa ? (!mesa.activa ? 'Inactiva' : mesa.estado) : item.tipo;
        return `<button type="button" data-plano-key="${item.key}" aria-pressed="${item.key === planoMesas.seleccionado}" aria-label="${salonTexto(nombre)}: ${salonTexto(estado)}${editando ? '. Arrastre o use las flechas para mover' : ''}" class="plano-objeto ${mesa ? `plano-${colorMesaPlano(mesa)}` : `plano-visual plano-${item.tipo}`}" style="left:calc(${item.x / 12 * 100}% + 4px);top:${item.y * PLANO_FILA + 4}px;width:calc(${item.w / 12 * 100}% - 8px);height:${item.h * PLANO_FILA - 8}px" ${salonAdmin.ocupado ? 'disabled' : ''}><strong>${salonTexto(nombre)}</strong>${mesa ? `<small>${salonTexto(mesa.capacidad)} pers.</small><small class="plano-estado-texto">${salonTexto(estado)}</small>` : ''}</button>`;
    }).join('');
    salonEl('plano-panel').hidden = planoMesas.vista !== 'plano';
    salonEl('mr-lista-mesas').hidden = planoMesas.vista !== 'lista';
    salonEl('plano-vista').setAttribute('aria-pressed', String(planoMesas.vista === 'plano'));
    salonEl('plano-lista').setAttribute('aria-pressed', String(planoMesas.vista === 'lista'));
    salonEl('plano-editar').hidden = editando;
    ['plano-guardar', 'plano-descartar', 'plano-herramientas'].forEach(id => { salonEl(id).hidden = !editando; });
    salonEl('plano-modo').textContent = editando ? 'Modo Editar distribución · borrador sin guardar' : 'Modo Visualización';
    const elegido = items.find(i => i.key === planoMesas.seleccionado);
    salonEl('plano-elemento-form').hidden = !editando || !elegido || elegido.tipo === 'mesa';
    if (editando && elegido && elegido.tipo !== 'mesa') {
        salonEl('plano-nombre').value = elegido.nombre;
        salonEl('plano-ancho').value = elegido.w;
        salonEl('plano-alto').value = elegido.h;
    }
    const mesa = elegido?.tipo === 'mesa' ? salonAdmin.mesas.find(m => String(m.id) === elegido.id && visibles.has(elegido.id)) : null;
    salonEl('plano-seleccion').innerHTML = !editando && mesa ? renderizarGestionMesa(mesa) : '<p class="text-sm text-[#665e57]">Seleccione una mesa para gestionar sus datos, o active Editar distribución para organizar el plano.</p>';
    if (!items.length) area.innerHTML = '<p class="plano-vacio">No hay mesas registradas. Registre una mesa o agregue elementos en Editar distribución.</p>';
}

function moverObjetoPlano(key, x, y) {
    if (planoMesas.borrador === null || salonAdmin.ocupado) return false;
    const items = itemsPlano(), item = items.find(i => i.key === key);
    if (!item) return false;
    const candidato = { ...item, x, y };
    if (!cabePlano(candidato, items, filasPlano(items))) { mensajePlano('Movimiento rechazado: mantenga el objeto dentro del plano y sin superponerlo.'); return false; }
    Object.assign(item, candidato);
    mensajePlano('Distribución modificada. Pulse Guardar para conservarla en este navegador.');
    return true;
}

function configurarPlanoMesas() {
    const actualizar = () => renderizarPlanoMesas();
    ['plano', 'lista'].forEach(vista => salonEl(vista === 'plano' ? 'plano-vista' : 'plano-lista').addEventListener('click', () => {
        planoMesas.vista = vista; actualizar();
    }));
    salonEl('plano-editar').addEventListener('click', () => {
        if (!salonAdmin.listo || salonAdmin.ocupado) return;
        sincronizarPlano();
        planoMesas.borrador = copiarPlano(planoMesas.guardado);
        mensajePlano('Edición local: arrastre los objetos o use las flechas. Durante la edición se muestran todas las mesas, sin aplicar filtros.');
        actualizar();
    });
    salonEl('plano-guardar').addEventListener('click', () => {
        if (planoMesas.borrador === null || salonAdmin.ocupado) return;
        sincronizarPlano();
        try {
            localStorage.setItem(PLANO_CLAVE, JSON.stringify({ version: 1, items: planoMesas.borrador }));
            planoMesas.guardado = copiarPlano(planoMesas.borrador);
            planoMesas.borrador = null;
            mensajePlano('Distribución guardada en este navegador.');
            actualizar();
        } catch (_) { mensajePlano('No se pudo guardar en localStorage. El borrador sigue disponible; reintente o descarte los cambios.'); }
    });
    salonEl('plano-descartar').addEventListener('click', () => {
        planoMesas.borrador = null;
        mensajePlano('Cambios descartados. Se restauró la distribución guardada.');
        actualizar();
    });
    salonEl('plano-agregar').addEventListener('click', () => {
        if (planoMesas.borrador === null || salonAdmin.ocupado) return;
        const tipo = salonEl('plano-tipo').value;
        if (!Object.hasOwn(PLANO_TIPOS, tipo)) return;
        if (itemsPlano().filter(i => i.tipo !== 'mesa').length >= 100) { mensajePlano('El plano admite hasta 100 elementos visuales.'); return; }
        const [w, h, nombre] = PLANO_TIPOS[tipo];
        const key = `visual-${Date.now()}-${Math.random().toString(36).slice(2, 10)}`;
        planoMesas.borrador.push(ubicarPlano({ key, tipo, nombre, w, h }, itemsPlano()));
        planoMesas.seleccionado = key;
        mensajePlano('Elemento agregado al borrador. Puede moverlo, cambiar su tamaño o su nombre.');
        actualizar();
    });
    salonEl('plano-elemento-form').addEventListener('submit', event => {
        event.preventDefault();
        if (planoMesas.borrador === null || salonAdmin.ocupado) return;
        const item = itemsPlano().find(i => i.key === planoMesas.seleccionado);
        if (!item || item.tipo === 'mesa') return;
        const nombre = salonEl('plano-nombre').value.trim(), w = Number(salonEl('plano-ancho').value), h = Number(salonEl('plano-alto').value);
        if (!nombre || nombre.length > 40 || !Number.isInteger(w) || !Number.isInteger(h) || w < 1 || w > 12 || h < 1 || h > 6) { mensajePlano('Revise el nombre y las dimensiones del elemento.'); return; }
        const candidato = { ...item, nombre, w, h };
        if (!cabePlano(candidato, itemsPlano(), filasPlano(itemsPlano()))) { mensajePlano('El tamaño solicitado invade otro objeto o sale del plano. Mueva el elemento primero.'); return; }
        Object.assign(item, candidato);
        mensajePlano('Elemento actualizado en el borrador.'); actualizar();
    });
    salonEl('plano-quitar').addEventListener('click', () => {
        if (planoMesas.borrador === null || salonAdmin.ocupado) return;
        planoMesas.borrador = planoMesas.borrador.filter(i => i.key !== planoMesas.seleccionado || i.tipo === 'mesa');
        planoMesas.seleccionado = null;
        mensajePlano('Elemento visual quitado del borrador.'); actualizar();
    });
    const area = salonEl('plano-area');
    area.addEventListener('click', event => {
        const objeto = event.target.closest('[data-plano-key]');
        if (!objeto || salonAdmin.ocupado) return;
        planoMesas.seleccionado = objeto.dataset.planoKey;
        actualizar();
        area.querySelector(`[data-plano-key="${planoMesas.seleccionado}"]`)?.focus({ preventScroll: true });
    });
    area.addEventListener('pointerdown', event => {
        const objeto = event.target.closest('[data-plano-key]');
        if (!objeto || planoMesas.borrador === null || salonAdmin.ocupado || (event.pointerType === 'mouse' && event.button !== 0)) return;
        const item = itemsPlano().find(i => i.key === objeto.dataset.planoKey);
        if (!item) return;
        event.preventDefault();
        planoMesas.seleccionado = item.key;
        planoMesas.arrastre = { key: item.key, pointerId: event.pointerId, inicioX: event.clientX, inicioY: event.clientY, x: item.x, y: item.y, destinoX: item.x, destinoY: item.y };
        area.setPointerCapture(event.pointerId);
        actualizar();
    });
    area.addEventListener('pointermove', event => {
        const drag = planoMesas.arrastre;
        if (!drag || drag.pointerId !== event.pointerId) return;
        const item = itemsPlano().find(i => i.key === drag.key);
        if (!item) return;
        const rect = area.getBoundingClientRect();
        drag.destinoX = Math.max(0, Math.min(12 - item.w, drag.x + Math.round((event.clientX - drag.inicioX) / (rect.width / 12))));
        drag.destinoY = Math.max(0, Math.min(filasPlano(itemsPlano()) - item.h, drag.y + Math.round((event.clientY - drag.inicioY) / PLANO_FILA)));
        const objeto = area.querySelector(`[data-plano-key="${drag.key}"]`);
        if (objeto) {
            objeto.style.left = `calc(${drag.destinoX / 12 * 100}% + 4px)`;
            objeto.style.top = `${drag.destinoY * PLANO_FILA + 4}px`;
            objeto.classList.toggle('plano-invalido', !cabePlano({ ...item, x: drag.destinoX, y: drag.destinoY }, itemsPlano()));
        }
    });
    const terminar = event => {
        const drag = planoMesas.arrastre;
        if (!drag || drag.pointerId !== event.pointerId) return;
        planoMesas.arrastre = null;
        if (event.type === 'pointerup') moverObjetoPlano(drag.key, drag.destinoX, drag.destinoY);
        if (area.hasPointerCapture(event.pointerId)) area.releasePointerCapture(event.pointerId);
        actualizar();
        area.querySelector(`[data-plano-key="${drag.key}"]`)?.focus({ preventScroll: true });
    };
    ['pointerup', 'pointercancel', 'lostpointercapture'].forEach(tipo => area.addEventListener(tipo, terminar));
    area.addEventListener('keydown', event => {
        const objeto = event.target.closest('[data-plano-key]');
        const paso = { ArrowLeft: [-1, 0], ArrowRight: [1, 0], ArrowUp: [0, -1], ArrowDown: [0, 1] }[event.key];
        if (!objeto || !paso || planoMesas.borrador === null || salonAdmin.ocupado) return;
        event.preventDefault();
        const item = itemsPlano().find(i => i.key === objeto.dataset.planoKey);
        if (!item) return;
        planoMesas.seleccionado = item.key;
        moverObjetoPlano(item.key, item.x + paso[0], item.y + paso[1]); actualizar();
        area.querySelector(`[data-plano-key="${item.key}"]`)?.focus({ preventScroll: true });
    });
    window.addEventListener('beforeunload', event => {
        if (planoMesas.borrador === null) return;
        event.preventDefault(); event.returnValue = '';
    });
}

const ROLES_PERSONAL = ['ADMIN', 'MOZO', 'COCINERO', 'REPARTIDOR', 'CAJERO'];
const personalAdmin = { usuarios: [], roles: [], tab: 'personal', ocupado: false, listo: false, editando: null, detalleId: null };
const personalEl = id => document.getElementById(id);
const personalTexto = valor => UI.escaparHtml(String(valor ?? '—'));
const etiquetaRolPersonal = rol => rol === 'REPARTIDOR' ? 'Motorizado / Repartidor' : AuthGuard.etiquetaRol(rol);
const usuarioPropio = id => String(id) === String(estadoAdmin.sesion?.id);
const avisoSesionesPersonal = 'Las sesiones abiertas podrían conservar sus permisos hasta volver a autenticarse.';

function bloquearPersonal(valor) {
    personalAdmin.ocupado = valor;
    personalEl('admin-contenedor-personal').setAttribute('aria-busy', String(valor));
    personalEl('admin-contenedor-personal').querySelectorAll('button, input, select, textarea').forEach(el => { el.disabled = valor; });
    personalEl('personal-nuevo').disabled = valor || !personalAdmin.listo;
    personalEl('personal-form').elements.rol.disabled = valor || (personalAdmin.editando !== null && usuarioPropio(personalAdmin.editando.id));
    personalEl('personal-tabla').querySelectorAll('[data-personal-estado]').forEach(btn => {
        const usuario = personalAdmin.usuarios.find(u => String(u.id) === btn.dataset.personalEstado);
        btn.disabled = valor || (usuarioPropio(btn.dataset.personalEstado) && usuario?.activo === true);
    });
}

function errorPersonal(error) {
    return [error.message, ...Object.values(error.erroresValidacion || {})].filter(Boolean).join(' ');
}

async function listaPersonal(ruta) {
    const res = await ApiClient.get(ruta);
    if (!Array.isArray(res?.datos)) throw new Error('Respuesta de usuarios o roles no válida.');
    return res.datos;
}

async function refrescarPersonal() {
    const [usuarios, roles] = await Promise.all([listaPersonal('/api/usuarios'), listaPersonal('/api/usuarios/roles')]);
    const rolesValidos = roles.filter(r => [...ROLES_PERSONAL, 'CLIENTE'].includes(r.nombre));
    if (!rolesValidos.length) throw new Error('No hay roles disponibles para gestionar usuarios.');
    personalAdmin.usuarios = usuarios;
    personalAdmin.roles = rolesValidos;
    personalAdmin.listo = true;
    estadoAdmin.usuarios = usuarios;
    actualizarRolesPersonal();
    renderizarPersonal();
    renderizarBadgesSidebar();
}

async function cargarPersonalAdmin() {
    if (personalAdmin.ocupado) return;
    bloquearPersonal(true);
    personalEl('personal-mensaje').textContent = 'Cargando usuarios y roles...';
    try {
        await refrescarPersonal();
        personalEl('personal-mensaje').textContent = 'Usuarios actualizados.';
    } catch (error) {
        personalEl('personal-mensaje').textContent = `No se pudieron actualizar los usuarios. ${errorPersonal(error)} Reintente con Actualizar usuarios. Los datos anteriores pueden estar desactualizados.`;
    } finally { bloquearPersonal(false); }
}

function actualizarRolesPersonal() {
    const filtro = personalEl('personal-filtro-rol'), anterior = filtro.value;
    const roles = personalAdmin.roles.filter(r => personalAdmin.tab === 'personal' ? ROLES_PERSONAL.includes(r.nombre) : r.nombre === 'CLIENTE');
    filtro.innerHTML = '<option value="">Todos</option>' + roles.map(r => `<option value="${r.nombre}">${personalTexto(etiquetaRolPersonal(r.nombre))}</option>`).join('');
    filtro.value = roles.some(r => r.nombre === anterior) ? anterior : '';
}

function usuariosPersonalFiltrados() {
    const busqueda = personalEl('personal-busqueda').value.trim().toLocaleLowerCase('es');
    const rol = personalEl('personal-filtro-rol').value, activo = personalEl('personal-filtro-activo').value;
    return personalAdmin.usuarios.filter(u => (personalAdmin.tab === 'personal' ? ROLES_PERSONAL.includes(u.rol) : u.rol === 'CLIENTE')
        && (!rol || u.rol === rol) && (!activo || String(u.activo) === activo)
        && (!busqueda || `${u.nombres} ${u.apellidos} ${u.dni || ''} ${u.email}`.toLocaleLowerCase('es').includes(busqueda)));
}

function renderizarPersonal() {
    const usuarios = usuariosPersonalFiltrados();
    const boton = (atributo, u, texto, deshabilitado = false) => `<button type="button" ${atributo}="${Number(u.id)}" ${deshabilitado || personalAdmin.ocupado ? 'disabled' : ''} class="px-3 py-2 border rounded-xl text-xs font-bold">${texto}</button>`;
    personalEl('personal-tabla').innerHTML = usuarios.map(u => `<tr class="border-t border-[#e5dccf]">
        <td class="p-3"><strong>${personalTexto(u.nombres)} ${personalTexto(u.apellidos)}</strong>${usuarioPropio(u.id) ? '<span class="block text-xs">Tu cuenta</span>' : ''}<span class="block text-xs">${personalTexto(u.dni)}</span></td>
        <td class="p-3 break-words">${personalTexto(u.email)}<span class="block text-xs">${personalTexto(u.telefono)}</span></td>
        <td class="p-3">${personalTexto(etiquetaRolPersonal(u.rol))}</td><td class="p-3"><span class="personal-estado ${u.activo ? 'personal-activo' : 'personal-inactivo'}">${u.activo ? 'Activo' : 'Inactivo'}</span></td>
        <td class="p-3"><div class="flex flex-wrap gap-2">${boton('data-personal-detalle', u, 'Detalle')}${boton('data-personal-editar', u, 'Editar')}${boton('data-personal-estado', u, u.activo ? 'Desactivar' : 'Activar', usuarioPropio(u.id) && u.activo)}</div></td></tr>`).join('') || '<tr><td colspan="5" class="p-5 text-center">No hay usuarios para estos filtros.</td></tr>';
    personalEl('personal-tabla-resumen').textContent = `${personalAdmin.tab === 'personal' ? 'Personal' : 'Clientes'} · ${usuarios.length} resultados`;
    const personal = personalAdmin.usuarios.filter(u => ROLES_PERSONAL.includes(u.rol));
    const clientes = personalAdmin.usuarios.filter(u => u.rol === 'CLIENTE');
    personalEl('personal-indicadores').textContent = `Personal: ${personal.length} (${personal.filter(u => u.activo).length} activos) · Clientes: ${clientes.length} (${clientes.filter(u => u.activo).length} activos)`;
    if (personalAdmin.detalleId !== null) {
        const usuario = personalAdmin.usuarios.find(u => u.id === personalAdmin.detalleId);
        if (usuario) mostrarDetallePersonal(usuario, false);
        else personalEl('personal-detalle').hidden = true;
    }
}

function mostrarDetallePersonal(usuario, desplazar = true) {
    personalAdmin.detalleId = usuario.id;
    const campos = [['Nombres', usuario.nombres], ['Apellidos', usuario.apellidos], ['DNI / documento', usuario.dni], ['Correo', usuario.email], ['Teléfono', usuario.telefono], ['Dirección', usuario.direccion], ['Rol', etiquetaRolPersonal(usuario.rol)], ['Estado', usuario.activo ? 'Activo' : 'Inactivo'], ['Creado', UI.formatearFechaHora(usuario.creadoEn)], ['Actualizado', UI.formatearFechaHora(usuario.actualizadoEn)]];
    personalEl('personal-detalle-contenido').innerHTML = `<dl class="grid sm:grid-cols-2 gap-3">${campos.map(([nombre, valor]) => `<div><dt class="font-bold">${nombre}</dt><dd class="whitespace-pre-wrap break-words">${personalTexto(valor)}</dd></div>`).join('')}</dl>`;
    personalEl('personal-detalle').hidden = false;
    if (desplazar) personalEl('personal-detalle').scrollIntoView({ behavior: 'smooth', block: 'nearest' });
}

function cerrarFormularioPersonal() {
    personalEl('personal-form').reset();
    personalEl('personal-form').hidden = true;
    personalAdmin.editando = null;
}

function abrirFormularioPersonal(usuario = null) {
    const form = personalEl('personal-form');
    form.reset();
    personalAdmin.editando = usuario ? { ...usuario } : null;
    const roles = personalAdmin.roles.filter(r => usuario !== null || ROLES_PERSONAL.includes(r.nombre));
    form.elements.rol.innerHTML = '<option value="">Seleccione un rol</option>' + roles.map(r => `<option value="${r.nombre}">${personalTexto(etiquetaRolPersonal(r.nombre))}</option>`).join('');
    if (usuario) ['nombres', 'apellidos', 'dni', 'email', 'telefono', 'direccion', 'rol'].forEach(campo => { form.elements[campo].value = usuario[campo] ?? ''; });
    form.elements.password.required = usuario === null;
    form.elements.password.value = '';
    form.elements.rol.disabled = usuario !== null && usuarioPropio(usuario.id);
    personalEl('personal-form-titulo').textContent = usuario ? 'Editar usuario' : 'Registrar personal activo';
    personalEl('personal-password-etiqueta').textContent = usuario ? 'Nueva contraseña (opcional)' : 'Contraseña *';
    personalEl('personal-propia-nota').hidden = usuario === null || !usuarioPropio(usuario.id);
    form.hidden = false;
    form.elements.nombres.focus();
}

function validarFormularioPersonal(form, usuario) {
    const texto = campo => form.elements[campo].value.trim();
    const payload = { nombres: texto('nombres'), apellidos: texto('apellidos'), email: texto('email').toLowerCase(), telefono: texto('telefono'), dni: texto('dni') || null, direccion: texto('direccion') || null, rol: form.elements.rol.value };
    const password = form.elements.password.value;
    if (!payload.nombres || payload.nombres.length > 80 || !payload.apellidos || payload.apellidos.length > 80) throw new Error('Nombres y apellidos son obligatorios y admiten hasta 80 caracteres cada uno.');
    if (!payload.email || payload.email.length > 120 || !form.elements.email.validity.valid) throw new Error('Ingrese un correo válido de hasta 120 caracteres.');
    if (!payload.telefono || !/^[0-9+\-\s]{7,20}$/.test(payload.telefono)) throw new Error('El teléfono debe tener entre 7 y 20 caracteres: números, +, guiones o espacios.');
    if (payload.dni !== null && (payload.dni.length < 8 || payload.dni.length > 15)) throw new Error('El documento debe tener entre 8 y 15 caracteres o quedar vacío.');
    if ((payload.direccion?.length ?? 0) > 250) throw new Error('La dirección admite hasta 250 caracteres.');
    if (!personalAdmin.roles.some(r => r.nombre === payload.rol) || (!usuario && !ROLES_PERSONAL.includes(payload.rol))) throw new Error('Seleccione un rol disponible para personal.');
    if (usuario && usuarioPropio(usuario.id) && payload.rol !== usuario.rol) throw new Error('El cambio del propio rol está bloqueado en esta interfaz.');
    if ((!usuario || password !== '') && (!password.trim() || password.length < 6 || password.length > 100)) throw new Error('La contraseña debe tener entre 6 y 100 caracteres y no contener solo espacios.');
    if (password !== '') payload.password = password;
    if (!usuario) payload.activo = true;
    return payload;
}

async function ejecutarOperacionPersonal(operacion, mensaje, cerrar = false) {
    if (personalAdmin.ocupado) return;
    if (estadoAdmin.cargando) { personalEl('personal-mensaje').textContent = 'Espere a que termine la actualización general del ADMIN.'; return; }
    bloquearPersonal(true);
    personalEl('personal-mensaje').textContent = 'Guardando cambios...';
    let guardado = false;
    try {
        if (await operacion() === false) { personalEl('personal-mensaje').textContent = 'Operación cancelada.'; return; }
        guardado = true;
        if (cerrar) cerrarFormularioPersonal();
        UI.mostrarToast(mensaje, 'exito');
        await refrescarPersonal();
        personalEl('personal-mensaje').textContent = mensaje;
    } catch (error) {
        const texto = guardado ? `El cambio se guardó, pero falló la actualización del listado. ${errorPersonal(error)} Pulse Actualizar usuarios; no repita el registro.` : `No se guardó el cambio. ${errorPersonal(error)}`;
        personalEl('personal-mensaje').textContent = texto;
        UI.mostrarToast(texto, 'error');
    } finally { bloquearPersonal(false); }
}

async function cargarFichaPersonal(id, editar) {
    if (personalAdmin.ocupado) return;
    bloquearPersonal(true);
    personalEl('personal-mensaje').textContent = 'Consultando usuario...';
    try {
        const respuesta = await ApiClient.get(`/api/usuarios/${id}`);
        if (!respuesta?.datos) throw new Error('No se recibió el usuario solicitado.');
        if (editar) abrirFormularioPersonal(respuesta.datos);
        else mostrarDetallePersonal(respuesta.datos);
        personalEl('personal-mensaje').textContent = 'Usuario consultado.';
    } catch (error) { personalEl('personal-mensaje').textContent = errorPersonal(error); UI.mostrarToast(errorPersonal(error), 'error'); }
    finally { bloquearPersonal(false); }
}

function configurarPersonalAdmin() {
    document.querySelectorAll('[data-personal-tab]').forEach(tab => {
        tab.addEventListener('click', () => {
            if (personalAdmin.ocupado) return;
            personalAdmin.tab = tab.dataset.personalTab;
            cerrarFormularioPersonal();
            personalAdmin.detalleId = null;
            personalEl('personal-detalle').hidden = true;
            personalEl('personal-nuevo').hidden = personalAdmin.tab !== 'personal';
            document.querySelectorAll('[data-personal-tab]').forEach(btn => { btn.setAttribute('aria-selected', String(btn === tab)); btn.tabIndex = btn === tab ? 0 : -1; });
            personalEl('personal-panel').setAttribute('aria-labelledby', tab.id);
            actualizarRolesPersonal(); renderizarPersonal();
        });
        tab.addEventListener('keydown', event => {
            if (!['ArrowLeft', 'ArrowRight', 'Home', 'End'].includes(event.key)) return;
            event.preventDefault();
            const destino = event.key === 'Home' ? 'personal' : event.key === 'End' ? 'clientes' : personalAdmin.tab === 'personal' ? 'clientes' : 'personal';
            personalEl(`personal-tab-${destino}`).click(); personalEl(`personal-tab-${destino}`).focus();
        });
    });
    personalEl('personal-busqueda').addEventListener('input', renderizarPersonal);
    ['personal-filtro-rol', 'personal-filtro-activo'].forEach(id => personalEl(id).addEventListener('change', renderizarPersonal));
    personalEl('personal-actualizar').addEventListener('click', cargarPersonalAdmin);
    personalEl('personal-nuevo').addEventListener('click', () => { if (personalAdmin.listo && !personalAdmin.ocupado) abrirFormularioPersonal(); });
    personalEl('personal-cancelar').addEventListener('click', cerrarFormularioPersonal);
    personalEl('personal-detalle-cerrar').addEventListener('click', () => { personalAdmin.detalleId = null; personalEl('personal-detalle').hidden = true; });
    personalEl('personal-form').addEventListener('submit', event => {
        event.preventDefault();
        if (personalAdmin.ocupado) return;
        const usuario = personalAdmin.editando;
        let payload;
        try { payload = validarFormularioPersonal(event.currentTarget, usuario); }
        catch (error) { personalEl('personal-mensaje').textContent = error.message; UI.mostrarToast(error.message, 'error'); return; }
        ejecutarOperacionPersonal(async () => {
            if (!usuario) return ApiClient.post('/api/usuarios', payload);
            const respuesta = await ApiClient.get(`/api/usuarios/${usuario.id}`);
            if (!respuesta?.datos) throw new Error('No se pudo consultar el usuario actual.');
            const actual = respuesta.datos;
            if (usuarioPropio(usuario.id)) payload.rol = actual.rol;
            else if (payload.rol !== actual.rol && !window.confirm(`¿Cambiar el rol de ${actual.nombres} ${actual.apellidos} a ${etiquetaRolPersonal(payload.rol)}? ${avisoSesionesPersonal}`)) return false;
            return ApiClient.put(`/api/usuarios/${usuario.id}`, payload);
        }, usuario ? 'Usuario actualizado.' : 'Personal registrado.', true);
    });
    personalEl('personal-tabla').addEventListener('click', event => {
        const btn = event.target.closest('button');
        if (!btn || personalAdmin.ocupado) return;
        const id = Number(btn.dataset.personalDetalle ?? btn.dataset.personalEditar ?? btn.dataset.personalEstado);
        if (!personalAdmin.usuarios.some(u => u.id === id)) return;
        if (btn.hasAttribute('data-personal-detalle')) { cargarFichaPersonal(id, false); return; }
        if (btn.hasAttribute('data-personal-editar')) { cargarFichaPersonal(id, true); return; }
        if (!btn.hasAttribute('data-personal-estado') || (usuarioPropio(id) && personalAdmin.usuarios.find(u => u.id === id)?.activo)) return;
        ejecutarOperacionPersonal(async () => {
            const res = await ApiClient.get(`/api/usuarios/${id}`);
            if (!res?.datos) throw new Error('No se pudo consultar el estado actual del usuario.');
            const usuario = res.datos, activo = !usuario.activo;
            if (!activo && usuarioPropio(id)) throw new Error('La autodesactivación está bloqueada en esta interfaz.');
            if (!window.confirm(`¿${activo ? 'Activar' : 'Desactivar'} a ${usuario.nombres} ${usuario.apellidos}?${activo ? '' : ` ${avisoSesionesPersonal}`}`)) return false;
            return ApiClient.patch(`/api/usuarios/${id}/estado`, { activo });
        }, 'Estado del usuario actualizado.');
    });
}

async function inicializarAdmin() {
    const sesion = await AuthGuard.verificarRol(['ADMIN']);
    if (!sesion) return;

    estadoAdmin.sesion = sesion;
    pintarDatosSesionAdmin(sesion);
    configurarEventosAdmin();
    configurarSalonAdmin();
    configurarPlanoMesas();
    configurarPersonalAdmin();
    cambiarSeccion('dashboard');
    await cargarDatosPanelAdmin({ mostrarNotificacion: false });
}

document.addEventListener('DOMContentLoaded', inicializarAdmin);

// Etapa 2.7: caché exclusiva de reportes; nunca usa las listas tolerantes a errores del dashboard.
const reportesAdmin = { iniciado: false, datos: null, cargando: false, tab: 'resumen', actualizado: null };
const repEl = id => document.getElementById(`rep-${id}`);
const repTexto = valor => String(valor ?? '').replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' })[c]);
function repCentimos(valor) {
    const texto = String(valor);
    if (!/^\d+(?:\.\d{1,2})?$/.test(texto)) throw new Error('Importe monetario inválido en la API.');
    const [entero, decimal = ''] = texto.split('.');
    const cents = Number(entero) * 100 + Number(decimal.padEnd(2, '0'));
    if (!Number.isSafeInteger(cents)) throw new Error('Importe fuera del rango seguro.');
    return cents;
}
function repSumar(lista, valor) {
    return lista.reduce((total, item) => {
        const suma = total + valor(item);
        if (!Number.isSafeInteger(suma)) throw new Error('Total fuera del rango seguro.');
        return suma;
    }, 0);
}
const repMoneda = cents => UI.formatearMoneda(cents / 100);
function repFecha(valor) {
    const fecha = new Date(valor);
    if (!valor || Number.isNaN(fecha.getTime())) throw new Error('Fecha inválida en la API.');
    const partes = new Intl.DateTimeFormat('en-US', { timeZone: 'America/Lima', year: 'numeric', month: '2-digit', day: '2-digit' }).formatToParts(fecha);
    const parte = tipo => partes.find(p => p.type === tipo).value;
    return `${parte('year')}-${parte('month')}-${parte('day')}`;
}
function repGrupo(fecha, grupo) {
    if (grupo === 'mes') return fecha.slice(0, 7);
    if (grupo === 'semana') {
        const dia = new Date(`${fecha}T12:00:00Z`);
        dia.setUTCDate(dia.getUTCDate() - (dia.getUTCDay() + 6) % 7);
        return dia.toISOString().slice(0, 10);
    }
    return fecha;
}
function repUnicos(lista) {
    const mapa = new Map();
    for (const item of lista) {
        if (item?.id == null) throw new Error('Registro sin ID en la API.');
        const clave = String(item.id);
        if (mapa.has(clave) && JSON.stringify(mapa.get(clave)) !== JSON.stringify(item)) throw new Error('Registros contradictorios para un mismo ID.');
        mapa.set(clave, item);
    }
    return [...mapa.values()];
}
function repCalcular(datos, filtros) {
    const pedidos = repUnicos(datos.pedidos), pagos = repUnicos(datos.pagos), reservas = repUnicos(datos.reservas);
    const mapa = new Map(pedidos.map(p => [String(p.id), p]));
    const enRango = valor => { const fecha = repFecha(valor); return fecha >= filtros.desde && fecha <= filtros.hasta; };
    const coincide = p => (!filtros.tipo || p.tipoPedido === filtros.tipo) && (!filtros.estado || p.estado === filtros.estado);
    const acumulado = new Map();
    for (const pago of pagos) {
        if (pago.estado !== 'COMPLETADO') continue;
        if (!mapa.has(String(pago.pedidoId))) throw new Error(`Pago ${pago.id} sin pedido asociado en los datos descargados.`);
        repFecha(pago.fechaPago);
        const clave = String(pago.pedidoId);
        acumulado.set(clave, repSumar([acumulado.get(clave) || 0, repCentimos(pago.monto)], n => n));
    }
    const completo = p => repCentimos(p.total) > 0 && (acumulado.get(String(p.id)) || 0) >= repCentimos(p.total);
    const cohorte = pedidos.filter(p => enRango(p.creadoEn) && coincide(p));
    const vendidos = cohorte.filter(p => p.estado !== 'CANCELADO' && completo(p));
    const cobros = pagos.filter(p => p.estado === 'COMPLETADO' && mapa.get(String(p.pedidoId)).estado !== 'CANCELADO' && coincide(mapa.get(String(p.pedidoId))) && enRango(p.fechaPago) && (!filtros.metodo || p.metodoPago === filtros.metodo));
    const parciales = cobros.filter(p => !completo(mapa.get(String(p.pedidoId))));
    const total = repSumar(cobros, p => repCentimos(p.monto));
    const parcial = repSumar(parciales, p => repCentimos(p.monto));
    const montoVendidos = repSumar(vendidos, p => repCentimos(p.total));
    const ranking = campo => {
        const items = new Map();
        for (const pedido of vendidos) {
            if (!Array.isArray(pedido.detalles)) throw new Error('Faltan detalles de un pedido vendido.');
            for (const d of pedido.detalles) {
                if (d[campo] == null) continue;
                if (!Number.isSafeInteger(d.cantidad) || d.cantidad <= 0) throw new Error('Cantidad inválida en un detalle.');
                const clave = String(d[campo]);
                const fila = items.get(clave) || { nombre: `${campo === 'productoId' ? 'Producto' : 'Promoción'} #${clave} · ${d.descripcionItem}`, cantidad: 0 };
                fila.cantidad += d.cantidad; items.set(clave, fila);
            }
        }
        return [...items.values()].sort((a, b) => b.cantidad - a.cantidad);
    };
    return { cohorte, vendidos, cobros, parciales, total, parcial, ticket: vendidos.length ? Math.round(montoVendidos / vendidos.length) : null, reservas: reservas.filter(r => enRango(r.fechaHoraReserva)), productos: ranking('productoId'), promociones: ranking('promocionId') };
}
function repTabla(titulo, columnas, filas) {
    return `<div class="rep-superficie"><h4>${repTexto(titulo)}</h4><div class="rep-scroll"><table><caption class="rep-sr">${repTexto(titulo)}</caption><thead><tr>${columnas.map(c => `<th scope="col">${repTexto(c)}</th>`).join('')}</tr></thead><tbody>${filas.length ? filas.map(f => `<tr>${f.map(c => `<td>${repTexto(c)}</td>`).join('')}</tr>`).join('') : `<tr><td colspan="${columnas.length}">Sin registros para estos filtros.</td></tr>`}</tbody></table></div></div>`;
}
function repBarras(titulo, filas, moneda = false) {
    const max = Math.max(1, ...filas.map(f => f[1]));
    return `<figure class="rep-superficie"><figcaption>${repTexto(titulo)}</figcaption><p class="rep-ayuda">${moneda ? 'Importes en soles' : 'Cantidad de registros / unidades'} · cada barra identifica su valor.</p>${filas.length ? filas.map(([nombre, valor]) => `<div class="rep-barra"><div><span>${repTexto(nombre)}</span><strong>${repTexto(moneda ? repMoneda(valor) : valor)}</strong></div><div class="rep-pista"><span style="width:${valor / max * 100}%"></span></div></div>`).join('') : '<p>Sin registros para estos filtros.</p>'}</figure>`;
}
function repAgrupar(lista, clave, valor = () => 1) {
    const mapa = new Map();
    for (const item of lista) { const k = clave(item); mapa.set(k, repSumar([mapa.get(k) || 0, valor(item)], n => n)); }
    return [...mapa.entries()].sort((a, b) => a[0].localeCompare(b[0]));
}
function repLinea(filas) {
    if (!filas.length) return repBarras('Evolución de cobros', [], true);
    const max = Math.max(1, ...filas.map(f => f[1]));
    const x = i => filas.length === 1 ? 310 : 45 + i * 530 / (filas.length - 1);
    const y = v => 165 - v / max * 130;
    return `<figure class="rep-superficie"><figcaption>Evolución de cobros · soles</figcaption><svg viewBox="0 0 620 215" role="img" aria-label="Evolución de cobros. Valores exactos en la tabla inferior."><path d="M45 25V165H580" fill="none" stroke="currentColor"/><polyline points="${filas.map((f, i) => `${x(i)},${y(f[1])}`).join(' ')}" fill="none" stroke="#86502e" stroke-width="3"/>${filas.map((f, i) => `<circle cx="${x(i)}" cy="${y(f[1])}" r="4" fill="#86502e"><title>${repTexto(f[0])}: ${repTexto(repMoneda(f[1]))}</title></circle>`).join('')}<text x="45" y="195">${repTexto(filas[0][0])}</text><text x="580" y="195" text-anchor="end">${repTexto(filas[filas.length - 1][0])}</text><text x="45" y="18">${repTexto(repMoneda(max))}</text></svg><p class="rep-ayuda">Línea marrón: cobros completados elegibles. Los períodos sin cobros figuran en cero. La semana empieza el lunes.</p></figure>`;
}
function repPeriodos(cobros, f) {
    const mapa = new Map(repAgrupar(cobros, p => repGrupo(repFecha(p.fechaPago), f.grupo), p => repCentimos(p.monto)));
    const cursor = new Date(`${f.desde}T12:00:00Z`), fin = new Date(`${f.hasta}T12:00:00Z`);
    while (cursor <= fin) { const k = repGrupo(cursor.toISOString().slice(0, 10), f.grupo); if (!mapa.has(k)) mapa.set(k, 0); cursor.setUTCDate(cursor.getUTCDate() + 1); }
    return [...mapa.entries()].sort((a, b) => a[0].localeCompare(b[0]));
}
function repFiltros() {
    const f = Object.fromEntries(['desde', 'hasta', 'grupo', 'tipo', 'estado', 'metodo'].map(k => [k, repEl(k).value]));
    if (!/^\d{4}-\d{2}-\d{2}$/.test(f.desde) || !/^\d{4}-\d{2}-\d{2}$/.test(f.hasta) || f.desde > f.hasta) throw new Error('Seleccione un rango de fechas válido: Desde debe ser anterior o igual a Hasta.');
    if ((new Date(f.hasta) - new Date(f.desde)) / 86400000 > 3660) throw new Error('Seleccione un rango de hasta diez años para visualizar el reporte.');
    return f;
}
function renderizarReportes() {
    if (!reportesAdmin.datos || reportesAdmin.cargando) return;
    try {
        const f = repFiltros(), r = repCalcular(reportesAdmin.datos, f);
        const serie = repPeriodos(r.cobros, f);
        const tarjetas = [ ['Cobros registrados', repMoneda(r.total)], ['De ellos, parciales pendientes de completar', repMoneda(r.parcial)], ['Pedidos creados', r.cohorte.length], ['Pedidos totalmente pagados', r.vendidos.length], ['Ticket promedio de pedidos pagados', r.ticket === null ? 'Sin pedidos pagados' : repMoneda(r.ticket)], ['Reservas programadas', r.reservas.length] ];
        repEl('panel-resumen').innerHTML = `<div class="rep-kpis">${tarjetas.map(([t, v]) => `<article class="rep-superficie"><h4>${repTexto(t)}</h4><strong>${repTexto(v)}</strong></article>`).join('')}</div><p class="rep-ayuda">Parciales: cobros de pedidos con saldo pendiente al actualizar, incluidos en el total. El ticket incluye envío y descuentos; no cambia con el filtro de método. Pedidos y cobros pueden pertenecer a fechas diferentes.</p>${repLinea(serie)}${repTabla('Cobros por período (fecha de inicio del grupo)', ['Período', 'Cobros'], serie.map(([k, v]) => [k, repMoneda(v)]))}`;
        repEl('panel-ventas').innerHTML = repBarras('Cobros por método', repAgrupar(r.cobros, p => p.metodoPago, p => repCentimos(p.monto)), true) + repTabla('Pagos de respaldo · fuente única /api/pagos', ['Pago', 'Pedido', 'Fecha Lima', 'Método', 'Monto', 'Situación actual'], r.cobros.map(p => [p.id, p.numeroPedido || p.pedidoId, repFecha(p.fechaPago), p.metodoPago, repMoneda(repCentimos(p.monto)), r.parciales.includes(p) ? 'Abono parcial (incluido en total)' : 'Pedido totalmente pagado']));
        repEl('panel-pedidos').innerHTML = '<p class="rep-ayuda">Distribuciones: todos los pedidos de la cohorte filtrada. Rankings: solo pedidos totalmente pagados no cancelados; unidades vendidas directamente y promociones separadas.</p>' + repBarras('Pedidos por estado actual', repAgrupar(r.cohorte, p => p.estado)) + repBarras('Pedidos por modalidad', repAgrupar(r.cohorte, p => p.tipoPedido)) + repBarras('Productos directos · primeros 10', r.productos.slice(0, 10).map(p => [p.nombre, p.cantidad])) + repTabla('Ranking completo de productos directos', ['Producto', 'Unidades'], r.productos.map(p => [p.nombre, p.cantidad])) + repBarras('Promociones · primeras 10', r.promociones.slice(0, 10).map(p => [p.nombre, p.cantidad])) + repTabla('Ranking completo de promociones', ['Promoción', 'Unidades'], r.promociones.map(p => [p.nombre, p.cantidad])) + repTabla('Pedidos de respaldo', ['Pedido', 'Creación Lima', 'Estado', 'Modalidad', 'Total', 'Pagado'], r.cohorte.map(p => [p.numeroPedido || p.id, repFecha(p.creadoEn), p.estado, p.tipoPedido, repMoneda(repCentimos(p.total)), r.vendidos.includes(p) ? 'Sí' : 'No elegible']));
        const personas = repSumar(r.reservas, p => { if (!Number.isSafeInteger(p.cantidadPersonas) || p.cantidadPersonas < 0) throw new Error('Cantidad de personas inválida.'); return p.cantidadPersonas; });
        repEl('panel-reservas').innerHTML = `<p>Reservas programadas: <strong>${r.reservas.length}</strong> · Personas programadas: <strong>${personas}</strong> (incluye todos los estados).</p>` + repBarras('Reservas por estado actual', repAgrupar(r.reservas, p => p.estado)) + repBarras('Reservas por período', repAgrupar(r.reservas, p => repGrupo(repFecha(p.fechaHoraReserva), f.grupo))) + repTabla('Reservas de respaldo', ['Código', 'Fecha Lima', 'Mesa', 'Personas', 'Estado', 'Duración estimada (min)'], r.reservas.map(p => [p.codigoReserva || p.id, repFecha(p.fechaHoraReserva), p.mesaNumero, p.cantidadPersonas, p.estado, p.duracionEstimadaMin]));
        repEl('resultados').hidden = false;
        repEl('mensaje').textContent = `Datos actualizados ${new Date(reportesAdmin.actualizado).toLocaleString('es-PE', { timeZone: 'America/Lima' })} · ${f.desde} a ${f.hasta}.`;
    } catch (error) {
        repEl('resultados').hidden = true;
        repEl('mensaje').textContent = `Reporte no disponible: ${error.message}`;
    }
}
async function cargarReportes() {
    if (reportesAdmin.cargando) return;
    reportesAdmin.cargando = true;
    repEl('actualizar').disabled = true;
    repEl('resultados').hidden = true;
    document.getElementById('admin-contenedor-reportes').setAttribute('aria-busy', 'true');
    repEl('mensaje').textContent = 'Consultando pedidos, pagos y reservas…';
    try {
        const rutas = ['/api/pedidos', '/api/pagos', '/api/reservas'];
        const respuestas = await Promise.all(rutas.map(async ruta => {
            try {
                const respuesta = await ApiClient.get(ruta);
                if (!Array.isArray(respuesta?.datos)) throw new Error('La respuesta no contiene una lista válida.');
                return respuesta.datos;
            } catch (error) { throw new Error(`${ruta}: ${error.message}`); }
        }));
        reportesAdmin.datos = { pedidos: respuestas[0], pagos: respuestas[1], reservas: respuestas[2] };
        reportesAdmin.actualizado = Date.now();
    } catch (error) {
        reportesAdmin.datos = null;
        repEl('mensaje').textContent = `No se pudo obtener el reporte. ${error.message} Pulse Actualizar datos para reintentar. No se presentan totales incompletos.`;
    } finally {
        reportesAdmin.cargando = false;
        repEl('actualizar').disabled = false;
        document.getElementById('admin-contenedor-reportes').setAttribute('aria-busy', 'false');
    }
    renderizarReportes();
}
function repRango(tipo) {
    const hoy = repFecha(new Date()), desde = tipo === 'mes' ? `${hoy.slice(0, 7)}-01` : tipo === 'semana' ? repGrupo(hoy, 'semana') : hoy;
    repEl('desde').value = desde; repEl('hasta').value = hoy;
}
function repTab(tab) {
    reportesAdmin.tab = tab;
    document.querySelectorAll('[data-rep-tab]').forEach(b => {
        const activo = b.dataset.repTab === tab;
        b.setAttribute('aria-selected', String(activo)); b.tabIndex = activo ? 0 : -1;
        repEl(`panel-${b.dataset.repTab}`).hidden = !activo;
    });
}
function iniciarReportes() {
    if (reportesAdmin.iniciado) return;
    reportesAdmin.iniciado = true;
    repRango('mes');
    repEl('filtros').addEventListener('submit', e => { e.preventDefault(); renderizarReportes(); });
    document.querySelectorAll('[data-rep-rango]').forEach(b => b.addEventListener('click', () => { repRango(b.dataset.repRango); renderizarReportes(); }));
    document.querySelectorAll('[data-rep-tab]').forEach((b, i, botones = [...document.querySelectorAll('[data-rep-tab]')]) => {
        b.addEventListener('click', () => repTab(b.dataset.repTab));
        b.addEventListener('keydown', e => {
            if (!['ArrowLeft', 'ArrowRight', 'Home', 'End'].includes(e.key)) return;
            e.preventDefault();
            const indice = e.key === 'Home' ? 0 : e.key === 'End' ? 3 : (i + (e.key === 'ArrowRight' ? 1 : 3)) % 4;
            repTab(botones[indice].dataset.repTab); botones[indice].focus();
        });
    });
    repEl('actualizar').addEventListener('click', cargarReportes);
    cargarReportes();
}
