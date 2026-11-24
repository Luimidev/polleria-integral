import { ApiClient } from '/shared/js/api-client.js';
import { AuthGuard } from '/shared/js/auth-guard.js';
import { UI } from '/shared/js/ui-components.js';

const $ = id => document.getElementById(id);
const esc = value => UI.escaparHtml(String(value ?? ''));
const money = value => UI.formatearMoneda(value);
const labels = { DISPONIBLE: 'Disponible', OCUPADA: 'Ocupada', RESERVADA: 'Reservada', MANTENIMIENTO: 'Mantenimiento', ABIERTA: 'Abierta', CUENTA_SOLICITADA: 'Cuenta solicitada', CERRADA: 'Cerrada', CANCELADA: 'Cancelada', PENDIENTE: 'Pendiente', CONFIRMADO: 'Confirmado', CONFIRMADA: 'Confirmada', EN_PREPARACION: 'En preparación', LISTO: 'Listo', ENTREGADO: 'Entregado', CANCELADO: 'Cancelado', EN_CAMINO: 'En camino', COMPLETADA: 'Completada', NO_SHOW: 'No asistió', SALON: 'Salón', RECOJO_TIENDA: 'Para llevar', DELIVERY: 'Delivery' };
const state = {
    sesion: null, mesas: [], productos: [], categorias: [], promociones: [], pedidos: [], reservas: [], mozos: [],
    mesaId: null, takeaway: false, attention: null, attentionStatus: 'idle', attentionError: '',
    reservaId: '', mozoId: '', category: 'ALL', search: '', tableFilter: 'ALL',
    busy: false, refreshing: false, ready: false, catalogReady: false, lookup: 0, drafts: new Map(), screen: 'mesas'
};

function badge(status) {
    const color = ['PENDIENTE', 'CONFIRMADA'].includes(status) ? 'pending'
        : ['CONFIRMADO', 'EN_PREPARACION', 'EN_CAMINO'].includes(status) ? 'progress'
        : ['ABIERTA', 'DISPONIBLE', 'LISTO', 'ENTREGADO', 'COMPLETADA'].includes(status) ? 'ready'
        : ['CANCELADO', 'CANCELADA'].includes(status) ? 'cancelled'
        : status === 'CUENTA_SOLICITADA' ? 'requested' : '';
    return `<span class="badge ${color}">${esc(labels[status] || status)}</span>`;
}

function notify(message, type = 'info') {
    const node = document.createElement('div');
    node.className = `notification ${type === 'error' ? 'error' : ''}`;
    node.setAttribute('role', type === 'error' ? 'alert' : 'status');
    node.innerHTML = `<span>${esc(message)}</span><button type="button" aria-label="Cerrar notificación">×</button>`;
    node.querySelector('button').onclick = () => node.remove();
    $('notifications').append(node);
    setTimeout(() => node.remove(), 6500);
}

function draftKey() { return state.takeaway ? 'takeaway' : `mesa:${state.mesaId}:atencion:${state.attention?.id ?? 'ninguna'}`; }
function draft() {
    const key = draftKey();
    if (!state.drafts.has(key)) state.drafts.set(key, { items: [], nombre: '', observaciones: '', descuento: '0.00' });
    return state.drafts.get(key);
}
function canOrder() {
    return state.ready && state.catalogReady && !state.busy && !state.refreshing &&
        (state.takeaway || (state.attentionStatus === 'ready' && state.attention?.estado === 'ABIERTA'));
}
function storageKey() { return `mozo33-mesa:${state.sesion?.id ?? state.sesion?.email ?? 'sesion'}`; }
function saveSelection() {
    try { sessionStorage.setItem(storageKey(), state.takeaway ? 'takeaway' : String(state.mesaId ?? '')); } catch (_) { /* Almacenamiento opcional. */ }
}

function showView(view) {
    document.querySelectorAll('[data-view]').forEach(button => {
        const active = button.dataset.view === view;
        button.classList.toggle('active', active); button.setAttribute('aria-pressed', String(active));
    });
    for (const name of ['pos', 'pedidos', 'reservas']) $(`view-${name}`).hidden = name !== view;
}

async function selectMesa(id, reservaId = '') {
    if (state.busy || state.refreshing) return;
    state.mesaId = Number(id); state.takeaway = false; state.reservaId = String(reservaId);
    state.attention = null; state.attentionError = ''; state.attentionStatus = 'loading';
    state.screen = 'detail';
    saveSelection(); showView('pos'); renderAll();
    await loadAttention();
    renderAll();
}

