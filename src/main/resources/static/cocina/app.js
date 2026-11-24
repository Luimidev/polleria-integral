import { ApiClient } from '/shared/js/api-client.js';
import { AuthGuard } from '/shared/js/auth-guard.js';
import { UI } from '/shared/js/ui-components.js';

const ESTADOS_ACTIVOS_COCINA = ['PENDIENTE', 'CONFIRMADO', 'EN_PREPARACION'];

const state = {
    sesion: null,
    pedidos: [],
    vistaEstado: 'ACTIVOS', // 'ACTIVOS' | 'PENDIENTE' | 'CONFIRMADO' | 'EN_PREPARACION' | 'LISTO'
    canalFiltro: 'ALL',
    busqueda: '',
    autoRefreshTimer: null,
    cargando: false,
    notasAvanceBorrador: new Map(), // Map<string, string> asociado al ID estable del pedido
    falloAutoRefreshActivo: false
};

async function manejarErrorAutenticacion(err) {
    if (err?.status === 401) {
        configurarAutoRefresh(false);
        const sesion = await AuthGuard.verificarRol(['COCINERO', 'ADMIN']);
        if (!sesion) {
            window.location.href = '/login.html';
        }
        return true;
    }
    return false;
}

function sincronizarBorradoresDesdeDom() {
    document.querySelectorAll('input[data-nota-avance]').forEach(inp => {
        const pedidoId = String(inp.dataset.notaAvance || '').trim();
        if (!pedidoId) return;
        if (inp.value) {
            state.notasAvanceBorrador.set(pedidoId, inp.value);
        } else {
            state.notasAvanceBorrador.delete(pedidoId);
        }
    });
}

function capturarFocoNotaAvance() {
    const activo = document.activeElement;
    if (activo && activo.matches && activo.matches('input[data-nota-avance]')) {
        return {
            pedidoId: String(activo.dataset.notaAvance || ''),
            selectionStart: activo.selectionStart,
            selectionEnd: activo.selectionEnd
        };
    }
    return null;
}

function depurarYRestaurarBorradoresVisibles(focoPrevio = null) {
    const inputsVisibles = Array.from(document.querySelectorAll('input[data-nota-avance]'))
        .filter(inp => !inp.closest('.hidden'));
    const idsVisibles = new Set(inputsVisibles.map(inp => String(inp.dataset.notaAvance || '')));

    for (const pedidoId of state.notasAvanceBorrador.keys()) {
        if (!idsVisibles.has(pedidoId)) {
            state.notasAvanceBorrador.delete(pedidoId);
        }
    }

    inputsVisibles.forEach(inp => {
        const pedidoId = String(inp.dataset.notaAvance || '');
        if (state.notasAvanceBorrador.has(pedidoId)) {
            inp.value = state.notasAvanceBorrador.get(pedidoId);
        }
    });

    if (focoPrevio && focoPrevio.pedidoId && idsVisibles.has(focoPrevio.pedidoId)) {
        const inputFoco = inputsVisibles.find(inp => String(inp.dataset.notaAvance || '') === focoPrevio.pedidoId);
        if (inputFoco) {
            inputFoco.focus({ preventScroll: true });
            if (typeof focoPrevio.selectionStart === 'number' && typeof focoPrevio.selectionEnd === 'number') {
                try {
                    inputFoco.setSelectionRange(focoPrevio.selectionStart, focoPrevio.selectionEnd);
                } catch (_) {
                    // Ignorar si el navegador no admite selección en este estado
                }
            }
        }
    }
}

function renderBadgeEstado(estadoTexto) {
    const colores = {
        PENDIENTE: 'bg-[#fef3c7] text-[#92400e] border border-amber-300',
        CONFIRMADO: 'bg-red-50 text-[#7c1d1d] border border-red-200',
        EN_PREPARACION: 'bg-orange-50 text-orange-900 border border-orange-300',
        LISTO: 'bg-emerald-50 text-emerald-800 border border-emerald-300',
        EN_CAMINO: 'bg-stone-100 text-stone-800 border border-stone-300',
        ENTREGADO: 'bg-emerald-800 text-white',
        CANCELADO: 'bg-red-100 text-red-800 border border-red-200'
    };
    const cls = colores[estadoTexto] || 'bg-[#f3ece1] text-[#4a423b]';
    const etiquetas = { PENDIENTE: 'Por confirmar', CONFIRMADO: 'En cola', EN_PREPARACION: 'En preparación', LISTO: 'Listo para despacho', EN_CAMINO: 'En camino', ENTREGADO: 'Entregado', CANCELADO: 'Cancelado' };
    return `<span class="kds-status px-2.5 py-0.5 rounded-md text-[11px] font-extrabold uppercase tracking-wide ${cls}" title="${UI.escaparHtml(estadoTexto)}">${UI.escaparHtml(etiquetas[estadoTexto] || estadoTexto)}</span>`;
}

