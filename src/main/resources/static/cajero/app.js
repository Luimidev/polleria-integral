import { ApiClient } from '/shared/js/api-client.js';
import { AuthGuard } from '/shared/js/auth-guard.js';
import { UI } from '/shared/js/ui-components.js';

const $ = id => document.getElementById(id);
const esc = value => UI.escaparHtml(String(value ?? ''));
const money = value => UI.formatearMoneda(value);
const cents = value => Math.round(Number(value || 0) * 100);
const methods = { EFECTIVO: 'Efectivo', TARJETA: 'Tarjeta · POS externo', YAPE_PLIN: 'Yape / Plin', TRANSFERENCIA: 'Transferencia' };
const labels = { DISPONIBLE: 'Disponible', OCUPADA: 'Ocupada', RESERVADA: 'Reservada', MANTENIMIENTO: 'Mantenimiento', ABIERTA: 'Abierta', CUENTA_SOLICITADA: 'Cuenta solicitada', CERRADA: 'Cerrada', CANCELADA: 'Cancelada', PENDIENTE: 'Pendiente', CONFIRMADO: 'Confirmado', EN_PREPARACION: 'En preparación', LISTO: 'Listo', ENTREGADO: 'Entregado', CANCELADO: 'Cancelado', EN_CAMINO: 'En camino' };
const state = { session: null, mesas: [], account: null, mesaId: null, view: 'mesas', filter: 'ALL', search: '', historySearch: '', history: [], pending: null, busy: false, loading: false, tablesLoading: false, fresh: false, ticket: 0, storageOk: true, historyOk: true };
let closeAttentionId = null;
const key = part => `cajero35:${state.session.id}:${part}`;
const isCashier = () => state.session?.rol === 'CAJERO';
const hasLock = () => Boolean(navigator.locks?.request);
const empty = text => `<p class="empty">${esc(text)}</p>`;