async function loadAttention() {
    const ticket = ++state.lookup, mesaId = state.mesaId;
    if (!mesaId || state.takeaway) return;
    try {
        const res = await ApiClient.get(`/api/atenciones/mesa/${mesaId}/vigente`);
        if (ticket !== state.lookup || state.mesaId !== mesaId || state.takeaway) return;
        if (!res?.datos || Number(res.datos.mesaId) !== mesaId) throw new Error('No se pudo verificar la atención de esta mesa.');
        state.attention = res.datos; state.attentionStatus = 'ready'; state.attentionError = '';
    } catch (error) {
        if (ticket !== state.lookup || state.mesaId !== mesaId || state.takeaway) return;
        state.attention = null;
        state.attentionStatus = error.status === 404 ? 'none' : 'error';
        state.attentionError = error.status === 403 ? 'Esta atención pertenece a otro mozo o no tienes permiso para consultarla.' : error.message;
    }
}

async function refresh({ catalog = true } = {}) {
    if (state.refreshing) return;
    state.refreshing = true; syncControls();
    const resources = [
        ['mesas', '/api/mesas/activas'], ['pedidos', '/api/pedidos'], ['reservas', '/api/reservas']
    ];
    if (catalog) resources.push(['categorias', '/api/categorias/activas'], ['productos', '/api/productos/disponibles'], ['promociones', '/api/promociones/vigentes']);
    if (state.sesion.rol === 'ADMIN' && catalog) resources.push(['mozos', '/api/usuarios?rol=MOZO']);
    const results = await Promise.allSettled(resources.map(async ([key, url]) => {
        const res = await ApiClient.get(url);
        if (!Array.isArray(res?.datos)) throw new Error('Respuesta incompleta del servidor.');
        return [key, res.datos];
    }));
    const failures = [];
    results.forEach((result, index) => {
        if (result.status === 'fulfilled') state[result.value[0]] = result.value[1];
        else failures.push(`${resources[index][0]}: ${result.reason.message || 'sin conexión'}`);
    });
    state.ready = !results.slice(0, 3).some(r => r.status === 'rejected');
    if (catalog) state.catalogReady = !results.some((r, i) => ['productos', 'promociones', 'categorias'].includes(resources[i][0]) && r.status === 'rejected');
    if (state.mesaId && !state.takeaway) {
        if (!state.mesas.some(m => Number(m.id) === state.mesaId && m.activa !== false)) {
            state.attention = null; state.attentionStatus = 'error'; state.attentionError = 'La mesa seleccionada ya no está disponible. Elige otra mesa.';
        } else await loadAttention();
    }
    state.refreshing = false;
    $('pageError').hidden = failures.length === 0;
    $('pageError').textContent = failures.length ? `No se pudieron actualizar todos los datos. Vuelve a intentar. ${failures.join(' · ')}` : '';
    $('lastUpdated').textContent = failures.length ? 'Actualización incompleta' : `Actualizado ${new Date().toLocaleTimeString('es-PE', { hour: '2-digit', minute: '2-digit' })}`;
    renderAll();
}

function renderMesas() {
    const shown = state.mesas.filter(m => state.tableFilter === 'ALL' || m.estado === state.tableFilter);
    $('tablesCount').textContent = state.mesas.length;
    $('mesasGrid').innerHTML = shown.map(m => {
        const css = { OCUPADA: 'occupied', RESERVADA: 'reserved', MANTENIMIENTO: 'maintenance' }[m.estado] || '';
        const selected = !state.takeaway && Number(m.id) === state.mesaId;
        return `<button type="button" class="table-card ${css} ${selected ? 'selected' : ''}" data-mesa="${m.id}" aria-pressed="${selected}" aria-label="Mesa ${esc(m.numero)}, ${esc(labels[m.estado])}, ${m.capacidad} personas" ${m.estado === 'MANTENIMIENTO' || state.busy || state.refreshing ? 'disabled' : ''}><small>MESA</small><strong>${esc(m.numero)}</strong><small>${esc(labels[m.estado])}</small><span class="capacity">${m.capacidad} personas</span></button>`;
    }).join('') || '<p class="empty">No hay mesas con este estado.</p>';
    $('btnTakeaway').classList.toggle('selected', state.takeaway);
    document.querySelectorAll('[data-table-filter]').forEach(b => {
        const active = b.dataset.tableFilter === state.tableFilter; b.classList.toggle('active', active); b.setAttribute('aria-pressed', String(active));
    });
}