function renderBadgeCanal(pedido) {
    if (pedido.tipoPedido === 'SALON') {
        const mesaTexto = pedido.mesaNumero ? `Mesa ${UI.escaparHtml(pedido.mesaNumero)}` : 'Salón';
        return `<span class="kds-location"><small>Salón</small><strong>${mesaTexto}</strong></span>`;
    }
    if (pedido.tipoPedido === 'RECOJO_TIENDA') {
        return `<span class="kds-location kds-location-takeaway"><small>Mostrador</small><strong>Para llevar</strong></span>`;
    }
    if (pedido.tipoPedido === 'DELIVERY') {
        return `<span class="kds-location kds-location-delivery"><small>Despacho</small><strong>Delivery</strong></span>`;
    }
    return `<span class="px-2.5 py-0.5 rounded-md text-xs font-bold bg-[#f3ece1] text-[#4a423b]">${UI.escaparHtml(pedido.tipoPedido)}</span>`;
}

function calcularTiempoEspera(fechaIso, estado) {
    if (!fechaIso) {
        return { texto: '—', claseColor: 'bg-[#f3ece1] text-[#665e57]' };
    }
    const creado = new Date(fechaIso);
    if (Number.isNaN(creado.getTime())) {
        return { texto: '—', claseColor: 'bg-[#f3ece1] text-[#665e57]' };
    }
    const diffMin = Math.max(0, Math.floor((Date.now() - creado.getTime()) / 60000));
    const texto = diffMin < 1 ? 'Hace instantes' : (diffMin === 1 ? 'Hace 1 min' : `Hace ${diffMin} min`);

    if (!ESTADOS_ACTIVOS_COCINA.includes(estado)) {
        return { texto, claseColor: 'bg-emerald-50 text-emerald-800 border border-emerald-200' };
    }
    if (diffMin >= 25) {
        return { texto: `${texto} (Demora alta)`, claseColor: 'bg-red-100 text-red-900 border border-red-300 font-extrabold' };
    }
    if (diffMin >= 15) {
        return { texto: `${texto} (Priorizar)`, claseColor: 'bg-[#fef3c7] text-[#92400e] border border-amber-300 font-bold' };
    }
    return { texto, claseColor: 'bg-[#faf6f0] text-[#4a423b] border border-[#dfd5c6]' };
}

function obtenerAccionSiguienteCocina(estadoActual) {
    switch (estadoActual) {
        case 'PENDIENTE':
            return {
                estadoNuevo: 'CONFIRMADO',
                etiquetaBoton: 'Confirmar Ingreso a Cocina',
                comentarioPorDefecto: 'Comanda recibida y confirmada en cocina',
                claseBoton: 'bg-[#7c1d1d] hover:bg-[#5c1313] text-white'
            };
        case 'CONFIRMADO':
            return {
                estadoNuevo: 'EN_PREPARACION',
                etiquetaBoton: 'Iniciar Preparación en Horno',
                comentarioPorDefecto: 'Comanda en preparación (horno / cocina caliente)',
                claseBoton: 'bg-[#b45309] hover:bg-[#92400e] text-white'
            };
        case 'EN_PREPARACION':
            return {
                estadoNuevo: 'LISTO',
                etiquetaBoton: 'Marcar Pedido LISTO para Despacho',
                comentarioPorDefecto: 'Platos terminados y listos para entrega o despacho',
                claseBoton: 'bg-emerald-800 hover:bg-emerald-900 text-white'
            };
        default:
            return null;
    }
}

async function inicializarPanelCocina() {
    const sesion = await AuthGuard.verificarRol(['COCINERO', 'ADMIN']);
    if (!sesion) return;
    state.sesion = sesion;

    const infoEl = document.getElementById('cocinaUserInfo');
    if (infoEl) {
        infoEl.textContent = `${sesion.nombreCompleto} (${AuthGuard.etiquetaRol(sesion.rol)})`;
    }

    configurarEventosCocina();
    configurarAutoRefresh(true);
    await cargarPedidosCocina();
}