function notify(text) {
    const node = document.createElement('div'); node.className = 'toast';
    node.innerHTML = `<span>${esc(text)}</span><button type="button" aria-label="Cerrar notificación">×</button>`;
    node.querySelector('button').onclick = () => node.remove(); $('notifications').append(node);
    setTimeout(() => node.remove(), 7000);
}
function errorText(error) {
    const fields = Object.values(error?.erroresValidacion || {}).join(' ');
    return `${error?.message || 'No se pudo completar la operación.'}${fields ? ` ${fields}` : ''}`;
}
function showError(id, text) { $(id).textContent = text || ''; $(id).hidden = !text; }
function storageWarning(text) { $('storageNotice').textContent = text; $('storageNotice').hidden = false; }
function readPending() {
    const raw = localStorage.getItem(key('pending'));
    if (!raw) return null;
    const pending = JSON.parse(raw);
    if (Number(pending.userId) !== Number(state.session.id) || !Number.isSafeInteger(pending.atencionId) || !Number.isSafeInteger(pending.mesaId) || !/^[0-9a-f-]{36}$/i.test(pending.payload?.operacionId || '') || pending.payload?.confirmado !== true || !methods[pending.payload.metodoPago])
        throw new Error('La operación guardada no se puede verificar. No se enviarán nuevos cobros.');
    return pending;
}
function loadLocal() {
    try { state.pending = readPending(); }
    catch (_) { state.storageOk = false; storageWarning('No se pudo recuperar una operación guardada. Revisa la cuenta y los comprobantes antes de continuar; los nuevos cobros están bloqueados.'); }
    try {
        const value = JSON.parse(localStorage.getItem(key('history')) || '[]');
        if (!Array.isArray(value) || value.some(r => !r || !r.operacionId || !Number.isSafeInteger(r.atencionId) || !Number.isSafeInteger(r.mesaId) || !Array.isArray(r.pagos) || r.pagos.some(p => !p || !Number.isFinite(Number(p.monto))))) throw new Error('Historial inválido');
        state.history = value;
    } catch (_) { state.historyOk = false; storageWarning('No se pudo leer el historial de este navegador. Se conserva el archivo local; la cuenta del servidor sigue siendo la referencia.'); }
}
function persistPending(pending) {
    try { localStorage.setItem(key('pending'), JSON.stringify(pending)); state.pending = pending; }
    catch (_) { state.storageOk = false; throw new Error('No se pudo guardar la clave de reintento. No se enviará el cobro; habilita el almacenamiento del navegador.'); }
}
function clearPending(operationId) {
    try {
        const current = readPending();
        if (current && current.payload.operacionId !== operationId) { state.pending = current; return; }
        localStorage.removeItem(key('pending')); state.pending = null;
    } catch (_) { state.storageOk = false; storageWarning('No se pudo limpiar la operación local. Conserva su clave y verifica el cobro antes de continuar.'); }
}
function validateAccount(value) {
    if (!value || !Number.isSafeInteger(value.id) || !Number.isSafeInteger(value.mesaId) || !Array.isArray(value.pedidos) || !Number.isFinite(Number(value.saldoPendiente))) throw new Error('El servidor no devolvió una cuenta verificable. Actualiza antes de continuar.');
    return value;
}
async function getAccount(id) { return validateAccount((await ApiClient.get(`/api/atenciones/${id}/cuenta`))?.datos); }
function badge(status) {
    const css = ['DISPONIBLE', 'ENTREGADO', 'CERRADA'].includes(status) ? 'ready' : status === 'CUENTA_SOLICITADA' ? 'requested' : ['CANCELADO', 'CANCELADA'].includes(status) ? 'cancelled' : 'progress';
    return `<span class="badge ${css}">${esc(labels[status] || status)}</span>`;
}
function switchView(view) {
    state.view = view;
    for (const name of ['mesas', 'detalle', 'historial']) $(`view-${name}`).hidden = name !== view;
    document.querySelectorAll('[data-view]').forEach(button => {
        const active = button.dataset.view === view || (view === 'detalle' && button.dataset.view === 'mesas');
        button.classList.toggle('active', active); button.setAttribute('aria-pressed', String(active));
    });
}
function renderPending() {
    $('pendingNotice').hidden = !state.pending;
    if (state.pending) $('pendingMessage').textContent = `Mesa ${state.pending.mesaNumero} · ${money(state.pending.payload.monto)} · ${methods[state.pending.payload.metodoPago]}. Recupera la misma operación; no registres otra para este pago.`;
    $('recoverPending').disabled = state.busy;
}
function renderTables() {
    $('occupiedCount').textContent = state.mesas.filter(m => m.estado === 'OCUPADA').length;
    $('availableCount').textContent = state.mesas.filter(m => m.estado === 'DISPONIBLE').length;
    const today = new Date().toLocaleDateString('es-PE');
    $('localToday').textContent = money(state.history.filter(r => new Date(r.fecha).toLocaleDateString('es-PE') === today).reduce((sum, r) => sum + cents(r.monto), 0) / 100);
    const list = state.mesas.filter(m => (state.filter === 'ALL' || m.estado === state.filter) && `mesa ${m.numero} ${m.ubicacion || ''}`.toLowerCase().includes(state.search.trim().toLowerCase()));
    $('tablesGrid').innerHTML = list.map(m => `<button type="button" data-mesa="${m.id}" class="table-card ${{ OCUPADA: 'occupied', RESERVADA: 'reserved', MANTENIMIENTO: 'maintenance' }[m.estado] || ''}" aria-label="Mesa ${esc(m.numero)}, ${esc(labels[m.estado])}" ${m.estado === 'MANTENIMIENTO' || state.busy ? 'disabled' : ''}><small>MESA</small><strong>${esc(m.numero)}</strong><small>${esc(labels[m.estado])}</small><span class="capacity">${m.capacidad} personas · ${esc(m.ubicacion || 'Salón')}</span></button>`).join('') || empty('No hay mesas que coincidan con los filtros.');
    document.querySelectorAll('[data-filter]').forEach(b => { b.classList.toggle('active', b.dataset.filter === state.filter); b.setAttribute('aria-pressed', String(b.dataset.filter === state.filter)); });
}
async function refreshTables() {
    if (state.tablesLoading) return;
    state.tablesLoading = true; syncControls();
    try {
        const res = await ApiClient.get('/api/mesas/activas');
        if (!Array.isArray(res?.datos)) throw new Error('No se recibió la lista de mesas.');
        state.mesas = res.datos; renderTables(); showError('globalError', '');
        $('lastUpdated').textContent = `Actualizado ${new Date().toLocaleTimeString('es-PE', { hour: '2-digit', minute: '2-digit' })}`;
    } catch (error) { showError('globalError', errorText(error)); $('lastUpdated').textContent = 'Actualización pendiente'; }
    finally { state.tablesLoading = false; syncControls(); }
}
function resetForm() {
    $('paymentForm').reset(); $('paymentAmount').value = state.account ? (cents(state.account.saldoPendiente) / 100).toFixed(2) : '';
    $('receivedAmount').value = ''; $('paymentReference').value = ''; showError('paymentError', '');
}
function restorePendingForm() {
    if (!state.pending || state.pending.atencionId !== state.account?.id) return;
    const p = state.pending.payload; $('paymentMethod').value = p.metodoPago; $('paymentAmount').value = Number(p.monto).toFixed(2);
    $('receivedAmount').value = p.montoRecibido == null ? '' : Number(p.montoRecibido).toFixed(2);
    $('paymentReference').value = p.referenciaTransaccion || ''; $('manualConfirmation').checked = true;
}
async function selectMesa(mesaId, attentionId = null) {
    if (state.busy) return;
    const ticket = ++state.ticket;
    state.mesaId = Number(mesaId); state.account = null; state.loading = true; state.fresh = false;
    switchView('detalle'); resetForm(); renderDetail();
    try {
        const account = attentionId ? await getAccount(attentionId) : validateAccount((await ApiClient.get(`/api/atenciones/mesa/${mesaId}/vigente`))?.datos);
        if (ticket !== state.ticket) return;
        if (account.mesaId !== Number(mesaId)) throw new Error('La atención no corresponde a la mesa seleccionada.');
        state.account = account; state.fresh = true; resetForm(); restorePendingForm();
    } catch (error) {
        if (ticket !== state.ticket) return;
        showError('attentionMessage', error.status === 404 ? 'Esta mesa no tiene una atención vigente. No hay una cuenta abierta para cobrar.' : errorText(error));
    } finally { if (ticket === state.ticket) { state.loading = false; renderDetail(); } }
}
async function refreshAccount() {
    if (!state.account || state.busy) return;
    const id = state.account.id, ticket = ++state.ticket;
    state.loading = true; state.fresh = false; syncControls();
    try { const account = await getAccount(id); if (ticket !== state.ticket) return; state.account = account; state.fresh = true; showError('attentionMessage', ''); }
    catch (error) { if (ticket === state.ticket) showError('attentionMessage', errorText(error)); }
    finally { if (ticket === state.ticket) { state.loading = false; renderDetail(); } }
}
function localReceipts() { return state.history.filter(r => Number(r.atencionId) === state.account?.id); }
function receiptHtml(receipt, link = false) {
    return `<article class="receipt"><div class="receipt-heading"><div><h3>Mesa ${esc(receipt.mesaNumero)} · ${esc(methods[receipt.metodoPago] || receipt.metodoPago)}</h3><p class="receipt-meta">${esc(UI.formatearFechaHora(receipt.fecha))} · Atención #${receipt.atencionId}</p></div><strong>${esc(money(receipt.monto))}</strong></div><p class="receipt-meta">${receipt.metodoPago === 'EFECTIVO' ? `Recibido: ${esc(money(receipt.montoRecibido))} · Vuelto: ${esc(money(receipt.vuelto))}` : `Referencia: ${esc(receipt.referencia || '—')}`}<br>Confirmado por ${esc(receipt.cajeroNombre || state.session.nombreCompleto)}<br>Operación: ${esc(receipt.operacionId)}</p><ul class="receipt-lines">${receipt.pagos.map(p => `<li>${esc(p.numeroPedido || `Pedido #${p.pedidoId}`)} · ${esc(money(p.monto))}</li>`).join('')}</ul>${link ? `<button type="button" class="button secondary" data-history-mesa="${receipt.mesaId}" data-history-attention="${receipt.atencionId}" ${state.busy ? 'disabled' : ''}>Consultar atención</button>` : ''}</article>`;
}
function renderHistory() {
    const query = state.historySearch.toLowerCase().trim();
    const receipts = [...state.history].sort((a, b) => new Date(b.fecha) - new Date(a.fecha)).filter(r => `${r.mesaNumero} ${methods[r.metodoPago]} ${r.referencia || ''} ${r.operacionId}`.toLowerCase().includes(query));
    $('historyCount').textContent = receipts.length;
    $('historyList').innerHTML = receipts.map(r => receiptHtml(r, true)).join('') || empty('Aún no hay cobros confirmados que coincidan en este navegador.');
}
function renderDetail() {
    const a = state.account, mesa = state.mesas.find(m => Number(m.id) === state.mesaId);
    $('detailTitle').textContent = `Mesa ${a?.mesaNumero || mesa?.numero || ''}`;
    $('detailMeta').textContent = a ? `Atención #${a.id} · Abierta ${UI.formatearFechaHora(a.abiertaEn)}` : 'Cuenta acumulada de salón';
    $('attentionBadge').innerHTML = a ? badge(a.estado) : '';
    $('accountContent').hidden = !a;
    if (state.loading && !a) showError('attentionMessage', 'Consultando la atención de la mesa…');
    else if (a && state.fresh) showError('attentionMessage', '');
    if (a) {
        $('consumption').textContent = money(a.consumo); $('paidTotal').textContent = money(a.pagosCompletados); $('balanceTotal').textContent = money(a.saldoPendiente);
        $('orderCount').textContent = a.pedidos.length;
        $('ordersBody').innerHTML = a.pedidos.map(p => `<tr><td><strong>${esc(p.numeroPedido)}</strong>${badge(p.estado)}</td><td>${esc(money(p.total))}</td><td>${esc(money(p.pagado))}</td><td>${esc(money(p.saldo))}</td></tr>`).join('') || '<tr><td colspan="4">Esta atención todavía no tiene comandas.</td></tr>';
        const receipts = localReceipts(), localPaid = receipts.reduce((sum, r) => sum + cents(r.monto), 0);
        const previous = Math.max(0, cents(a.pagosCompletados) - localPaid);
        $('previousPayments').textContent = previous ? `${money(previous / 100)} registrados sin comprobante guardado en este navegador.` : 'Consulta los comprobantes confirmados desde este navegador.';
        $('attentionPayments').innerHTML = receipts.map(r => receiptHtml(r)).join('') || empty('No hay comprobantes locales de esta atención.');
    }
    renderPending(); syncControls();
}
function parseAmount(value) {
    const text = String(value ?? '').trim();
    if (!/^\d{1,8}(\.\d{1,2})?$/.test(text)) return null;
    const [whole, decimal = ''] = text.split('.'); return Number(whole) * 100 + Number(decimal.padEnd(2, '0'));
}
function isPendingHere() { return Boolean(state.pending && state.pending.atencionId === state.account?.id); }
function canChargeContext() { return isCashier() && state.fresh && state.account?.estado === 'CUENTA_SOLICITADA' && cents(state.account.saldoPendiente) > 0 && !state.pending && state.storageOk && hasLock() && !state.busy && !state.loading; }
function validForm() {
    const amount = parseAmount($('paymentAmount').value), received = parseAmount($('receivedAmount').value), cash = $('paymentMethod').value === 'EFECTIVO';
    return amount !== null && amount > 0 && amount <= cents(state.account?.saldoPendiente) && (cash ? received !== null && received >= amount : $('paymentReference').value.trim().length > 0) && $('manualConfirmation').checked;
}
function canClose(account = state.account) { return Boolean(isCashier() && state.fresh && account?.estado === 'CUENTA_SOLICITADA' && cents(account.saldoPendiente) === 0 && account.pedidos.every(p => ['ENTREGADO', 'CANCELADO'].includes(p.estado)) && !state.pending && !state.busy && !state.loading); }
function syncControls() {
    const a = state.account, pending = isPendingHere(), cash = $('paymentMethod').value === 'EFECTIVO';
    $('paymentFields').disabled = !canChargeContext();
    $('cashFields').hidden = !cash; $('referenceFields').hidden = cash; $('changeBox').hidden = !cash;
    $('receivedAmount').required = cash; $('receivedAmount').disabled = !cash;
    $('paymentReference').required = !cash; $('paymentReference').disabled = cash;
    $('paymentAmount').max = pending ? '99999999.99' : String(Math.min(99999999.99, Number(a?.saldoPendiente || 0)));
    const amount = parseAmount($('paymentAmount').value), received = parseAmount($('receivedAmount').value);
    $('changeAmount').textContent = amount !== null && received !== null ? (received >= amount ? money((received - amount) / 100) : 'Insuficiente') : 'S/ 0.00';
    $('changeBox').classList.toggle('invalid', amount !== null && received !== null && received < amount);
    $('methodHint').textContent = cash ? 'Cuenta el efectivo y entrega el vuelto indicado.' : 'Realiza y verifica el pago fuera del sistema. No se conecta al POS físico ni se cargan tarjetas desde esta pantalla.';
    $('confirmationText').textContent = cash ? 'Confirmo que recibí el efectivo y verifiqué el importe.' : 'Confirmo que verifiqué el pago externo y su comprobante por este importe.';
    $('confirmPayment').textContent = state.busy ? 'Procesando…' : pending ? 'Reintentar la misma operación' : 'Confirmar cobro';
    $('confirmPayment').disabled = pending ? state.busy || state.loading || !state.storageOk || !hasLock() || !isCashier() : !canChargeContext() || !validForm();
    $('operationInfo').textContent = pending ? `Clave conservada: ${state.pending.payload.operacionId}. El reintento no crea otro cobro.` : 'La confirmación se registra en el servidor una sola vez por operación.';
    $('paymentHint').textContent = pending ? 'El resultado está por verificar. Conservamos los datos originales; reintenta sin volver a recibir ni solicitar el pago.' : !isCashier() ? 'Solo CAJERO puede registrar cobros.' : state.pending ? 'Resuelve primero la operación pendiente que aparece arriba.' : !hasLock() ? 'Para confirmar cobros usa un navegador actualizado en localhost o una conexión segura.' : !state.storageOk ? 'No se pudo asegurar el almacenamiento de la operación.' : !state.fresh ? 'Actualiza la cuenta antes de registrar un cobro.' : a?.estado === 'CERRADA' ? 'Esta atención ya está cerrada.' : a?.estado !== 'CUENTA_SOLICITADA' ? 'El mozo debe solicitar la cuenta antes de cobrar.' : cents(a?.saldoPendiente) === 0 ? 'La cuenta no tiene saldo pendiente.' : 'Verifica el método, el importe y el pago recibido antes de confirmar.';
    $('openClose').disabled = !canClose();
    $('closeHint').textContent = a?.estado === 'CERRADA' ? 'Atención cerrada. La mesa se liberó al finalizar.' : state.pending ? 'Primero verifica el cobro pendiente.' : cents(a?.saldoPendiente) > 0 ? 'La mesa permanecerá ocupada mientras exista saldo pendiente.' : a?.pedidos.some(p => !['ENTREGADO', 'CANCELADO'].includes(p.estado)) ? 'El saldo está cubierto, pero aún hay comandas pendientes de servicio.' : a?.estado !== 'CUENTA_SOLICITADA' ? 'El mozo debe solicitar la cuenta antes del cierre.' : 'Saldo cero y comandas finalizadas. Puedes confirmar el cierre.';
    $('refresh').disabled = state.busy || state.loading || state.tablesLoading;
    $('logout').disabled = state.busy; $('backTables').disabled = state.busy; $('recoverPending').disabled = state.busy;
    document.querySelectorAll('[data-view],[data-mesa],[data-history-mesa]').forEach(b => b.disabled = state.busy || b.classList.contains('maintenance'));
    $('confirmClose').disabled = state.busy; $('cancelClose').disabled = state.busy;
}
function financialVersion(a) { return `${a.id}|${a.estado}|${cents(a.consumo)}|${cents(a.pagosCompletados)}|${cents(a.saldoPendiente)}|${a.pedidos.map(p => `${p.id}:${cents(p.total)}:${cents(p.pagado)}`).join(',')}`; }
function newOperationId() {
    if (crypto.randomUUID) return crypto.randomUUID();
    const b = crypto.getRandomValues(new Uint8Array(16)); b[6] = (b[6] & 15) | 64; b[8] = (b[8] & 63) | 128;
    const h = [...b].map(v => v.toString(16).padStart(2, '0')).join(''); return `${h.slice(0, 8)}-${h.slice(8, 12)}-${h.slice(12, 16)}-${h.slice(16, 20)}-${h.slice(20)}`;
}
function saveReceipt(res, pending) {
    if (!res || res.operacionId !== pending.payload.operacionId || res.atencionId !== pending.atencionId || !Array.isArray(res.pagos) || !res.pagos.length) throw new Error('No se recibió un comprobante verificable. Conservamos la clave para consultar el mismo cobro.');
    const account = validateAccount(res.cuenta);
    if (account.id !== pending.atencionId || account.mesaId !== pending.mesaId) throw new Error('El comprobante recibido no corresponde a la atención. Conserva la clave de operación.');
    const record = { operacionId: res.operacionId, atencionId: res.atencionId, mesaId: account.mesaId, mesaNumero: account.mesaNumero, metodoPago: res.metodoPago, monto: res.monto, montoRecibido: res.montoRecibido, vuelto: res.vuelto, fecha: res.pagos[0].fechaPago, referencia: res.pagos[0].referenciaTransaccion, cajeroNombre: res.pagos[0].cajeroNombreCompleto, pagos: res.pagos };
    state.history = [record, ...state.history.filter(r => r.operacionId !== res.operacionId)];
    if (state.historyOk) {
        try { localStorage.setItem(key('history'), JSON.stringify(state.history)); }
        catch (_) { storageWarning('El servidor confirmó el cobro, pero no se pudo guardar el comprobante local. Anota la clave de operación; la cuenta del servidor conserva el pago.'); }
    }
    return account;
}
async function submitPayment(event) {
    event.preventDefault();
    if (state.busy || !hasLock() || !isCashier() || (!isPendingHere() && (!canChargeContext() || !validForm()))) return;
    const recovering = isPendingHere(), intent = recovering ? structuredClone(state.pending) : null;
    const expected = state.account ? financialVersion(state.account) : null;
    const initial = recovering ? null : { operacionId: newOperationId(), metodoPago: $('paymentMethod').value, monto: parseAmount($('paymentAmount').value) / 100, montoRecibido: $('paymentMethod').value === 'EFECTIVO' ? parseAmount($('receivedAmount').value) / 100 : null, referenciaTransaccion: $('paymentMethod').value === 'EFECTIVO' ? null : $('paymentReference').value.trim(), confirmado: true };
    state.busy = true; showError('paymentError', ''); syncControls();
    let submitted = false, operation = intent;
    try {
        await navigator.locks.request(key('payment-lock'), async () => {
            const other = readPending();
            if (!recovering && other) { state.pending = other; restorePendingForm(); throw new Error('Otra pestaña tiene una operación pendiente. Recupérala antes de registrar un cobro nuevo.'); }
            if (recovering && other && other.payload.operacionId !== intent.payload.operacionId) { state.pending = other; throw new Error('La operación pendiente cambió en otra pestaña. Recupérala antes de continuar.'); }
            if (!recovering) {
                const fresh = await getAccount(state.account.id); state.account = fresh; state.fresh = true;
                if (financialVersion(fresh) !== expected) { $('manualConfirmation').checked = false; throw new Error('La cuenta cambió. Revisa el saldo y los comprobantes antes de confirmar otra operación.'); }
                operation = { userId: state.session.id, atencionId: fresh.id, mesaId: fresh.mesaId, mesaNumero: fresh.mesaNumero, payload: initial };
            }
            persistPending(operation); restorePendingForm(); renderPending(); syncControls();
            submitted = true;
            const res = await ApiClient.post(`/api/atenciones/${operation.atencionId}/cobros`, operation.payload);
            const account = saveReceipt(res?.datos, operation);
            clearPending(operation.payload.operacionId); state.account = account; state.fresh = true;
            resetForm(); restorePendingForm(); renderHistory(); renderTables();
            notify(`Cobro confirmado: ${money(res.datos.monto)}.${res.datos.metodoPago === 'EFECTIVO' ? ` Vuelto: ${money(res.datos.vuelto)}.` : ''}`);
        });
    } catch (error) {
        // Una respuesta de red/servidor incierta conserva EXACTAMENTE la misma clave y cuerpo.
        // Solo se libera una solicitud nueva rechazada de forma definitiva, nunca un reintento incierto.
        if (submitted && !recovering && error.status >= 400 && error.status < 500 && ![401, 403].includes(error.status)) clearPending(operation.payload.operacionId);
        $('manualConfirmation').checked = Boolean(state.pending && isPendingHere());
        showError('paymentError', errorText(error));
    } finally { state.busy = false; renderDetail(); renderHistory(); }
}
async function closeAttention(event) {
    event.preventDefault();
    if (state.busy || !isCashier() || !$('closeConfirmation').checked || closeAttentionId !== state.account?.id) return;
    state.busy = true; syncControls();
    try {
        const fresh = await getAccount(closeAttentionId); state.account = fresh; state.fresh = true;
        if (fresh.estado !== 'CERRADA') {
            if (state.pending || fresh.estado !== 'CUENTA_SOLICITADA' || cents(fresh.saldoPendiente) !== 0 || fresh.pedidos.some(p => !['ENTREGADO', 'CANCELADO'].includes(p.estado))) throw new Error('La atención todavía no puede cerrarse. Revisa el saldo y los estados de las comandas.');
            const closed = validateAccount((await ApiClient.post(`/api/atenciones/${closeAttentionId}/cerrar`, {}))?.datos);
            if (closed.id !== closeAttentionId || closed.mesaId !== fresh.mesaId || closed.estado !== 'CERRADA') throw new Error('No se recibió una confirmación de cierre verificable.');
            state.account = closed;
        }
        $('closeDialog').close(); notify('Atención cerrada. La mesa quedó disponible.'); await refreshTables();
    } catch (error) {
        $('closeDialog').close(); state.fresh = false; showError('attentionMessage', `${errorText(error)} Actualiza la atención antes de reintentar; el cierre no se repite automáticamente.`);
    } finally { state.busy = false; renderDetail(); }
}
function configureEvents() {
    document.querySelectorAll('[data-view]').forEach(b => b.onclick = () => { if (!state.busy) { switchView(b.dataset.view); renderHistory(); } });
    $('backTables').onclick = () => { if (!state.busy) switchView('mesas'); };
    $('logout').onclick = () => { if (!state.busy) AuthGuard.cerrarSesion('/login.html'); };
    $('refresh').onclick = async () => { if (state.busy || state.loading) return; await refreshTables(); if (state.view === 'detalle') await refreshAccount(); };
    document.querySelectorAll('[data-filter]').forEach(b => b.onclick = () => { state.filter = b.dataset.filter; renderTables(); });
    $('tableSearch').oninput = e => { state.search = e.target.value; renderTables(); };
    $('tablesGrid').onclick = e => { const b = e.target.closest('[data-mesa]'); if (b && !b.disabled) selectMesa(b.dataset.mesa); };
    $('historySearch').oninput = e => { state.historySearch = e.target.value; renderHistory(); };
    $('historyList').onclick = e => { const b = e.target.closest('[data-history-mesa]'); if (b && !b.disabled) selectMesa(Number(b.dataset.historyMesa), Number(b.dataset.historyAttention)); };
    $('recoverPending').onclick = () => { if (state.pending && !state.busy) selectMesa(state.pending.mesaId, state.pending.atencionId); };
    $('paymentForm').onsubmit = submitPayment;
    $('paymentForm').oninput = () => syncControls();
    $('paymentMethod').onchange = () => { $('manualConfirmation').checked = false; syncControls(); };
    $('openClose').onclick = () => { if (!canClose()) return; closeAttentionId = state.account.id; $('closeTitle').textContent = `Cerrar mesa ${state.account.mesaNumero}`; $('closeConfirmation').checked = false; $('closeDialog').showModal(); };
    $('cancelClose').onclick = () => { if (!state.busy) $('closeDialog').close(); };
    $('closeDialog').addEventListener('cancel', event => { if (state.busy) event.preventDefault(); });
    $('closeForm').onsubmit = closeAttention;
    window.addEventListener('storage', event => {
        if (![key('pending'), key('history')].includes(event.key) || state.busy) return;
        loadLocal(); state.fresh = false; $('manualConfirmation').checked = false;
        renderPending(); renderHistory(); renderTables(); renderDetail();
    });
}
async function initialize() {
    state.session = await AuthGuard.verificarRol(['CAJERO', 'ADMIN']); if (!state.session) return;
    $('sessionInfo').textContent = `${state.session.nombreCompleto} · ${AuthGuard.etiquetaRol(state.session.rol)}`;
    $('roleNotice').hidden = isCashier();
    loadLocal(); configureEvents(); renderHistory(); renderPending(); syncControls(); await refreshTables();
    // Lecturas periodicas sin interrumpir el formulario, un cobro pendiente o el dialogo de cierre.
    setInterval(async () => {
        if (document.hidden || state.busy || state.loading || state.tablesLoading || $('closeDialog').open || state.pending || $('paymentForm').contains(document.activeElement)) return;
        await refreshTables(); if (state.view === 'detalle') await refreshAccount();
    }, 30000);
}

await initialize();