function renderContext() {
    const node = $('attentionContext');
    if (state.takeaway) { node.innerHTML = '<div class="context-heading"><h3>Pedido para llevar</h3><span class="badge">Mostrador</span></div><p class="context-meta">Indica el nombre del cliente antes de enviar.</p>'; return; }
    const mesa = state.mesas.find(m => Number(m.id) === state.mesaId);
    if (!mesa) { node.innerHTML = '<h3>¿En qué mesa atendemos?</h3><p class="context-meta">Selecciona una mesa del salón para comenzar.</p>'; return; }
    const heading = `<div class="context-heading"><h3>Mesa ${esc(mesa.numero)}</h3>${state.attention ? badge(state.attention.estado) : badge(mesa.estado)}</div>`;
    if (state.attentionStatus === 'loading') { node.innerHTML = `${heading}<p class="context-meta">Recuperando atención…</p>`; return; }
    if (state.attentionStatus === 'error') { node.innerHTML = `${heading}<p class="context-meta">${esc(state.attentionError)}</p><button type="button" data-action="retry" class="button secondary">Volver a consultar</button>`; return; }
    if (state.attention) {
        node.innerHTML = `${heading}<p class="context-meta">Atención #${state.attention.id} · Desde ${esc(UI.formatearFechaHora(state.attention.abiertaEn))}${state.attention.reservaId ? '<br>Reserva vinculada a esta visita' : ''}</p>${state.attention.estado === 'CUENTA_SOLICITADA' ? '<p class="panel-footnote">Cuenta solicitada. Reabre la atención para agregar otra comanda.</p>' : ''}`;
        return;
    }
    if (mesa.estado === 'OCUPADA') {
        node.innerHTML = `${heading}<p class="context-meta">Mesa ocupada sin una atención disponible. Requiere revisión; no se asignarán pedidos anteriores a una visita nueva.</p>`; return;
    }
    const reservas = state.reservas.filter(r => Number(r.mesaId) === state.mesaId && r.estado === 'CONFIRMADA');
    node.innerHTML = `${heading}<p class="context-meta">Abre una atención antes de tomar la primera comanda.</p>
        ${reservas.length || mesa.estado === 'RESERVADA' ? `<label>Reserva<select id="openReserva"><option value="">${mesa.estado === 'RESERVADA' ? 'Selecciona la reserva confirmada' : 'Sin reserva'}</option>${reservas.map(r => `<option value="${r.id}" ${String(r.id) === state.reservaId ? 'selected' : ''}>${esc(r.clienteNombreCompleto)} · ${esc(UI.formatearFechaHora(r.fechaHoraReserva))}</option>`).join('')}</select></label>` : ''}
        ${state.sesion.rol === 'ADMIN' ? `<label>Mozo responsable<select id="openMozo"><option value="">Selecciona un mozo activo</option>${state.mozos.filter(m => m.activo).map(m => `<option value="${m.id}" ${String(m.id) === state.mozoId ? 'selected' : ''}>${esc(m.nombreCompleto || `${m.nombres} ${m.apellidos}`)}</option>`).join('')}</select></label>` : ''}
        <button type="button" data-action="open" class="button primary" ${!state.ready || state.busy || state.refreshing ? 'disabled' : ''}>Abrir atención</button>`;
}

function productItems() {
    const products = state.productos.filter(p => p.disponible && Number(p.stockDiario) > 0).map(p => ({ ...p, kind: 'PRODUCTO', amount: Number(p.precio), category: String(p.categoriaId), subtitle: p.categoriaNombre }));
    const promos = state.promociones.filter(p => p.activa !== false && p.vigenteHoy !== false).map(p => ({ ...p, kind: 'PROMOCION', amount: Number(p.precioPromocional), category: 'PROMOS', subtitle: 'Combo de la casa' }));
    return [...products, ...promos];
}
function safeImage(value) {
    if (!value) return '';
    try { const url = new URL(value, location.origin); return ['https:', 'http:'].includes(url.protocol) ? url.href : ''; } catch (_) { return ''; }
}
function renderCatalog() {
    $('posCategoriasBar').innerHTML = [['ALL', 'Toda la carta'], ['PROMOS', 'Combos'], ...state.categorias.map(c => [String(c.id), c.nombre])].map(([id, name]) => `<button type="button" class="chip ${state.category === id ? 'active' : ''}" data-category="${id}" aria-pressed="${state.category === id}">${esc(name)}</button>`).join('');
    const search = state.search.trim().toLocaleLowerCase('es');
    const items = productItems().filter(p => (state.category === 'ALL' || p.category === state.category) && `${p.nombre} ${p.codigo || ''} ${p.descripcion || ''}`.toLocaleLowerCase('es').includes(search));
    $('catalogCount').textContent = `${items.length} opciones`;
    $('posProductosGrid').innerHTML = items.map(p => {
        const image = safeImage(p.imagenUrl);
        return `<article class="product-card"><div class="product-visual">${image ? `<img src="${esc(image)}" alt="" loading="lazy" referrerpolicy="no-referrer">` : ''}<span class="product-category">${esc(p.subtitle || 'Nuestra carta')}</span></div><div class="product-content"><h3>${esc(p.nombre)}</h3><p class="product-description">${esc(p.descripcion || (p.kind === 'PROMOCION' ? 'Una combinación para compartir.' : 'Preparado al momento, como te gusta.'))}</p><div class="product-bottom"><div><strong>${esc(money(p.amount))}</strong><small>${p.kind === 'PRODUCTO' ? `${p.stockDiario} disponibles` : 'Promoción vigente'}</small></div><button type="button" class="add-product" data-add="${p.kind}:${p.id}" aria-label="Agregar ${esc(p.nombre)}" ${!canOrder() ? 'disabled' : ''}>+</button></div></div></article>`;
    }).join('') || '<p class="empty">No encontramos opciones. Prueba otra categoría o búsqueda.</p>';
    $('posProductosGrid').querySelectorAll('img').forEach(img => img.addEventListener('error', () => img.remove(), { once: true }));
}