function configurarEventosCocina() {
    document.getElementById('btnLogout')?.addEventListener('click', () => AuthGuard.cerrarSesion('/login.html'));

    document.getElementById('btnRefreshCocina')?.addEventListener('click', async () => {
        const ok = await cargarPedidosCocina(false);
        if (ok) {
            UI.mostrarToast('Tablero de cocina sincronizado', 'info');
        }
    });

    const toggleAuto = document.getElementById('toggleAutoRefresh');
    toggleAuto?.addEventListener('change', (e) => {
        configurarAutoRefresh(e.target.checked);
    });

    document.querySelectorAll('.estado-tab-btn').forEach(btn => {
        btn.addEventListener('click', () => {
            state.vistaEstado = btn.dataset.estadoTab || 'ACTIVOS';
            actualizarEstilosTabsEstado();
            renderVistaCocina();
        });
    });

    document.getElementById('filtroCanalCocina')?.addEventListener('change', (e) => {
        state.canalFiltro = e.target.value;
        renderVistaCocina();
    });

    document.getElementById('busquedaCocinaInput')?.addEventListener('input', (e) => {
        state.busqueda = e.target.value.trim();
        renderVistaCocina();
    });

    const cerrarModal = () => {
        document.getElementById('modalHistorialPedido')?.classList.add('hidden');
    };
    document.getElementById('btnCerrarModalHistorial')?.addEventListener('click', cerrarModal);
    document.getElementById('btnCerrarModalHistorialFooter')?.addEventListener('click', cerrarModal);
}

function configurarAutoRefresh(activo) {
    if (state.autoRefreshTimer) {
        clearInterval(state.autoRefreshTimer);
        state.autoRefreshTimer = null;
    }
    if (activo) {
        state.autoRefreshTimer = setInterval(() => {
            cargarPedidosCocina(true);
        }, 15000);
    }
}

function actualizarEstilosTabsEstado() {
    document.querySelectorAll('.estado-tab-btn').forEach(btn => {
        const activo = btn.dataset.estadoTab === state.vistaEstado;
        btn.setAttribute('aria-pressed', String(activo));
        btn.className = activo
            ? 'estado-tab-btn px-3.5 py-2 rounded-lg text-xs font-bold bg-[#7c1d1d] text-white shadow-sm transition'
            : 'estado-tab-btn px-3.5 py-2 rounded-lg text-xs font-semibold bg-[#faf6f0] text-[#4a423b] border border-[#d4c6b4] hover:bg-[#f3ece1] transition';
    });
}

async function cargarPedidosCocina(silencioso = false) {
    if (state.cargando) return false;
    state.cargando = true;
    try {
        const res = await ApiClient.get('/api/pedidos');
        state.pedidos = Array.isArray(res?.datos) ? res.datos : [];
        state.falloAutoRefreshActivo = false;
        actualizarKpisCocina();
        renderVistaCocina();

        const syncEl = document.getElementById('ultimaActualizacionCocina');
        if (syncEl) {
            const ahora = new Date();
            syncEl.className = 'tabular-nums text-[#665e57]';
            syncEl.textContent = `Última sincronización: ${ahora.toLocaleTimeString('es-PE', { hour: '2-digit', minute: '2-digit', second: '2-digit' })}`;
        }
        return true;
    } catch (err) {
        if (await manejarErrorAutenticacion(err)) {
            return false;
        }

        const syncEl = document.getElementById('ultimaActualizacionCocina');
        if (syncEl) {
            syncEl.className = 'tabular-nums text-[#92400e] font-semibold';
            syncEl.textContent = 'Conexión inestable — reintentando sincronización automática...';
        }

        if (silencioso) {
            if (!state.falloAutoRefreshActivo) {
                state.falloAutoRefreshActivo = true;
                UI.mostrarToast(
                    'No se pudo sincronizar automáticamente el tablero. Se reintentará en segundo plano.',
                    'advertencia'
                );
            }
        } else {
            UI.mostrarToast(err.message || 'No se pudieron cargar las comandas de cocina', 'error');
        }
        return false;
    } finally {
        state.cargando = false;
    }
}

