import { ApiClient } from '/shared/js/api-client.js';
import { AuthGuard } from '/shared/js/auth-guard.js';
import { UI } from '/shared/js/ui-components.js';

const $ = id => document.getElementById(id);
const esc = value => UI.escaparHtml(String(value ?? ''));
const money = value => UI.formatearMoneda(value);
const labels = { PENDIENTE: 'Pendiente', CONFIRMADO: 'Confirmado', EN_PREPARACION: 'En preparación', LISTO: 'Listo para recoger', EN_CAMINO: 'En camino', ENTREGADO: 'Entregado', CANCELADO: 'Cancelado', PENDIENTE_ASIGNACION: 'Sin asignar', ASIGNADO: 'Asignado', EN_RUTA: 'En ruta', INCIDENCIA: 'Incidencia registrada' };
const state = { session: null, orders: [], tab: 'disponibles', search: '', paymentFilter: 'ALL', listLoading: false, listFresh: false, detailLoading: false, detailFresh: false, detail: null, detailTicket: 0, selectedId: null, mutating: false, auto: true, notes: new Map(), action: null, listErrorShown: false };
const courier = () => state.session?.rol === 'REPARTIDOR';
const mine = p => p?.entrega?.repartidorId != null && Number(p.entrega.repartidorId) === Number(state.session?.id);
const terminal = p => ['ENTREGADO', 'CANCELADO'].includes(p.estado) || p.entrega?.estadoEntrega === 'ENTREGADO';
function bucket(p) {
    if (p?.tipoPedido !== 'DELIVERY' || !p.entrega) return null;
    if (mine(p)) return terminal(p) ? 'historial' : 'mias';
    if (p.estado === 'LISTO' && p.entrega.repartidorId == null && !['INCIDENCIA', 'ENTREGADO'].includes(p.entrega.estadoEntrega)) return 'disponibles';
    return null;
}
function nextAction(p) {
    if (!courier() || !bucket(p) || p.entrega.estadoEntrega === 'INCIDENCIA') return null;
    if (terminal(p)) return null;
    if (p.estado === 'LISTO' && (p.entrega.repartidorId == null || mine(p))) return { next: 'EN_CAMINO', label: 'Iniciar entrega', comment: 'Repartidor inició la entrega a domicilio' };
    if (p.estado === 'EN_CAMINO' && mine(p)) return { next: 'ENTREGADO', label: 'Confirmar entrega', comment: 'Pedido entregado al destinatario' };
    return null;
}
function payment(p) {
    const total = Math.round(Number(p.total || 0) * 100);
    const paid = (p.pagos || []).filter(pg => pg.estado === 'COMPLETADO').reduce((sum, pg) => sum + Math.round(Number(pg.monto || 0) * 100), 0);
    const balance = Math.max(0, total - paid);
    return { total: total / 100, paid: paid / 100, balance: balance / 100, clear: balance === 0 || Boolean(p.pagadoCompletamente), label: p.estado === 'CANCELADO' ? 'Pedido cancelado' : balance === 0 || p.pagadoCompletamente ? 'Sin saldo pendiente' : 'Pago pendiente' };
}
function badge(status) {
    const css = ['ENTREGADO'].includes(status) ? 'finished' : ['INCIDENCIA', 'CANCELADO'].includes(status) ? 'problem' : ['EN_CAMINO', 'EN_RUTA'].includes(status) ? 'route' : '';
    return `<span class="badge ${css}">${esc(labels[status] || status || 'Sin estado')}</span>`;
}
function showError(id, message) { $(id).textContent = message || ''; $(id).hidden = !message; }
function message(error) { return `${error?.message || 'No se pudo completar la operación.'}${error?.erroresValidacion ? ` ${Object.values(error.erroresValidacion).join(' ')}` : ''}`; }
function notify(text) {
    const node = document.createElement('div'); node.className = 'toast'; node.setAttribute('role', 'status');
    node.innerHTML = `<span>${esc(text)}</span><button type="button" aria-label="Cerrar notificación">×</button>`;
    node.querySelector('button').onclick = () => node.remove(); $('notifications').append(node); setTimeout(() => node.remove(), 6500);
}
function validateOrder(p) {
    if (!p || !Number.isSafeInteger(p.id) || p.tipoPedido !== 'DELIVERY' || !p.entrega) throw new Error('El servidor no devolvió una entrega verificable.');
    return p;
}
async function getOrder(id) { return validateOrder((await ApiClient.get(`/api/pedidos/${id}`))?.datos); }
async function authError(error) {
    if (error?.status !== 401) return false;
    state.auto = false; $('toggleAutoRefresh').checked = false;
    notify('Tu sesión venció. Inicia sesión nuevamente para continuar.');
    await AuthGuard.verificarRol(['REPARTIDOR', 'ADMIN']); return true;
}
function renderList() {
    $('countAvailable').textContent = state.orders.filter(p => bucket(p) === 'disponibles').length;
    $('countMine').textContent = state.orders.filter(p => bucket(p) === 'mias').length;
    $('countHistory').textContent = state.orders.filter(p => bucket(p) === 'historial').length;
    const captions = {
        disponibles: ['LISTOS PARA RECOGER', 'Próximas entregas', 'Pedidos listos que todavía no tienen repartidor asignado.'],
        mias: ['ASIGNADAS A TU USUARIO', 'Mis entregas en curso', 'Tus pedidos asignados, con su estado de servicio actualizado.'],
        historial: ['ENTREGAS DE TU USUARIO', 'Tu historial de reparto', 'Pedidos asignados a ti que figuran entregados o cancelados en el servidor.']
    };
    [$('listEyebrow').textContent, $('listTitle').textContent, $('listDescription').textContent] = captions[state.tab];
    document.querySelectorAll('[data-tab]').forEach(button => { const active = button.dataset.tab === state.tab; button.classList.toggle('active', active); button.setAttribute('aria-pressed', String(active)); });
    const query = state.search.trim().toLocaleLowerCase('es');
    const filtered = state.orders.filter(p => bucket(p) === state.tab).filter(p => {
        const paid = payment(p).clear;
        if (state.paymentFilter === 'PAGADO' && !paid || state.paymentFilter === 'PENDIENTE' && paid) return false;
        return `${p.numeroPedido} ${p.clienteNombreCompleto || p.nombreClienteEventual || ''} ${p.entrega.direccionEntrega || ''} ${p.entrega.referenciaDireccion || ''} ${p.entrega.telefonoDestinatario || p.clienteTelefono || ''}`.toLocaleLowerCase('es').includes(query);
    }).sort((a, b) => state.tab === 'historial' ? new Date(b.entrega.horaEntregaReal || b.actualizadoEn || b.creadoEn) - new Date(a.entrega.horaEntregaReal || a.actualizadoEn || a.creadoEn) : new Date(a.creadoEn) - new Date(b.creadoEn));
    $('resultsCount').textContent = `${filtered.length} pedido${filtered.length === 1 ? '' : 's'}`;
    $('ordersGrid').innerHTML = filtered.map(p => {
        const pay = payment(p);
        return `<article class="order-card glass ${state.tab === 'historial' ? 'finished' : p.estado === 'EN_CAMINO' ? 'route' : ''}"><div class="card-top"><div><p class="order-number">${esc(p.numeroPedido)}</p><p class="order-date">${esc(UI.formatearFechaHora(p.creadoEn))}</p></div>${badge(p.estado)}</div><div class="card-destination"><p>Dirección de entrega</p><h3 class="card-address">${esc(p.entrega.direccionEntrega || 'Dirección no registrada')}</h3><p class="card-customer">${esc(p.clienteNombreCompleto || p.nombreClienteEventual || 'Cliente sin nombre registrado')}</p>${p.entrega.estadoEntrega === 'INCIDENCIA' ? `<p class="card-customer">${badge('INCIDENCIA')}</p>` : ''}</div><div class="card-bottom"><div class="payment-status ${pay.clear ? 'paid' : ''}">${esc(pay.label)}<small>Total del pedido: ${esc(money(pay.total))}</small></div><button type="button" data-detail="${p.id}" class="button secondary" ${state.mutating ? 'disabled' : ''}>Ver detalle</button></div></article>`;
    }).join('') || `<p class="empty">${state.tab === 'disponibles' ? 'No hay pedidos listos sin repartidor que coincidan con los filtros.' : state.tab === 'mias' ? 'No hay entregas activas asignadas a tu usuario que coincidan con los filtros.' : 'No hay entregas finalizadas o canceladas asignadas a tu usuario que coincidan con los filtros.'}</p>`;
    syncControls();
}
async function loadOrders({ silent = false } = {}) {
    if (state.listLoading) return false;
    state.listLoading = true; syncControls();
    try {
        const res = await ApiClient.get('/api/pedidos?tipoPedido=DELIVERY');
        if (!Array.isArray(res?.datos)) throw new Error('No se pudo verificar la lista de pedidos.');
        state.orders = res.datos.filter(p => p.tipoPedido === 'DELIVERY'); state.listFresh = true; state.listErrorShown = false;
        showError('pageError', '');
        $('ultimaActualizacionDelivery').textContent = `Actualizado ${new Date().toLocaleTimeString('es-PE', { hour: '2-digit', minute: '2-digit' })}`;
        renderList(); return true;
    } catch (error) {
        state.listFresh = false; state.detailFresh = false;
        $('ultimaActualizacionDelivery').textContent = 'Sincronización pendiente';
        showError('pageError', `${message(error)} Los datos visibles pueden estar desactualizados; actualiza antes de actuar.`);
        await authError(error);
        return false;
    } finally { state.listLoading = false; syncControls(); }
}
function switchToList() {
    if (state.mutating) return;
    ++state.detailTicket; $('listView').hidden = false; $('detailView').hidden = true; renderList();
}
function canView(p) { return Boolean(bucket(p)); }
function updateCached(p) { const index = state.orders.findIndex(o => o.id === p.id); if (index >= 0) state.orders[index] = p; else state.orders.push(p); }
async function openDetail(id) {
    if (state.mutating) return;
    const ticket = ++state.detailTicket; state.selectedId = Number(id); state.detail = null; state.detailFresh = false; state.detailLoading = true;
    $('listView').hidden = true; $('detailView').hidden = false; showError('detailError', '');
    $('detailTitle').textContent = state.orders.find(p => p.id === Number(id))?.numeroPedido || 'Pedido'; renderDetail();
    try {
        const p = await getOrder(id); if (ticket !== state.detailTicket) return;
        if (!canView(p)) throw new Error('Este pedido ya no está disponible o está asignado a otro repartidor. Actualiza la lista.');
        state.detail = p; state.detailFresh = true; updateCached(p); renderDetail(); await loadHistory();
    } catch (error) { if (ticket === state.detailTicket) { state.detail = null; showError('detailError', message(error)); await authError(error); } }
    finally { if (ticket === state.detailTicket) { state.detailLoading = false; renderDetail(); } }
}
async function refreshDetail() {
    if (!state.selectedId || state.detailLoading || state.mutating) return;
    await openDetail(state.selectedId);
}
function phoneNumber(value) { const text = String(value || '').trim(); const digits = text.replace(/\D/g, ''); return digits.length >= 6 && digits.length <= 20 ? `${text.startsWith('+') ? '+' : ''}${digits}` : ''; }
function renderDetail() {
    $('detailLoading').hidden = !state.detailLoading;
    $('detailContent').hidden = !state.detail;
    const p = state.detail;
    if (!p) { syncControls(); return; }
    const e = p.entrega, pay = payment(p), action = nextAction(p), phone = e.telefonoDestinatario || p.clienteTelefono;
    $('detailTitle').textContent = p.numeroPedido; $('detailState').innerHTML = badge(p.estado); $('deliveryState').innerHTML = badge(e.estadoEntrega);
    $('recipientName').textContent = p.clienteNombreCompleto || p.nombreClienteEventual || 'Nombre no registrado';
    $('destinationAddress').textContent = e.direccionEntrega || 'Dirección no registrada'; $('destinationReference').textContent = e.referenciaDireccion || 'Sin referencia registrada';
    $('destinationPhone').textContent = phone || 'Teléfono no registrado';
    const dial = phoneNumber(phone);
    $('callRecipient').setAttribute('aria-disabled', String(!dial)); $('callRecipient').tabIndex = dial ? 0 : -1;
    if (dial) $('callRecipient').href = `tel:${dial}`; else $('callRecipient').removeAttribute('href');
    $('callRecipient').textContent = dial ? 'Llamar al destinatario' : 'Sin teléfono para llamar';
    $('copyAddress').disabled = !e.direccionEntrega || state.mutating;
    $('contactHelp').textContent = 'Verifica la dirección y la referencia antes de salir.';
    $('productCount').textContent = (p.detalles || []).reduce((sum, d) => sum + Number(d.cantidad || 0), 0);
    $('productList').innerHTML = (p.detalles || []).map(d => `<li class="product-row"><span class="quantity">${d.cantidad}×</span><div><h3>${esc(d.descripcionItem)}</h3>${d.notasCocina ? `<p>Indicación: ${esc(d.notasCocina)}</p>` : ''}${d.promocionId ? '<p>Promoción registrada en el pedido</p>' : ''}</div></li>`).join('') || '<li class="muted">No se recibieron productos para este pedido.</li>';
    $('orderObservation').hidden = !p.observacionesGenerales; $('orderObservation').innerHTML = p.observacionesGenerales ? `<strong>Observación del pedido</strong>${esc(p.observacionesGenerales)}` : '';
    $('paymentState').innerHTML = `<span class="payment-status ${pay.clear ? 'paid' : ''}">${esc(pay.label)}</span>`;
    $('orderTotal').textContent = money(pay.total); $('orderPaid').textContent = money(pay.paid); $('orderBalance').textContent = money(pay.balance);
    $('assignmentInfo').innerHTML = `<p>${e.repartidorId == null ? 'Sin repartidor asignado. Al iniciar la entrega, el servidor la asignará a tu usuario.' : `Asignado a <strong>${esc(e.repartidorNombreCompleto || `repartidor #${e.repartidorId}`)}</strong>`}</p>${e.horaAsignacion ? `<p>Asignación: ${esc(UI.formatearFechaHora(e.horaAsignacion))}</p>` : ''}${e.horaSalida ? `<p>Salida: ${esc(UI.formatearFechaHora(e.horaSalida))}</p>` : ''}${e.horaEntregaReal ? `<p>Entrega: ${esc(UI.formatearFechaHora(e.horaEntregaReal))}</p>` : ''}`;
    $('deliveryObservation').hidden = !e.observacionesEntrega; $('deliveryObservation').innerHTML = e.observacionesEntrega ? `<strong>Observaciones de entrega</strong>${esc(e.observacionesEntrega)}` : '';
    $('commentLabel').hidden = !action; $('deliveryComment').value = state.notes.get(p.id) || '';
    $('deliveryAction').hidden = !action; if (action) $('deliveryAction').textContent = action.label;
    $('actionHelp').textContent = !courier() ? 'Vista de consulta. Las entregas se asignan al usuario REPARTIDOR que las inicia.' : !state.detailFresh || !state.listFresh ? 'Actualiza los datos antes de realizar una acción.' : e.estadoEntrega === 'INCIDENCIA' ? 'La entrega registra una incidencia y requiere revisión del responsable.' : p.estado === 'ENTREGADO' || e.estadoEntrega === 'ENTREGADO' ? 'Entrega registrada como finalizada por el servidor.' : p.estado === 'CANCELADO' ? 'El pedido está cancelado. No hay acciones de reparto disponibles.' : p.estado === 'EN_PREPARACION' ? 'El pedido sigue en preparación. Espera a que cocina lo marque listo.' : action?.next === 'EN_CAMINO' ? 'Inicia la entrega únicamente cuando hayas recogido el pedido.' : action ? 'Confirma únicamente después de entregar el pedido al destinatario.' : 'No hay una transición de reparto disponible para el estado actual.';
    syncControls();
}
async function loadHistory() {
    const p = state.detail, ticket = state.detailTicket; $('retryHistory').hidden = true;
    if (!p || !mine(p)) { $('historyContent').innerHTML = '<p class="muted">El historial de esta vista se muestra para los pedidos asignados a tu usuario.</p>'; return; }
    $('historyContent').innerHTML = '<p class="muted">Consultando registros del pedido…</p>';
    try {
        const res = await ApiClient.get(`/api/pedidos/${p.id}/historial`);
        if (ticket !== state.detailTicket || state.detail?.id !== p.id) return;
        if (!Array.isArray(res?.datos)) throw new Error('No se pudo verificar el historial.');
        $('historyContent').innerHTML = res.datos.map(h => `<article class="timeline-item"><p class="timeline-title">${esc(labels[h.estadoNuevo] || h.estadoNuevo)}</p><p class="timeline-meta">${esc(UI.formatearFechaHora(h.fechaCambio))}<br>${esc(h.usuarioResponsableNombre || 'Responsable no informado')}</p>${h.comentario ? `<p class="timeline-comment">${esc(h.comentario)}</p>` : ''}</article>`).join('') || '<p class="muted">El servidor no devolvió registros de historial.</p>';
    } catch (error) { if (ticket === state.detailTicket) { $('historyContent').innerHTML = `<p class="muted" role="alert">${esc(message(error))}</p>`; $('retryHistory').hidden = false; await authError(error); } }
}
function syncControls() {
    $('btnRefreshDelivery').disabled = state.mutating || state.listLoading || state.detailLoading;
    $('btnLogout').disabled = state.mutating; $('backToList').disabled = state.mutating;
    $('deliveryAction').disabled = state.mutating || state.listLoading || state.detailLoading || !state.detailFresh || !state.listFresh || !nextAction(state.detail);
    $('deliveryComment').disabled = state.mutating || !state.detailFresh || !state.listFresh;
    $('confirmAction').disabled = state.mutating; $('cancelAction').disabled = state.mutating;
    $('retryHistory').disabled = state.mutating;
    document.querySelectorAll('[data-tab],[data-detail]').forEach(b => b.disabled = state.mutating);
}
async function copyAddress() {
    const address = state.detail?.entrega?.direccionEntrega; if (!address || state.mutating) return;
    try {
        if (navigator.clipboard?.writeText && window.isSecureContext) await navigator.clipboard.writeText(address);
        else {
            const input = document.createElement('textarea'); input.value = address; input.style.cssText = 'position:fixed;opacity:0;left:0;top:0';
            document.body.append(input);
            try { input.select(); if (!document.execCommand('copy')) throw new Error('Portapapeles no disponible'); }
            finally { input.remove(); $('copyAddress').focus(); }
        }
        notify('Dirección copiada.');
    } catch (_) { $('contactHelp').textContent = 'No se pudo copiar automáticamente. Mantén pulsada o selecciona la dirección para copiarla.'; }
}
function openAction() {
    const p = state.detail, action = nextAction(p);
    if (!action || state.mutating || state.listLoading || !state.detailFresh || !state.listFresh) return;
    state.action = { id: p.id, next: action.next, comment: (state.notes.get(p.id) || '').trim() || action.comment };
    $('actionDialogTitle').textContent = action.label;
    $('actionDialogMessage').textContent = action.next === 'EN_CAMINO' ? `Pedido ${p.numeroPedido}. El servidor verificará la disponibilidad y lo asignará a tu usuario si aún está libre.` : `Pedido ${p.numeroPedido}. Se registrará como entregado y se actualizará su seguimiento.`;
    $('actionConfirmationText').textContent = action.next === 'EN_CAMINO' ? 'Confirmo que recogí el pedido para iniciar la entrega.' : 'Confirmo que entregué el pedido al destinatario.';
    $('actionConfirmation').checked = false; $('actionDialog').showModal();
}
const reached = (p, next) => mine(p) && p.estado === next && p.entrega.estadoEntrega === (next === 'EN_CAMINO' ? 'EN_RUTA' : 'ENTREGADO');
async function confirmAction(event) {
    event.preventDefault();
    if (state.mutating || !state.action || !$('actionConfirmation').checked || state.action.id !== state.detail?.id) return;
    const action = { ...state.action }; let accepted = null;
    state.mutating = true; showError('detailError', ''); syncControls();
    try {
        const fresh = await getOrder(action.id);
        if (reached(fresh, action.next)) accepted = fresh;
        else {
            if (!canView(fresh) || nextAction(fresh)?.next !== action.next) throw new Error('La asignación o el estado del pedido cambió. Actualiza antes de continuar.');
            const res = await ApiClient.patch(`/api/pedidos/${action.id}/estado`, { estadoNuevo: action.next, comentario: action.comment });
            const updated = validateOrder(res?.datos);
            if (!reached(updated, action.next)) throw new Error('No se recibió una confirmación verificable del nuevo estado.');
            accepted = updated;
        }
    } catch (error) {
        // Verificar por lectura una respuesta perdida; nunca repetir el PATCH automaticamente.
        try { const latest = await getOrder(action.id); if (reached(latest, action.next)) accepted = latest; else { state.detail = canView(latest) ? latest : null; updateCached(latest); } } catch (_) { /* Conservar el error original. */ }
        if (!accepted) { state.detailFresh = false; showError('detailError', `${message(error)} No se repetirá la acción automáticamente. Actualiza antes de reintentar.`); await authError(error); }
    }
    if (accepted) {
        state.detail = accepted; state.detailFresh = true; updateCached(accepted); state.notes.delete(action.id);
        state.tab = action.next === 'ENTREGADO' ? 'historial' : 'mias';
        notify(action.next === 'ENTREGADO' ? 'Entrega confirmada por el servidor.' : 'Entrega iniciada y asignación verificada.');
        await loadOrders(); await loadHistory();
    }
    $('actionDialog').close(); state.action = null; state.mutating = false; renderList(); renderDetail();
}
function configureEvents() {
    $('btnLogout').onclick = () => { if (!state.mutating) AuthGuard.cerrarSesion('/login.html'); };
    $('btnRefreshDelivery').onclick = async () => { if (state.mutating || state.listLoading || state.detailLoading) return; await loadOrders(); if (!$('detailView').hidden) await refreshDetail(); };
    $('toggleAutoRefresh').onchange = e => state.auto = e.target.checked;
    document.querySelectorAll('[data-tab]').forEach(b => b.onclick = () => { if (!state.mutating) { state.tab = b.dataset.tab; renderList(); } });
    $('searchInput').oninput = e => { state.search = e.target.value; renderList(); };
    $('paymentFilter').onchange = e => { state.paymentFilter = e.target.value; renderList(); };
    $('ordersGrid').onclick = e => { const b = e.target.closest('[data-detail]'); if (b && !b.disabled) openDetail(Number(b.dataset.detail)); };
    $('backToList').onclick = switchToList;
    $('deliveryComment').oninput = e => { if (state.detail && !state.mutating) state.notes.set(state.detail.id, e.target.value); };
    $('callRecipient').onclick = e => { if ($('callRecipient').getAttribute('aria-disabled') === 'true') e.preventDefault(); };
    $('copyAddress').onclick = copyAddress;
    $('retryHistory').onclick = () => { if (!state.mutating) loadHistory(); };
    $('deliveryAction').onclick = openAction;
    $('cancelAction').onclick = () => { if (!state.mutating) { $('actionDialog').close(); state.action = null; } };
    $('actionDialog').addEventListener('cancel', e => { if (state.mutating) e.preventDefault(); else state.action = null; });
    $('actionForm').onsubmit = confirmAction;
}
async function initialize() {
    state.session = await AuthGuard.verificarRol(['REPARTIDOR', 'ADMIN']); if (!state.session) return;
    $('deliveryUserInfo').textContent = `${state.session.nombreCompleto} · ${AuthGuard.etiquetaRol(state.session.rol)}`;
    $('adminNotice').hidden = courier(); configureEvents(); await loadOrders();
    setInterval(async () => {
        if (!state.auto || document.hidden || state.mutating || state.listLoading || state.detailLoading || $('actionDialog').open || document.activeElement === $('deliveryComment')) return;
        await loadOrders({ silent: true }); if (!$('detailView').hidden) await refreshDetail();
    }, 15000);
}

await initialize();