function stockIssue(items) {
    const demand = new Map();
    for (const item of items) {
        const entry = productItems().find(p => p.kind === item.kind && Number(p.id) === item.id);
        if (!entry) return `${item.nombre} ya no está disponible. Retíralo de la comanda.`;
        if (entry.kind === 'PROMOCION' && !entry.items?.length) continue; // El backend confirma la disponibilidad final del combo.
        const components = entry.kind === 'PRODUCTO' ? [{ productoId: entry.id, cantidad: 1 }] : entry.items;
        for (const c of components) demand.set(Number(c.productoId), (demand.get(Number(c.productoId)) || 0) + Number(c.cantidad) * item.cantidad);
    }
    for (const [id, qty] of demand) {
        const product = state.productos.find(p => Number(p.id) === id);
        if (!product || !product.disponible || qty > Number(product.stockDiario)) return `Stock insuficiente de ${product?.nombre || 'un producto del combo'}. Revisa las cantidades.`;
    }
    return '';
}

function addItem(key) {
    if (!canOrder()) return;
    const product = productItems().find(p => `${p.kind}:${p.id}` === key);
    if (!product) return;
    const items = draft().items.map(i => ({ ...i }));
    const existing = items.find(i => i.kind === product.kind && i.id === Number(product.id));
    if (existing) existing.cantidad++;
    else items.push({ kind: product.kind, id: Number(product.id), nombre: product.nombre, precio: product.amount, cantidad: 1, notas: '' });
    const issue = stockIssue(items);
    if (issue) return notify(issue, 'error');
    draft().items = items; renderCart(); renderBill();
}
function renderCart() {
    const current = draft();
    $('cartCount').textContent = current.items.reduce((sum, i) => sum + i.cantidad, 0);
    $('posNombreCliente').value = current.nombre; $('posNombreCliente').required = state.takeaway;
    $('posObservaciones').value = current.observaciones; $('posDescuento').value = current.descuento;
    $('posCartItems').innerHTML = current.items.map((item, index) => `<div class="cart-item"><div class="cart-item-top"><strong>${esc(item.nombre)}</strong><strong>${esc(money(item.precio * item.cantidad))}</strong></div><div class="cart-item-bottom"><span>${esc(money(item.precio))} c/u</span><div class="quantity"><button type="button" data-qty="${index}" data-delta="-1" aria-label="Restar ${esc(item.nombre)}">−</button><strong>${item.cantidad}</strong><button type="button" data-qty="${index}" data-delta="1" aria-label="Sumar ${esc(item.nombre)}">+</button></div><button type="button" class="remove" data-remove="${index}" aria-label="Quitar ${esc(item.nombre)}">Quitar</button></div><input data-note="${index}" value="${esc(item.notas)}" maxlength="250" placeholder="Nota para cocina: sin ají, parte pecho…" aria-label="Nota de cocina para ${esc(item.nombre)}"></div>`).join('') || '<p class="empty">Tu comanda empieza aquí.<br>Agrega algo rico de la carta.</p>';
    renderTotals(); syncControls();
}
function totals() {
    const subtotal = draft().items.reduce((sum, i) => sum + Math.round(i.precio * 100) * i.cantidad, 0);
    const discount = Math.round(Number(draft().descuento || 0) * 100);
    return { subtotal, discount, total: subtotal - discount };
}
function renderTotals() {
    const t = totals();
    $('posSubtotal').textContent = money(t.subtotal / 100); $('posDescuentoLabel').textContent = `− ${money((Number.isFinite(t.discount) ? t.discount : 0) / 100)}`;
    $('posTotal').textContent = money(Math.max(0, t.total || 0) / 100);
    $('posDescuento').max = String(t.subtotal / 100);
    $('btnSubmitPos').disabled = !canOrder() || !draft().items.length;
}
function renderBill() {
    const a = state.attention;
    if (!a || state.takeaway || state.attentionStatus !== 'ready') { $('attentionBill').innerHTML = '<p class="context-meta">La cuenta acumulada aparecerá al recuperar o abrir una atención.</p>'; return; }
    const requested = a.estado === 'CUENTA_SOLICITADA';
    $('attentionBill').innerHTML = `<div class="bill-heading"><span>Cuenta de la mesa</span><span>${a.pedidos?.length || 0} comandas</span></div><div class="bill-line"><span>Consumo acumulado</span><strong>${esc(money(a.consumo))}</strong></div><div class="bill-line"><span>Pagos registrados</span><span>${esc(money(a.pagosCompletados))}</span></div><div class="bill-line balance"><span>Saldo pendiente</span><strong>${esc(money(a.saldoPendiente))}</strong></div>
        ${['ABIERTA', 'CUENTA_SOLICITADA'].includes(a.estado) ? `<button type="button" data-action="${requested ? 'reopen' : 'request-bill'}" class="button ${requested ? 'secondary' : 'primary'}" ${state.busy || state.refreshing || (!requested && draft().items.length > 0) ? 'disabled' : ''}>${requested ? 'Reabrir atención' : 'Solicitar cuenta'}</button>` : ''}
        <p class="panel-footnote">${draft().items.length && !requested ? 'Envía o vacía la comanda antes de solicitar la cuenta.' : requested ? 'Cuenta solicitada. La mesa sigue ocupada hasta su cierre.' : 'Incluye solo comandas enviadas. Los cobros se gestionan fuera de este panel.'}</p>`;
}