function actualizarKpisCocina() {
    const contar = (estado) => state.pedidos.filter(p => p.estado === estado).length;
    document.getElementById('kpiPendientes').textContent = String(contar('PENDIENTE'));
    document.getElementById('kpiConfirmados').textContent = String(contar('CONFIRMADO'));
    document.getElementById('kpiEnPreparacion').textContent = String(contar('EN_PREPARACION'));
    document.getElementById('kpiListos').textContent = String(contar('LISTO'));
}

function cumpleFiltrosCanalYBusqueda(pedido) {
    if (state.canalFiltro !== 'ALL' && pedido.tipoPedido !== state.canalFiltro) {
        return false;
    }
    if (!state.busqueda) {
        return true;
    }
    const q = state.busqueda.toLowerCase();
    const coincideNumero = (pedido.numeroPedido || '').toLowerCase().includes(q);
    const coincideMesa = pedido.mesaNumero ? `mesa ${pedido.mesaNumero}`.toLowerCase().includes(q) || String(pedido.mesaNumero).toLowerCase().includes(q) : false;
    const coincideCliente = (pedido.clienteNombreCompleto || pedido.nombreClienteEventual || '').toLowerCase().includes(q);
    const coincideItem = (pedido.detalles || []).some(d =>
        (d.descripcionItem || '').toLowerCase().includes(q) ||
        (d.notasCocina || '').toLowerCase().includes(q)
    );
    return coincideNumero || coincideMesa || coincideCliente || coincideItem;
}

function ordenarPorLlegadaAscendente(lista) {
    return [...lista].sort((a, b) => {
        const ta = new Date(a.creadoEn || 0).getTime();
        const tb = new Date(b.creadoEn || 0).getTime();
        return ta - tb;
    });
}

function ordenarPorActualizacionDescendente(lista) {
    return [...lista].sort((a, b) => {
        const ta = new Date(a.actualizadoEn || a.creadoEn || 0).getTime();
        const tb = new Date(b.actualizadoEn || b.creadoEn || 0).getTime();
        return tb - ta;
    });
}

function renderVistaCocina() {
    sincronizarBorradoresDesdeDom();
    const focoPrevio = capturarFocoNotaAvance();

    const tableroColumnas = document.getElementById('tableroColumnasCocina');
    const gridUnico = document.getElementById('gridEstadoUnicoCocina');
    const resumenEl = document.getElementById('resumenVistaCocina');

    const baseFiltrada = state.pedidos.filter(cumpleFiltrosCanalYBusqueda);

    if (state.vistaEstado === 'ACTIVOS') {
        tableroColumnas.classList.remove('hidden');
        gridUnico.classList.add('hidden');
        gridUnico.innerHTML = '';

        const pendientes = ordenarPorLlegadaAscendente(baseFiltrada.filter(p => p.estado === 'PENDIENTE'));
        const confirmados = ordenarPorLlegadaAscendente(baseFiltrada.filter(p => p.estado === 'CONFIRMADO'));
        const enPreparacion = ordenarPorLlegadaAscendente(baseFiltrada.filter(p => p.estado === 'EN_PREPARACION'));

        document.getElementById('colCountPendiente').textContent = String(pendientes.length);
        document.getElementById('colCountConfirmado').textContent = String(confirmados.length);
        document.getElementById('colCountEnPreparacion').textContent = String(enPreparacion.length);

        renderListaTarjetas(document.getElementById('colListPendiente'), pendientes, 'Sin comandas nuevas pendientes de confirmar.');
        renderListaTarjetas(document.getElementById('colListConfirmado'), confirmados, 'Sin comandas confirmadas en espera de horno.');
        renderListaTarjetas(document.getElementById('colListEnPreparacion'), enPreparacion, 'No hay comandas en preparación activa en este momento.');

        const totalActivos = pendientes.length + confirmados.length + enPreparacion.length;
        if (resumenEl) {
            resumenEl.textContent = `Cola activa de cocina: ${totalActivos} comanda(s) ordenadas por orden de llegada (FIFO).`;
        }
        depurarYRestaurarBorradoresVisibles(focoPrevio);
        return;
    }

    tableroColumnas.classList.add('hidden');
    gridUnico.classList.remove('hidden');
    document.getElementById('colListPendiente').innerHTML = '';
    document.getElementById('colListConfirmado').innerHTML = '';
    document.getElementById('colListEnPreparacion').innerHTML = '';

    const delEstado = baseFiltrada.filter(p => p.estado === state.vistaEstado);
    const ordenados = state.vistaEstado === 'LISTO'
        ? ordenarPorActualizacionDescendente(delEstado)
        : ordenarPorLlegadaAscendente(delEstado);

    if (resumenEl) {
        resumenEl.textContent = `Mostrando ${ordenados.length} comanda(s) en estado ${state.vistaEstado}.`;
    }

    renderListaTarjetas(
        gridUnico,
        ordenados,
        `No hay comandas en estado ${state.vistaEstado} con los filtros actuales.`,
        true
    );
    depurarYRestaurarBorradoresVisibles(focoPrevio);
}

function renderListaTarjetas(contenedor, listaPedidos, mensajeVacio, esGrid = false) {
    if (!contenedor) return;

    if (!listaPedidos.length) {
        const spanClass = esGrid ? 'col-span-full' : '';
        contenedor.innerHTML = `
            <div class="${spanClass} bg-[#fffdf9] rounded-xl p-6 text-center text-xs text-[#665e57] border border-[#e5dccf]">
                ${UI.escaparHtml(mensajeVacio)}
            </div>
        `;
        return;
    }

    contenedor.innerHTML = listaPedidos.map(renderTarjetaComanda).join('');

    contenedor.querySelectorAll('input[data-nota-avance]').forEach(inp => {
        inp.addEventListener('input', (e) => {
            const pedidoId = String(inp.dataset.notaAvance || '');
            if (!pedidoId) return;
            if (e.target.value) {
                state.notasAvanceBorrador.set(pedidoId, e.target.value);
            } else {
                state.notasAvanceBorrador.delete(pedidoId);
            }
        });
    });

    contenedor.querySelectorAll('button[data-avanzar-pedido]').forEach(btn => {
        btn.addEventListener('click', async () => {
            const pedidoId = String(btn.dataset.avanzarPedido || '');
            const estadoNuevo = btn.dataset.estadoDestino;
            const comentarioDefault = btn.dataset.comentarioDefault || '';
            const inputComentario = contenedor.querySelector(`input[data-nota-avance="${pedidoId}"]`);
            const comentarioUsuario = inputComentario ? inputComentario.value.trim() : '';

            btn.disabled = true;
            try {
                await ApiClient.patch(`/api/pedidos/${pedidoId}/estado`, {
                    estadoNuevo,
                    comentario: comentarioUsuario || comentarioDefault
                });
                state.notasAvanceBorrador.delete(pedidoId);
                UI.mostrarToast(`Comanda avanzada a ${estadoNuevo}`, 'exito');
                await cargarPedidosCocina();
            } catch (err) {
                if (await manejarErrorAutenticacion(err)) {
                    return;
                }
                UI.mostrarToast(err.message || 'No se pudo actualizar el estado de la comanda', 'error');
                btn.disabled = false;
            }
        });
    });

    contenedor.querySelectorAll('button[data-ver-historial]').forEach(btn => {
        btn.addEventListener('click', () => {
            abrirModalHistorial(Number(btn.dataset.verHistorial), btn.dataset.numeroPedido || '');
        });
    });
}