function orderActions(p) {
    const own = state.sesion.rol === 'ADMIN' || Number(p.mozoId) === Number(state.sesion.id);
    const salon = p.tipoPedido === 'SALON';
    if (salon && (!p.atencionId || !own)) return '';
    const disabled = state.busy || state.refreshing ? 'disabled' : '';
    const button = (next, name, css = 'secondary') => `<button type="button" class="button ${css}" data-order="${p.id}" data-next="${next}" ${disabled}>${name}</button>`;
    return `<div class="order-actions">${p.estado === 'PENDIENTE' ? button('CONFIRMADO', 'Confirmar') : ''}${p.estado === 'LISTO' && p.tipoPedido !== 'DELIVERY' ? button('ENTREGADO', 'Marcar entregado', 'primary') : ''}${['PENDIENTE', 'CONFIRMADO'].includes(p.estado) ? button('CANCELADO', 'Cancelar pedido', 'danger') : ''}</div>`;
}
function orderCard(p, accountLine = null) {
    const cancelled = p.estado === 'CANCELADO';
    return `<article class="order-card"><div class="order-top"><div><p class="order-code">${esc(p.numeroPedido)}</p><p class="order-meta">${esc(p.mesaNumero ? `Mesa ${p.mesaNumero}` : labels[p.tipoPedido] || 'Salón')}${p.creadoEn ? ` · ${esc(UI.formatearFechaHora(p.creadoEn))}` : ''}</p></div>${badge(p.estado)}</div>${p.detalles?.length ? `<ul class="order-items">${p.detalles.map(d => `<li>${d.cantidad} × ${esc(d.descripcionItem)}${d.notasCocina ? ` · ${esc(d.notasCocina)}` : ''}</li>`).join('')}</ul>` : ''}<p class="order-amount">${cancelled ? 'Anulado · ' : ''}${esc(money(accountLine?.total ?? p.total))}</p>${p.tipoPedido === 'SALON' && !p.atencionId ? '<p class="order-meta">Histórico sin atención · Solo consulta</p>' : ''}${orderActions(p)}</article>`;
}
function renderHistory() {
    const lines = !state.takeaway && state.attentionStatus === 'ready' ? state.attention?.pedidos || [] : [];
    $('historyCount').textContent = lines.length;
    $('attentionOrders').innerHTML = lines.map(line => {
        const detail = state.pedidos.find(p => Number(p.id) === Number(line.id) && Number(p.atencionId) === Number(state.attention.id));
        return orderCard(detail || { ...line, tipoPedido: 'SALON', atencionId: state.attention.id, mozoId: state.attention.mozoId, mesaNumero: state.attention.mesaNumero }, line);
    }).join('') || `<p class="empty">${state.attention ? 'Aún no hay comandas en esta atención. Envía la primera desde la carta.' : 'Selecciona una atención para ver sus comandas y estados.'}</p>`;
}
function renderOrders() {
    const status = $('filtroEstadoPedido').value, type = $('filtroTipoPedido').value;
    $('pedidosOperativosList').innerHTML = state.pedidos.filter(p => (status === 'ALL' || p.estado === status) && (type === 'ALL' || p.tipoPedido === type)).slice().reverse().map(p => orderCard(p)).join('') || '<p class="empty">No hay pedidos que coincidan con los filtros.</p>';
}
function renderReservations() {
    $('reservasOperativasList').innerHTML = state.reservas.map(r => `<article class="reservation-card"><div class="order-top"><div><h3>Mesa ${esc(r.mesaNumero)}</h3><p class="order-meta">${esc(r.codigoReserva)}</p></div>${badge(r.estado)}</div><p><strong>${esc(r.clienteNombreCompleto || 'Cliente')}</strong><br>${esc(UI.formatearFechaHora(r.fechaHoraReserva))} · ${r.cantidadPersonas} personas${r.observaciones ? `<br>${esc(r.observaciones)}` : ''}</p><div class="order-actions">${r.estado === 'PENDIENTE' ? `<button class="button primary" data-reservation="${r.id}" data-status="CONFIRMADA">Confirmar reserva</button>` : ''}${r.estado === 'CONFIRMADA' ? `<button class="button primary" data-arrival="${r.id}">Atender en mesa</button>` : ''}${['PENDIENTE', 'CONFIRMADA'].includes(r.estado) ? `<button class="button secondary" data-reservation="${r.id}" data-status="NO_SHOW">No asistió</button><button class="button danger" data-reservation="${r.id}" data-status="CANCELADA">Cancelar reserva</button>` : ''}</div></article>`).join('') || '<p class="empty">No hay reservas registradas.</p>';
}
function syncControls() {
    const editing = canOrder();
    $('btnAddOrder').disabled = !editing;
    $('btnBackMesas').disabled = state.busy || state.refreshing;
    $('btnBackDetail').disabled = state.busy || state.refreshing;
    for (const id of ['posNombreCliente', 'posObservaciones', 'posDescuento']) $(id).disabled = !editing;
    $('btnClearPos').disabled = state.busy || state.refreshing || !draft().items.length;
    $('btnSubmitPos').disabled = !editing || !draft().items.length;
    $('btnTakeaway').disabled = state.busy || state.refreshing;
    $('btnRefreshAll').disabled = state.busy || state.refreshing;
    $('posCartItems').querySelectorAll('input,button').forEach(b => b.disabled = !editing);
    document.querySelectorAll('[data-add]').forEach(b => b.disabled = !editing);
    document.querySelectorAll('[data-mesa],[data-order],[data-reservation],[data-arrival],[data-action],#openMozo,#openReserva').forEach(b => {
        if (state.busy || state.refreshing) b.disabled = true;
    });
    $('reopenReason').disabled = state.busy;
    $('reopenForm').querySelector('button[type="submit"]').disabled = state.busy;
}
function renderScreen() {
    $('mesasView').hidden = state.screen !== 'mesas';
    $('mesaDetail').hidden = state.screen !== 'detail';
    $('orderComposer').hidden = state.screen !== 'composer';
    const mesa = state.mesas.find(m => Number(m.id) === state.mesaId);
    $('mesaDetailTitle').textContent = mesa ? `Mesa ${mesa.numero}` : 'Atención de mesa';
    $('composerTitle').textContent = state.takeaway ? 'Pedido para llevar' : `Agregar pedido · Mesa ${mesa?.numero || ''}`;
    $('btnBackDetail').textContent = state.takeaway ? 'Volver a mesas' : 'Volver a la mesa';
}
function renderAll() { renderScreen(); renderMesas(); renderContext(); renderCatalog(); renderCart(); renderBill(); renderHistory(); renderOrders(); renderReservations(); syncControls(); }

async function action(work) {
    if (state.busy || state.refreshing) return;
    state.busy = true; syncControls();
    try { await work(); }
    catch (error) { notify(error.message || 'No se pudo completar la operación. Vuelve a consultar el estado antes de reintentar.', 'error'); }
    finally { state.busy = false; renderAll(); }
}

async function openAttention() {
    const mesa = state.mesas.find(m => Number(m.id) === state.mesaId);
    if (!state.ready || state.attentionStatus !== 'none' || !mesa || !['DISPONIBLE', 'RESERVADA'].includes(mesa.estado)) return;
    if (mesa.estado === 'RESERVADA' && !state.reservaId) return notify('Selecciona una reserva confirmada para esta mesa.', 'error');
    if (state.sesion.rol === 'ADMIN' && !state.mozoId) return notify('Selecciona el mozo responsable de la atención.', 'error');
    await action(async () => {
        try {
            const res = await ApiClient.post('/api/atenciones', { mesaId: state.mesaId, mozoId: state.sesion.rol === 'ADMIN' ? Number(state.mozoId) : null, reservaId: state.reservaId ? Number(state.reservaId) : null });
            state.attention = res.datos; state.attentionStatus = 'ready';
            notify('Atención abierta. Ya puedes tomar la primera comanda.');
        } catch (error) { await loadAttention(); throw error; }
        await refresh();
    });
}