function renderTarjetaComanda(pedido) {
    const espera = calcularTiempoEspera(pedido.creadoEn, pedido.estado);
    const accion = obtenerAccionSiguienteCocina(pedido.estado);
    const nombreReferencia = pedido.clienteNombreCompleto || pedido.nombreClienteEventual;
    const totalUnidades = (pedido.detalles || []).reduce((acc, d) => acc + Number(d.cantidad || 0), 0);
    const notaBorrador = state.notasAvanceBorrador.get(String(pedido.id)) || '';

    const bordeSuperiorPorEstado = {
        PENDIENTE: 'border-t-4 border-t-amber-500',
        CONFIRMADO: 'border-t-4 border-t-[#7c1d1d]',
        EN_PREPARACION: 'border-t-4 border-t-orange-600',
        LISTO: 'border-t-4 border-t-emerald-700'
    };
    const topBorderClass = bordeSuperiorPorEstado[pedido.estado] || '';

    return `
        <article class="kds-ticket bg-[#fffdf9] rounded-xl border border-[#dfd5c6] ${topBorderClass} shadow-sm p-4 space-y-3.5 flex flex-col justify-between" data-kds-state="${UI.escaparHtml(pedido.estado)}" aria-label="Comanda ${UI.escaparHtml(pedido.numeroPedido)}${pedido.mesaNumero ? `, mesa ${UI.escaparHtml(pedido.mesaNumero)}` : ''}">
            <div class="space-y-3">
                <!-- Cabecera de la comanda -->
                <div class="kds-ticket-header flex items-start justify-between gap-2 border-b border-[#e5dccf] pb-2.5">
                    <div>
                        <div class="flex flex-wrap items-center gap-1.5">
                            <span class="kds-order-code font-mono font-extrabold text-sm sm:text-base text-[#231f1d]">${UI.escaparHtml(pedido.numeroPedido)}</span>
                            ${renderBadgeEstado(pedido.estado)}
                        </div>
                        <div class="mt-1.5 flex flex-wrap items-center gap-1.5">
                            ${renderBadgeCanal(pedido)}
                            <span class="kds-wait px-2 py-0.5 rounded text-[11px] tabular-nums ${espera.claseColor}">${UI.escaparHtml(espera.texto)}</span>
                        </div>
                    </div>
                    <button type="button"
                            data-ver-historial="${pedido.id}"
                            data-numero-pedido="${UI.escaparHtml(pedido.numeroPedido)}"
                            class="px-2.5 py-1 rounded-md border border-[#d4c6b4] bg-[#faf6f0] hover:bg-[#f3ece1] text-[11px] font-bold text-[#4a423b] transition shrink-0">
                        Historial
                    </button>
                </div>

                <!-- Metadatos de atención -->
                <div class="kds-meta text-xs text-[#665e57] space-y-0.5">
                    <p>Ingreso: <strong class="text-[#231f1d] tabular-nums">${UI.formatearFechaHora(pedido.creadoEn)}</strong></p>
                    ${nombreReferencia ? `<p>Cliente / Ref.: <strong class="text-[#231f1d]">${UI.escaparHtml(nombreReferencia)}</strong></p>` : ''}
                    ${pedido.mozoNombreCompleto ? `<p>Atendido por: ${UI.escaparHtml(pedido.mozoNombreCompleto)}</p>` : ''}
                    ${pedido.atencionId ? `<p>Atención <strong>#${UI.escaparHtml(String(pedido.atencionId))}</strong></p>` : ''}
                </div>

                <!-- Observación general del pedido -->
                ${pedido.observacionesGenerales ? `
                    <div class="kds-observation rounded-lg bg-[#fef3c7]/80 border border-amber-300 px-3 py-2 text-xs text-[#92400e]">
                        <span class="font-extrabold uppercase tracking-wider text-[10px] block">Observación de Comanda</span>
                        <p class="font-semibold mt-0.5">${UI.escaparHtml(pedido.observacionesGenerales)}</p>
                    </div>
                ` : ''}

                <!-- Detalle de platos y notas de cocina -->
                <div class="kds-products bg-[#faf6f0] rounded-lg border border-[#e5dccf] p-3 space-y-2">
                    <div class="flex items-center justify-between text-[11px] font-bold uppercase tracking-wider text-[#665e57] border-b border-[#e5dccf] pb-1.5">
                        <span>Productos e indicaciones</span>
                        <span class="tabular-nums text-[#7c1d1d]">${totalUnidades} unid.</span>
                    </div>
                    <ul class="divide-y divide-[#e5dccf] space-y-2">
                        ${(pedido.detalles || []).map(item => {
                            const codigo = item.productoCodigo || item.promocionCodigo || '';
                            return `
                                <li class="kds-item pt-2 first:pt-0">
                                    <div class="flex items-start justify-between gap-2">
                                        <div class="flex items-start gap-2">
                                            <span class="kds-quantity inline-flex items-center justify-center min-w-[28px] px-1.5 py-0.5 rounded bg-[#7c1d1d] text-white font-extrabold text-xs tabular-nums">
                                                ${item.cantidad}x
                                            </span>
                                            <div>
                                                <p class="kds-product-name font-bold text-xs sm:text-sm text-[#231f1d] leading-snug">
                                                    ${UI.escaparHtml(item.descripcionItem)}
                                                </p>
                                                ${codigo ? `<span class="text-[10px] font-mono uppercase text-[#665e57]">${UI.escaparHtml(codigo)}</span>` : ''}
                                                ${item.promocionId ? '<span class="kds-promo-label">Promoción</span>' : ''}
                                            </div>
                                        </div>
                                    </div>
                                    ${item.notasCocina ? `
                                        <div class="kds-item-note mt-1.5 ml-8 px-2.5 py-1 rounded bg-amber-50 border border-amber-300 text-xs text-[#92400e] font-semibold">
                                            Nota cocina: ${UI.escaparHtml(item.notasCocina)}
                                        </div>
                                    ` : ''}
                                </li>
                            `;
                        }).join('')}
                    </ul>
                </div>
            </div>

            <!-- Controles de transición de estado en cocina -->
            ${accion ? `
                <div class="pt-3 border-t border-[#e5dccf] space-y-2">
                    <input type="text"
                           data-nota-avance="${pedido.id}"
                           aria-label="Comentario de cocina para la comanda ${UI.escaparHtml(pedido.numeroPedido)}"
                           value="${UI.escaparHtml(notaBorrador)}"
                           maxlength="250"
                           placeholder="Comentario opcional de cocina (ej. Horno 1, listo en barra)..."
                           class="w-full px-3 py-1.5 rounded-lg border border-[#d4c6b4] bg-white text-xs text-[#231f1d] focus:outline-none focus:border-[#7c1d1d]">
                    <button type="button"
                            data-avanzar-pedido="${pedido.id}"
                            data-estado-destino="${accion.estadoNuevo}"
                            data-comentario-default="${UI.escaparHtml(accion.comentarioPorDefecto)}"
                            class="w-full py-2.5 px-3 rounded-lg font-bold text-xs shadow-sm transition ${accion.claseBoton}">
                        ${UI.escaparHtml(accion.etiquetaBoton)}
                    </button>
                </div>
            ` : `
                <div class="pt-2.5 border-t border-[#e5dccf] flex items-center justify-between text-xs text-emerald-800 font-bold">
                    <span>Preparación concluida en cocina</span>
                    <span>Estado: ${UI.escaparHtml(pedido.estado)}</span>
                </div>
            `}
        </article>
    `;
}

async function abrirModalHistorial(pedidoId, numeroPedido) {
    const modal = document.getElementById('modalHistorialPedido');
    const titulo = document.getElementById('modalHistorialTitulo');
    const contenido = document.getElementById('modalHistorialContenido');
    if (!modal || !contenido) return;

    titulo.textContent = `Historial de Comanda ${numeroPedido}`;
    contenido.innerHTML = `<p class="text-[#665e57] text-center py-6">Consultando historial de estados...</p>`;
    modal.classList.remove('hidden');

    try {
        const res = await ApiClient.get(`/api/pedidos/${pedidoId}/historial`);
        const historial = Array.isArray(res?.datos) ? res.datos : [];
        if (!historial.length) {
            contenido.innerHTML = `<p class="text-[#665e57] text-center py-6">Sin registros de historial para este pedido.</p>`;
            return;
        }

        contenido.innerHTML = historial.map(h => `
            <div class="p-3 rounded-lg bg-[#faf6f0] border border-[#e5dccf] space-y-1">
                <div class="flex flex-wrap items-center justify-between gap-2">
                    <div class="flex items-center gap-1.5">
                        ${h.estadoAnterior ? `${renderBadgeEstado(h.estadoAnterior)} <span class="text-[#665e57] font-bold">&rarr;</span>` : ''}
                        ${renderBadgeEstado(h.estadoNuevo)}
                    </div>
                    <span class="text-[11px] text-[#665e57] tabular-nums">${UI.formatearFechaHora(h.fechaCambio)}</span>
                </div>
                <p class="text-xs text-[#231f1d] font-semibold mt-1">
                    Responsable: ${UI.escaparHtml(h.usuarioResponsableNombre || 'Sistema')}
                </p>
                ${h.comentario ? `<p class="text-xs text-[#4a423b] italic">"${UI.escaparHtml(h.comentario)}"</p>` : ''}
            </div>
        `).join('');
    } catch (err) {
        if (await manejarErrorAutenticacion(err)) {
            return;
        }
        contenido.innerHTML = `<p class="text-red-800 text-center py-6 font-semibold">${UI.escaparHtml(err.message || 'Error al cargar el historial')}</p>`;
    }
}

await inicializarPanelCocina();