async function submitOrder(event) {
    event.preventDefault();
    if (!canOrder() || !draft().items.length) return;
    const current = draft(), key = draftKey(), t = totals();
    if (!Number.isFinite(t.discount) || t.discount < 0 || t.discount > t.subtotal) return notify('El descuento debe estar entre cero y el subtotal.', 'error');
    if (state.takeaway && !current.nombre.trim()) return notify('Indica el nombre del cliente para llevar.', 'error');
    const issue = stockIssue(current.items); if (issue) return notify(issue, 'error');
    const attentionId = state.attention?.id;
    const payload = {
        tipoPedido: state.takeaway ? 'RECOJO_TIENDA' : 'SALON', mesaId: state.takeaway ? null : state.mesaId,
        atencionId: state.takeaway ? null : attentionId, reservaId: state.takeaway ? null : state.attention.reservaId,
        nombreClienteEventual: current.nombre.trim() || null, descuento: t.discount / 100,
        observacionesGenerales: current.observaciones.trim() || null,
        items: current.items.map(i => ({ productoId: i.kind === 'PRODUCTO' ? i.id : null, promocionId: i.kind === 'PROMOCION' ? i.id : null, cantidad: i.cantidad, notasCocina: i.notas.trim() || null }))
    };
    await action(async () => {
        if (!state.takeaway) {
            await loadAttention();
            if (state.attentionStatus !== 'ready' || state.attention?.id !== attentionId || state.attention.estado !== 'ABIERTA') throw new Error('La atención cambió. Revisa su estado antes de enviar.');
        }
        const res = await ApiClient.post('/api/pedidos', payload);
        // Limpiar solo tras la confirmacion del POST, incluso si falla la recarga posterior.
        state.drafts.delete(key);
        state.screen = state.takeaway ? 'mesas' : 'detail';
        notify(`Comanda ${res?.datos?.numeroPedido || ''} enviada a cocina.`);
        await refresh();
    });
}

async function requestBill() {
    if (state.attentionStatus !== 'ready' || state.attention?.estado !== 'ABIERTA' || draft().items.length) return;
    const id = state.attention.id;
    await action(async () => {
        const res = await ApiClient.post(`/api/atenciones/${id}/solicitar-cuenta`, {});
        state.attention = res.datos;
        notify('Cuenta solicitada. Puedes seguir consultando sus pedidos.');
        await refresh({ catalog: false });
    });
}

function configureEvents() {
    document.querySelectorAll('[data-view]').forEach(b => b.onclick = () => {
        if (b.dataset.view === 'pos') { state.screen = 'mesas'; renderScreen(); }
        showView(b.dataset.view);
    });
    $('btnBackMesas').onclick = () => { state.screen = 'mesas'; renderScreen(); };
    $('btnBackDetail').onclick = () => { state.screen = state.takeaway ? 'mesas' : 'detail'; renderScreen(); };
    $('btnAddOrder').onclick = () => {
        if (!canOrder()) return;
        state.screen = 'composer'; renderScreen(); $('posSearchInput').focus();
    };
    document.querySelectorAll('[data-table-filter]').forEach(b => b.onclick = () => { state.tableFilter = b.dataset.tableFilter; renderMesas(); });
    $('btnLogout').onclick = () => AuthGuard.cerrarSesion('/login.html');
    $('btnRefreshAll').onclick = () => refresh();
    $('btnTakeaway').onclick = () => {
        if (state.busy || state.refreshing) return;
        state.lookup++; state.takeaway = true; state.mesaId = null; state.attention = null; state.attentionStatus = 'idle';
        state.screen = 'composer';
        saveSelection(); renderAll();
    };
    $('mesasGrid').onclick = e => { const b = e.target.closest('[data-mesa]'); if (b && !b.disabled) selectMesa(b.dataset.mesa); };
    $('posCategoriasBar').onclick = e => { const b = e.target.closest('[data-category]'); if (b) { state.category = b.dataset.category; renderCatalog(); } };
    $('posSearchInput').oninput = e => { state.search = e.target.value; renderCatalog(); };
    $('posProductosGrid').onclick = e => { const b = e.target.closest('[data-add]'); if (b && !b.disabled) addItem(b.dataset.add); };
    $('posCartItems').onclick = e => {
        if (!canOrder()) return;
        const remove = e.target.closest('[data-remove]'), qty = e.target.closest('[data-qty]');
        if (remove) draft().items.splice(Number(remove.dataset.remove), 1);
        else if (qty) {
            const items = draft().items.map(i => ({ ...i })), index = Number(qty.dataset.qty);
            items[index].cantidad += Number(qty.dataset.delta);
            if (items[index].cantidad <= 0) items.splice(index, 1);
            const issue = stockIssue(items); if (issue && Number(qty.dataset.delta) > 0) return notify(issue, 'error');
            draft().items = items;
        } else return;
        renderCart(); renderBill();
    };
    $('posCartItems').oninput = e => { if (canOrder() && e.target.matches('[data-note]')) draft().items[Number(e.target.dataset.note)].notas = e.target.value; };
    for (const [id, field] of [['posNombreCliente', 'nombre'], ['posObservaciones', 'observaciones'], ['posDescuento', 'descuento']]) $(id).oninput = e => { draft()[field] = e.target.value; if (field === 'descuento') renderTotals(); };
    $('btnClearPos').onclick = () => { if (!state.busy && !state.refreshing) { state.drafts.delete(draftKey()); renderCart(); renderBill(); } };
    $('formPosPedido').onsubmit = submitOrder;
    $('attentionContext').onchange = e => { if (e.target.id === 'openReserva') state.reservaId = e.target.value; if (e.target.id === 'openMozo') state.mozoId = e.target.value; };
    document.addEventListener('click', async e => {
        const b = e.target.closest('[data-action]');
        if (!b || b.disabled) return;
        if (b.dataset.action === 'open') await openAttention();
        if (b.dataset.action === 'retry') { await loadAttention(); renderAll(); }
        if (b.dataset.action === 'request-bill') await requestBill();
        if (b.dataset.action === 'reopen' && state.attention?.estado === 'CUENTA_SOLICITADA') { $('reopenReason').value = ''; $('reopenDialog').dataset.attention = state.attention.id; $('reopenDialog').showModal(); }
    });
    $('cancelReopen').onclick = () => $('reopenDialog').close();
    $('reopenForm').onsubmit = async e => {
        e.preventDefault();
        const motivo = $('reopenReason').value.trim(), id = Number($('reopenDialog').dataset.attention);
        if (!motivo || motivo.length > 250 || id !== state.attention?.id) return;
        await action(async () => {
            const res = await ApiClient.post(`/api/atenciones/${id}/reabrir`, { motivo }); state.attention = res.datos;
            $('reopenDialog').close(); notify('Atención reabierta. Puedes agregar otra comanda.'); await refresh({ catalog: false });
        });
    };
    $('filtroEstadoPedido').onchange = renderOrders; $('filtroTipoPedido').onchange = renderOrders;
    document.addEventListener('click', async e => {
        const b = e.target.closest('[data-order]'); if (!b || b.disabled) return;
        if (b.dataset.next === 'CANCELADO' && !window.confirm('¿Cancelar este pedido? El servidor validará los pagos y devolverá su stock cuando corresponda.')) return;
        await action(async () => {
            await ApiClient.patch(`/api/pedidos/${b.dataset.order}/estado`, { estadoNuevo: b.dataset.next, comentario: 'Actualizado desde el panel de salón' });
            notify('Estado del pedido actualizado.'); await refresh();
        });
    });
    $('reservasOperativasList').onclick = async e => {
        const arrival = e.target.closest('[data-arrival]'), change = e.target.closest('[data-reservation]');
        if (state.busy || state.refreshing) return;
        if (arrival) {
            const r = state.reservas.find(r => Number(r.id) === Number(arrival.dataset.arrival));
            if (r) await selectMesa(r.mesaId, r.id);
        } else if (change) {
            if (change.dataset.status !== 'CONFIRMADA' && !window.confirm('¿Actualizar el estado de esta reserva?')) return;
            await action(async () => { await ApiClient.patch(`/api/reservas/${change.dataset.reservation}/estado`, { estado: change.dataset.status, observaciones: 'Actualizada desde el panel de salón' }); notify('Reserva actualizada.'); await refresh({ catalog: false }); });
        }
    };
}

async function initialize() {
    state.sesion = await AuthGuard.verificarRol(['MOZO', 'ADMIN']); if (!state.sesion) return;
    $('mozoUserInfo').textContent = `${state.sesion.nombreCompleto} · ${state.sesion.rol === 'ADMIN' ? 'Administrador' : 'Salón'}`;
    configureEvents(); renderAll();
    try {
        const saved = sessionStorage.getItem(storageKey());
        if (saved === 'takeaway') state.takeaway = true;
        else if (saved && /^\d+$/.test(saved)) { state.mesaId = Number(saved); state.attentionStatus = 'loading'; }
    } catch (_) { /* La sesion sigue funcionando sin almacenamiento local. */ }
    await refresh();
    // Actualizar estados sin interrumpir la edicion de la comanda ni tocar el backend.
    setInterval(async () => {
        if (document.hidden || state.busy || state.refreshing || $('reopenDialog').open || $('formPosPedido').contains(document.activeElement)) return;
        await refresh({ catalog: false });
    }, 20000);
}

await initialize();
