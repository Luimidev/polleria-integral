import { ApiClient } from '/shared/js/api-client.js';
import { AuthGuard, CLAVE_CONTEXTO_CLIENTE } from '/shared/js/auth-guard.js';
import { UI } from '/shared/js/ui-components.js';

const COSTO_DELIVERY = 6.00;
const INTERVALO_REFRESCO_PEDIDOS_MS = 15000;
const INTERVALO_ROTACION_HERO_MS = 4000;
const TOTAL_SLIDES_HERO = 3;
const MAX_PROMOCIONES_INICIO = 3;
const MAX_PRODUCTOS_DESTACADOS_INICIO = 4;

/**
 * Estructura preparada para datos institucionales verificados del restaurante.
 * Se mantienen en null mientras no existan datos oficiales confirmados para no mostrar información ficticia.
 */
const CONFIG_INSTITUCIONAL_VERIFICADA = {
    telefono: null,
    direccion: null,
    email: null,
    horario: null,
    redes: {
        facebook: null,
        instagram: null,
        whatsapp: null
    }
};

const IMAGENES_RESPALDO = {
    pollo: 'https://peru.info/archivos/publicacion/publicacion_20260717_175804.jpg',
    parrilla: 'https://encrypted-tbn0.gstatic.com/images?q=tbn:ANd9GcTQH8cHjAKkei6xXbStTeP6DKx44q5SUPbBWEedLQuEk8_pe12cR7Z8BdcU&s=10',
    complemento: 'https://encrypted-tbn0.gstatic.com/images?q=tbn:ANd9GcT7RXFyWBYHmdnRE4iTqfreAxIOk9y4MZXEWQgInNi5uEIcW14zAsXvVBw&s=10',
    ensalada: 'https://images.unsplash.com/photo-1512621776951-a57141f2eefd?auto=format&fit=crop&w=600&q=80',
    postre: 'https://images.aws.nestle.recipes/original/2024_10_23T08_34_55_badun_images.badun.es_pastelitos_de_chocolate_blanco_y_queso_con_fresas.jpg',
    bebida: 'https://trexperienceperu.com/sites/default/files/peruvian-pisco-sour.webp',
    combo: 'https://images.unsplash.com/photo-1555939594-58d7cb561ad1?auto=format&fit=crop&w=800&q=80'
};

const estado = {
    sesion: null,
    categorias: [],
    productos: [],
    promociones: [],
    mesas: [],
    misPedidos: [],
    misReservas: [],
    carrito: [], // { tipo: 'PRODUCTO'|'PROMOCION', id, nombre, precioUnitario, cantidad, notasCocina }
    pasoCarrito: 'revision', // 'revision' | 'entrega'
    pedidoPagoActual: null,
    productoDetalleActual: null,
    detalleCantidad: 1,
    detalleOpcionesSeleccionadas: {
        presa: '',
        ensalada: '',
        cremas: []
    },
    pestanaActiva: 'inicio', // 'inicio' | 'menu' | 'promos' | 'pedidos' | 'cuenta'
    categoriaActivaId: '',
    textoBusqueda: '',
    accionPendiente: null,
    cargandoMisPedidos: false,
    intervaloRefrescoId: null,
    errorAutoRefrescoNotificado: false,
    heroSlideActual: 0,
    heroIntervaloId: null,
    heroPausadoPorInteraccion: false,
    heroTouchInicioX: null,
    heroTouchInicioY: null,
    estadoCargaCatalogo: {
        categorias: 'cargando', // 'cargando' | 'listo' | 'error'
        productos: 'cargando',
        promociones: 'cargando'
    },
    erroresCargaCatalogo: {
        categorias: null,
        productos: null,
        promociones: null
    }
};

function obtenerImagenRespaldoPorTexto(texto = '') {
    const t = String(texto || '').toLowerCase();
    if (t.includes('parrilla') || t.includes('anticucho') || t.includes('churrasco') || t.includes('bife') || t.includes('mollej')) {
        return IMAGENES_RESPALDO.parrilla;
    }
    if (t.includes('bebida') || t.includes('gaseosa') || t.includes('chicha') || t.includes('agua') || t.includes('inca') || t.includes('coca') || t.includes('refresco')) {
        return IMAGENES_RESPALDO.bebida;
    }
    if (t.includes('postre') || t.includes('dulce') || t.includes('helado') || t.includes('torta') || t.includes('picarones')) {
        return IMAGENES_RESPALDO.postre;
    }
    if (t.includes('ensalada')) {
        return IMAGENES_RESPALDO.ensalada;
    }
    if (t.includes('papa') || t.includes('complemento') || t.includes('guarnici') || t.includes('chaufa') || t.includes('porci')) {
        return IMAGENES_RESPALDO.complemento;
    }
    return IMAGENES_RESPALDO.pollo;
}

function obtenerImagenProducto(prod) {
    if (prod?.imagenUrl && String(prod.imagenUrl).trim() !== '') {
        return prod.imagenUrl;
    }
    return obtenerImagenRespaldoPorTexto(`${prod?.nombre || ''} ${prod?.categoriaNombre || ''}`);
}

function obtenerImagenPromocion(promo) {
    if (promo?.imagenUrl && String(promo.imagenUrl).trim() !== '') {
        return promo.imagenUrl;
    }
    return IMAGENES_RESPALDO.combo;
}

function obtenerInicialesNombre(nombreCompleto = '') {
    const partes = String(nombreCompleto || '').trim().split(/\s+/).filter(Boolean);
    if (partes.length === 0) return 'CL';
    if (partes.length === 1) return partes[0].slice(0, 2).toUpperCase();
    return (partes[0][0] + partes[1][0]).toUpperCase();
}

/* =========================================================
   GESTIÓN SEGURA DE CONTEXTO EN SESSIONSTORAGE
   ========================================================= */

function leerContextoClienteGuardado() {
    try {
        const raw = window.sessionStorage.getItem(CLAVE_CONTEXTO_CLIENTE);
        if (!raw) return null;
        return JSON.parse(raw);
    } catch (_) {
        return null;
    }
}

function guardarContextoCliente() {
    try {
        const contexto = {
            propietarioId: estado.sesion ? estado.sesion.id : null,
            carrito: Array.isArray(estado.carrito) ? estado.carrito : [],
            borradorPedido: {
                tipoPedido: obtenerTipoPedidoSeleccionado(),
                direccionEntrega: document.getElementById('ped-direccion')?.value || '',
                referenciaDireccion: document.getElementById('ped-referencia')?.value || '',
                telefonoDestinatario: document.getElementById('ped-telefono')?.value || '',
                observacionesGenerales: document.getElementById('ped-observaciones')?.value || ''
            },
            borradorReserva: {
                mesaId: document.getElementById('res-mesa-id')?.value || '',
                fechaHora: document.getElementById('res-fecha-hora')?.value || '',
                cantidadPersonas: document.getElementById('res-personas')?.value || '4',
                duracionEstimadaMin: document.getElementById('res-duracion')?.value || '90',
                observaciones: document.getElementById('res-observaciones')?.value || ''
            },
            accionPendiente: estado.accionPendiente
        };
        window.sessionStorage.setItem(CLAVE_CONTEXTO_CLIENTE, JSON.stringify(contexto));
    } catch (_) {
        // Ignorar si sessionStorage está restringido
    }
}

function sincronizarContextoSegunSesion(sesionActual) {
    const guardado = leerContextoClienteGuardado();

    if (!sesionActual) {
        if (guardado && guardado.propietarioId !== null && guardado.propietarioId !== undefined) {
            AuthGuard.limpiarContextoCliente();
            estado.carrito = [];
            estado.accionPendiente = null;
            return;
        }
        if (guardado && Array.isArray(guardado.carrito)) {
            estado.carrito = guardado.carrito;
            estado.accionPendiente = guardado.accionPendiente || null;
            restaurarBorradoresEnFormulario(guardado, false);
        }
        return;
    }

    if (guardado && guardado.propietarioId !== null && guardado.propietarioId !== undefined && guardado.propietarioId !== sesionActual.id) {
        AuthGuard.limpiarContextoCliente();
        estado.carrito = [];
        estado.accionPendiente = null;
        return;
    }

    if (guardado) {
        if (Array.isArray(guardado.carrito) && guardado.carrito.length > 0 && estado.carrito.length === 0) {
            estado.carrito = guardado.carrito;
        }
        if (guardado.accionPendiente && !estado.accionPendiente) {
            estado.accionPendiente = guardado.accionPendiente;
        }
        restaurarBorradoresEnFormulario(guardado, true);
    }

    guardarContextoCliente();
}

function restaurarBorradoresEnFormulario(guardado, autenticado) {
    if (!guardado) return;

    if (guardado.borradorPedido) {
        const bp = guardado.borradorPedido;
        if (bp.tipoPedido) {
            const radio = document.querySelector(`input[name="tipoPedido"][value="${bp.tipoPedido}"]`);
            if (radio) {
                radio.checked = true;
                const contenedorDelivery = document.getElementById('campos-delivery-cliente');
                if (bp.tipoPedido === 'DELIVERY') {
                    contenedorDelivery?.classList.remove('hidden');
                } else {
                    contenedorDelivery?.classList.add('hidden');
                }
            }
        }
        if (autenticado) {
            if (bp.direccionEntrega && document.getElementById('ped-direccion')) {
                document.getElementById('ped-direccion').value = bp.direccionEntrega;
            }
            if (bp.referenciaDireccion && document.getElementById('ped-referencia')) {
                document.getElementById('ped-referencia').value = bp.referenciaDireccion;
            }
            if (bp.telefonoDestinatario && document.getElementById('ped-telefono')) {
                document.getElementById('ped-telefono').value = bp.telefonoDestinatario;
            }
        }
        if (bp.observacionesGenerales && document.getElementById('ped-observaciones')) {
            document.getElementById('ped-observaciones').value = bp.observacionesGenerales;
        }
    }

    if (guardado.borradorReserva) {
        const br = guardado.borradorReserva;
        if (br.fechaHora && document.getElementById('res-fecha-hora')) {
            document.getElementById('res-fecha-hora').value = br.fechaHora;
        }
        if (br.cantidadPersonas && document.getElementById('res-personas')) {
            document.getElementById('res-personas').value = br.cantidadPersonas;
        }
        if (br.duracionEstimadaMin && document.getElementById('res-duracion')) {
            document.getElementById('res-duracion').value = br.duracionEstimadaMin;
        }
        if (br.observaciones && document.getElementById('res-observaciones')) {
            document.getElementById('res-observaciones').value = br.observaciones;
        }
    }
}

function limpiarDatosPrivadosEnPantalla() {
    AuthGuard.limpiarContextoCliente();
    estado.sesion = null;
    estado.misPedidos = [];
    estado.misReservas = [];
    estado.carrito = [];
    estado.pedidoPagoActual = null;
    estado.accionPendiente = null;

    const inputDir = document.getElementById('ped-direccion');
    const inputRef = document.getElementById('ped-referencia');
    const inputTel = document.getElementById('ped-telefono');
    const inputObs = document.getElementById('ped-observaciones');
    if (inputDir) inputDir.value = '';
    if (inputRef) inputRef.value = '';
    if (inputTel) inputTel.value = '';
    if (inputObs) inputObs.value = '';

    const contPedidos = document.getElementById('contenedor-mis-pedidos');
    if (contPedidos) {
        contPedidos.innerHTML = '<p class="text-sm text-[#665e57]">Inicia sesión para consultar tus pedidos.</p>';
    }
    const contReservas = document.getElementById('contenedor-mis-reservas');
    if (contReservas) {
        contReservas.innerHTML = '<p class="text-xs text-[#665e57]">Inicia sesión para consultar tus reservas registradas.</p>';
    }

    actualizarInterfazSegunSesion();
    renderizarCarrito();
}

async function manejarSesionExpirada(mensaje = 'Tu sesión ha expirado. Inicia sesión nuevamente para continuar.') {
    detenerAutoRefrescoSeguimiento();
    limpiarDatosPrivadosEnPantalla();
    await cargarMesasSegunSesion();
    if (estado.pestanaActiva === 'pedidos') {
        await cambiarPestana('inicio');
    }
    abrirModalAuth(null, mensaje);
}

/* =========================================================
   INICIALIZACIÓN Y ESTADO DE SESIÓN
   ========================================================= */

function inicializarFooterInstitucional() {
    const elAnio = document.getElementById('footer-anio-actual');
    if (elAnio) {
        elAnio.textContent = String(new Date().getFullYear());
    }

    const contContacto = document.getElementById('footer-contacto-verificado');
    if (contContacto && (CONFIG_INSTITUCIONAL_VERIFICADA.telefono || CONFIG_INSTITUCIONAL_VERIFICADA.direccion || CONFIG_INSTITUCIONAL_VERIFICADA.email)) {
        const lineas = [];
        if (CONFIG_INSTITUCIONAL_VERIFICADA.direccion) {
            lineas.push(`<p><strong class="text-white">Dirección:</strong> ${UI.escaparHtml(CONFIG_INSTITUCIONAL_VERIFICADA.direccion)}</p>`);
        }
        if (CONFIG_INSTITUCIONAL_VERIFICADA.telefono) {
            lineas.push(`<p><strong class="text-white">Teléfono:</strong> ${UI.escaparHtml(CONFIG_INSTITUCIONAL_VERIFICADA.telefono)}</p>`);
        }
        if (CONFIG_INSTITUCIONAL_VERIFICADA.email) {
            lineas.push(`<p><strong class="text-white">Correo:</strong> ${UI.escaparHtml(CONFIG_INSTITUCIONAL_VERIFICADA.email)}</p>`);
        }
        contContacto.innerHTML = lineas.join('');
        contContacto.classList.remove('hidden');
    }

    const contHorario = document.getElementById('footer-horario-verificado');
    if (contHorario && CONFIG_INSTITUCIONAL_VERIFICADA.horario) {
        contHorario.innerHTML = `<p><strong class="text-white">Horario:</strong> ${UI.escaparHtml(CONFIG_INSTITUCIONAL_VERIFICADA.horario)}</p>`;
        contHorario.classList.remove('hidden');
    }

    const contRedes = document.getElementById('footer-redes-verificadas');
    const redes = CONFIG_INSTITUCIONAL_VERIFICADA.redes || {};
    if (contRedes && (redes.facebook || redes.instagram || redes.whatsapp)) {
        const enlaces = [];
        if (redes.facebook) {
            enlaces.push(`<a href="${UI.escaparHtml(redes.facebook)}" target="_blank" rel="noopener noreferrer" class="px-2.5 py-1 rounded bg-[#38271e] hover:bg-[#4d3529] text-white text-[11px] font-semibold transition">Facebook</a>`);
        }
        if (redes.instagram) {
            enlaces.push(`<a href="${UI.escaparHtml(redes.instagram)}" target="_blank" rel="noopener noreferrer" class="px-2.5 py-1 rounded bg-[#38271e] hover:bg-[#4d3529] text-white text-[11px] font-semibold transition">Instagram</a>`);
        }
        if (redes.whatsapp) {
            enlaces.push(`<a href="${UI.escaparHtml(redes.whatsapp)}" target="_blank" rel="noopener noreferrer" class="px-2.5 py-1 rounded bg-[#38271e] hover:bg-[#4d3529] text-white text-[11px] font-semibold transition">WhatsApp</a>`);
        }
        contRedes.innerHTML = enlaces.join('');
        contRedes.classList.remove('hidden');
    }
}

function ocultarPreloaderInicial() {
    const preloader = document.getElementById('preloader-inicial');
    if (!preloader || preloader.classList.contains('preloader-oculto')) {
        return;
    }
    preloader.classList.add('preloader-oculto');
    window.setTimeout(() => {
        if (preloader.parentNode) {
            preloader.remove();
        }
    }, 480);
}

function esRecargaDelNavegador() {
    try {
        const entradas = window.performance?.getEntriesByType?.('navigation');
        if (Array.isArray(entradas) && entradas.length > 0) {
            return entradas[0].type === 'reload';
        }
        return window.performance?.navigation?.type === 1;
    } catch (_) {
        return false;
    }
}

async function inicializarPortalCliente() {
    try {
        // Limpiar cualquier texto de búsqueda autocompletado por el navegador al recargar
        const inputBuscarHeader = document.getElementById('input-buscar-cliente');
        const inputBuscarMenu = document.getElementById('input-buscar-menu');
        if (inputBuscarHeader) inputBuscarHeader.value = '';
        if (inputBuscarMenu) inputBuscarMenu.value = '';
        estado.textoBusqueda = '';
        estado.categoriaActivaId = '';

        inicializarFooterInstitucional();
        inicializarCarruselHero();

        const fechaSugerida = new Date(Date.now() + 2 * 60 * 60 * 1000);
        fechaSugerida.setMinutes(0, 0, 0);
        const isoLocal = new Date(fechaSugerida.getTime() - fechaSugerida.getTimezoneOffset() * 60000)
            .toISOString()
            .slice(0, 16);
        const elFechaRes = document.getElementById('res-fecha-hora');
        if (elFechaRes) {
            elFechaRes.value = isoLocal;
        }

        const sesion = await AuthGuard.obtenerSesionActiva();
        estado.sesion = sesion;

        sincronizarContextoSegunSesion(sesion);
        actualizarInterfazSegunSesion();
        configurarEventos();

        // Establecer Inicio como sección predeterminada y mostrar el primer banner del carrusel
        await cambiarPestana('inicio');
        mostrarSlideHero(0);

        await cargarDatosCatalogoYMesas();

        const recarga = esRecargaDelNavegador();
        const vieneDeLogin = String(document.referrer || '').includes('/login.html');

        if (recarga) {
            // Al recargar con F5 o Ctrl+F5, garantizar regreso a Inicio conservando sesión y carrito
            estado.accionPendiente = null;
            guardarContextoCliente();
            if (window.location.hash || window.location.search) {
                window.history.replaceState(null, '', window.location.pathname);
            }
            await cambiarPestana('inicio');
            mostrarSlideHero(0);
        } else {
            await aplicarNavegacionInicialPorHashOParametro();

            if (estado.sesion && estado.accionPendiente) {
                const accion = estado.accionPendiente;
                estado.accionPendiente = null;
                guardarContextoCliente();
                if (vieneDeLogin) {
                    await ejecutarAccionPendientePostLogin(accion);
                }
            }
        }

        iniciarAutoRefrescoSeguimiento();
    } finally {
        ocultarPreloaderInicial();
    }
}

function actualizarInterfazSegunSesion() {
    const sesion = estado.sesion;
    const elHeaderNombre = document.getElementById('header-cliente-nombre');
    const btnLoginHeader = document.getElementById('btn-header-login');
    const btnLogoutHeader = document.getElementById('btn-logout-cliente');
    const linkPanelOperativo = document.getElementById('link-panel-operativo');
    const panelVisitanteCuenta = document.getElementById('cuenta-panel-visitante');
    const panelAutenticadoCuenta = document.getElementById('cuenta-panel-autenticado');

    if (!sesion) {
        if (elHeaderNombre) elHeaderNombre.textContent = 'Explora nuestra carta oficial';
        btnLoginHeader?.classList.remove('hidden');
        btnLogoutHeader?.classList.add('hidden');
        linkPanelOperativo?.classList.add('hidden');
        panelVisitanteCuenta?.classList.remove('hidden');
        panelAutenticadoCuenta?.classList.add('hidden');
        return;
    }

    if (elHeaderNombre) {
        elHeaderNombre.textContent = `${sesion.nombreCompleto} (${sesion.email})`;
    }
    btnLoginHeader?.classList.add('hidden');
    btnLogoutHeader?.classList.remove('hidden');

    if (linkPanelOperativo) {
        if (sesion.rol === 'MOZO' || sesion.rol === 'COCINERO' || sesion.rol === 'REPARTIDOR') {
            linkPanelOperativo.href = sesion.rutaDestino || '/index.html';
            linkPanelOperativo.textContent = `Panel ${AuthGuard.etiquetaRol(sesion.rol)}`;
            linkPanelOperativo.classList.remove('hidden');
        } else if (sesion.rol === 'ADMIN') {
            linkPanelOperativo.href = '/admin/index.html';
            linkPanelOperativo.textContent = 'Panel Motorizado';
            linkPanelOperativo.classList.remove('hidden');
        } else {
            linkPanelOperativo.classList.add('hidden');
        }
    }

    const inputDir = document.getElementById('ped-direccion');
    const inputTel = document.getElementById('ped-telefono');
    if (sesion.direccion && inputDir && !inputDir.value) {
        inputDir.value = sesion.direccion;
    }
    if (sesion.telefono && inputTel && !inputTel.value) {
        inputTel.value = sesion.telefono;
    }

    panelVisitanteCuenta?.classList.add('hidden');
    panelAutenticadoCuenta?.classList.remove('hidden');
    renderizarVistaCuenta();
}

/* =========================================================
   MODAL DE AUTENTICACIÓN CONTEXTUAL
   ========================================================= */

function abrirModalAuth(accionPendiente = null, mensajeContexto = null) {
    estado.accionPendiente = accionPendiente;
    guardarContextoCliente();

    const modal = document.getElementById('modal-auth-cliente');
    const alerta = document.getElementById('alerta-modal-auth');
    const textoContexto = document.getElementById('modal-auth-mensaje-contexto');
    const inputEmail = document.getElementById('modal-login-email');
    const inputPass = document.getElementById('modal-login-password');

    if (alerta) {
        alerta.classList.add('hidden');
        alerta.innerHTML = '';
    }
    if (textoContexto) {
        textoContexto.textContent = mensajeContexto
            || 'Ingresa con tu correo y contraseña. Tu carrito y selección actual se conservarán automáticamente.';
    }
    if (inputPass) {
        inputPass.value = '';
    }

    modal?.classList.remove('hidden');
    inputEmail?.focus();
}

function cerrarModalAuth(limpiarAccion = true) {
    document.getElementById('modal-auth-cliente')?.classList.add('hidden');
    const inputPass = document.getElementById('modal-login-password');
    if (inputPass) inputPass.value = '';
    if (limpiarAccion) {
        estado.accionPendiente = null;
        guardarContextoCliente();
    }
}

function mostrarErrorModalAuth(error) {
    const alerta = document.getElementById('alerta-modal-auth');
    if (!alerta) return;
    alerta.classList.remove('hidden');
    let html = `<strong>${UI.escaparHtml(error.message || 'Credenciales inválidas')}</strong>`;
    if (error.erroresValidacion) {
        const items = Object.entries(error.erroresValidacion)
            .map(([campo, msg]) => `<li>&bull; <strong>${UI.escaparHtml(campo)}</strong>: ${UI.escaparHtml(msg)}</li>`)
            .join('');
        html += `<ul class="mt-1.5 space-y-0.5">${items}</ul>`;
    }
    alerta.innerHTML = html;
}

async function enviarLoginModal(e) {
    e.preventDefault();
    const email = document.getElementById('modal-login-email')?.value.trim() || '';
    const password = document.getElementById('modal-login-password')?.value || '';
    const btn = document.getElementById('btn-submit-modal-login');
    const alerta = document.getElementById('alerta-modal-auth');

    if (alerta) {
        alerta.classList.add('hidden');
        alerta.innerHTML = '';
    }

    if (btn) {
        btn.disabled = true;
        btn.textContent = 'Verificando...';
    }

    try {
        const respuesta = await AuthGuard.iniciarSesion(email, password);
        const datosAuth = respuesta?.datos;

        if (datosAuth && !['CLIENTE', 'ADMIN'].includes(datosAuth.rol)) {
            AuthGuard.limpiarContextoCliente();
            await AuthGuard.redirigirSegunRol(datosAuth);
            return;
        }

        const accion = estado.accionPendiente;
        estado.sesion = datosAuth;
        sincronizarContextoSegunSesion(datosAuth);
        actualizarInterfazSegunSesion();
        await cargarMesasSegunSesion();

        cerrarModalAuth(false);
        estado.accionPendiente = null;
        guardarContextoCliente();

        UI.mostrarToast(`Bienvenido, ${datosAuth.nombreCompleto}`, 'exito');

        if (accion) {
            await ejecutarAccionPendientePostLogin(accion);
        } else if (estado.pestanaActiva === 'cuenta') {
            await sincronizarResumenCuenta();
        }
    } catch (error) {
        mostrarErrorModalAuth(error);
    } finally {
        if (btn) {
            btn.disabled = false;
            btn.textContent = 'Iniciar Sesión';
        }
    }
}

async function ejecutarAccionPendientePostLogin(accion) {
    if (!accion || !accion.tipo) return;

    if (accion.tipo === 'ABRIR_PEDIDOS') {
        await cambiarPestana('pedidos');
    } else if (accion.tipo === 'CONFIRMAR_PEDIDO') {
        await cambiarPestana('menu');
        mostrarPasoCarrito('entrega');
        const formCarrito = document.getElementById('form-nuevo-pedido-cliente');
        formCarrito?.scrollIntoView({ behavior: 'smooth', block: 'start' });
        UI.mostrarToast('Sesión iniciada. Revisa los datos de entrega y confirma tu pedido.', 'info');
    } else if (accion.tipo === 'CONFIRMAR_RESERVA') {
        await cambiarPestana('cuenta');
        const formReserva = document.getElementById('form-nueva-reserva-cliente');
        formReserva?.scrollIntoView({ behavior: 'smooth', block: 'start' });
        UI.mostrarToast('Sesión iniciada. Ya puedes registrar tu reserva de mesa.', 'info');
    } else if (accion.tipo === 'ABRIR_CUENTA') {
        await cambiarPestana('cuenta');
    }
}

/* =========================================================
   CARRUSEL DE BANNERS PRINCIPAL (HERO)
   ========================================================= */

function usuarioPrefiereMovimientoReducido() {
    try {
        return Boolean(window.matchMedia && window.matchMedia('(prefers-reduced-motion: reduce)').matches);
    } catch (_) {
        return false;
    }
}

function mostrarSlideHero(indice) {
    const nuevoIndice = ((indice % TOTAL_SLIDES_HERO) + TOTAL_SLIDES_HERO) % TOTAL_SLIDES_HERO;
    estado.heroSlideActual = nuevoIndice;

    document.querySelectorAll('[data-hero-slide]').forEach(slide => {
        const idx = Number(slide.getAttribute('data-hero-slide'));
        const activo = idx === nuevoIndice;
        slide.setAttribute('aria-hidden', activo ? 'false' : 'true');
        if (activo) {
            slide.classList.remove('opacity-0', 'z-0', 'pointer-events-none', 'select-none');
            slide.classList.add('opacity-100', 'z-10', 'pointer-events-auto');
        } else {
            slide.classList.remove('opacity-100', 'z-10', 'pointer-events-auto');
            slide.classList.add('opacity-0', 'z-0', 'pointer-events-none', 'select-none');
        }
    });

    document.querySelectorAll('[data-hero-dot]').forEach(dot => {
        const idx = Number(dot.getAttribute('data-hero-dot'));
        const activo = idx === nuevoIndice;
        dot.setAttribute('aria-current', activo ? 'true' : 'false');
        dot.className = activo
            ? 'w-6 h-2 rounded-full bg-[#7c6034] transition-all duration-300'
            : 'w-2 h-2 rounded-full bg-[#d4c6b4] hover:bg-[#a89886] transition-all duration-300';
    });
}

function detenerRotacionHero() {
    if (estado.heroIntervaloId !== null) {
        window.clearInterval(estado.heroIntervaloId);
        estado.heroIntervaloId = null;
    }
}

function iniciarRotacionHero() {
    detenerRotacionHero();
    if (usuarioPrefiereMovimientoReducido() || document.hidden || estado.pestanaActiva !== 'inicio' || estado.heroPausadoPorInteraccion) {
        return;
    }
    estado.heroIntervaloId = window.setInterval(() => {
        if (!document.hidden && estado.pestanaActiva === 'inicio' && !estado.heroPausadoPorInteraccion) {
            mostrarSlideHero(estado.heroSlideActual + 1);
        }
    }, INTERVALO_ROTACION_HERO_MS);
}

function inicializarCarruselHero() {
    const contenedor = document.getElementById('hero-carrusel-contenedor');
    if (!contenedor) return;

    mostrarSlideHero(0);

    document.getElementById('btn-hero-prev')?.addEventListener('click', () => {
        mostrarSlideHero(estado.heroSlideActual - 1);
        iniciarRotacionHero();
    });

    document.getElementById('btn-hero-next')?.addEventListener('click', () => {
        mostrarSlideHero(estado.heroSlideActual + 1);
        iniciarRotacionHero();
    });

    document.querySelectorAll('[data-hero-dot]').forEach(dot => {
        dot.addEventListener('click', () => {
            const idx = Number(dot.getAttribute('data-hero-dot'));
            mostrarSlideHero(idx);
            iniciarRotacionHero();
        });
    });

    // Pausar cuando el usuario interactúa con el carrusel (mouse, foco o toque) y reanudar después
    contenedor.addEventListener('mouseenter', () => {
        estado.heroPausadoPorInteraccion = true;
        detenerRotacionHero();
    });

    contenedor.addEventListener('mouseleave', () => {
        estado.heroPausadoPorInteraccion = false;
        iniciarRotacionHero();
    });

    contenedor.addEventListener('focusin', () => {
        estado.heroPausadoPorInteraccion = true;
        detenerRotacionHero();
    });

    contenedor.addEventListener('focusout', (e) => {
        if (!contenedor.contains(e.relatedTarget)) {
            estado.heroPausadoPorInteraccion = false;
            iniciarRotacionHero();
        }
    });

    // Soporte de gestos de deslizamiento (swipe) en pantallas táctiles
    contenedor.addEventListener('touchstart', (e) => {
        estado.heroPausadoPorInteraccion = true;
        detenerRotacionHero();
        if (e.touches && e.touches.length === 1) {
            estado.heroTouchInicioX = e.touches[0].clientX;
            estado.heroTouchInicioY = e.touches[0].clientY;
        }
    }, { passive: true });

    contenedor.addEventListener('touchend', (e) => {
        if (estado.heroTouchInicioX !== null && e.changedTouches && e.changedTouches.length === 1) {
            const deltaX = e.changedTouches[0].clientX - estado.heroTouchInicioX;
            const deltaY = e.changedTouches[0].clientY - (estado.heroTouchInicioY ?? 0);
            if (Math.abs(deltaX) > 40 && Math.abs(deltaX) > Math.abs(deltaY)) {
                if (deltaX < 0) {
                    mostrarSlideHero(estado.heroSlideActual + 1);
                } else {
                    mostrarSlideHero(estado.heroSlideActual - 1);
                }
            }
        }
        estado.heroTouchInicioX = null;
        estado.heroTouchInicioY = null;
        estado.heroPausadoPorInteraccion = false;
        iniciarRotacionHero();
    }, { passive: true });

    // Detener rotación cuando la pestaña del navegador no está visible
    document.addEventListener('visibilitychange', () => {
        if (document.hidden) {
            detenerRotacionHero();
        } else {
            iniciarRotacionHero();
        }
    });

    iniciarRotacionHero();
}

/* =========================================================
   CONFIGURACIÓN DE EVENTOS Y NAVEGACIÓN DE 5 SECCIONES
   ========================================================= */

function configurarEventos() {
    document.getElementById('btn-header-login')?.addEventListener('click', () => {
        abrirModalAuth(null, 'Inicia sesión para gestionar tus pedidos, reservas y pagos.');
    });

    document.getElementById('btn-cuenta-abrir-login')?.addEventListener('click', () => {
        abrirModalAuth({ tipo: 'ABRIR_CUENTA' }, 'Inicia sesión para acceder a los datos de tu cuenta y tus reservas.');
    });

    document.getElementById('btn-cerrar-modal-auth')?.addEventListener('click', () => {
        cerrarModalAuth(true);
    });

    document.getElementById('modal-auth-cliente')?.addEventListener('click', (e) => {
        if (e.target.id === 'modal-auth-cliente') {
            cerrarModalAuth(true);
        }
    });

    document.getElementById('form-modal-login')?.addEventListener('submit', enviarLoginModal);

    document.getElementById('link-modal-ir-registro')?.addEventListener('click', () => {
        guardarContextoCliente();
    });

    document.getElementById('btn-logout-cliente')?.addEventListener('click', () => {
        detenerAutoRefrescoSeguimiento();
        AuthGuard.cerrarSesion('/index.html');
    });

    document.getElementById('btn-cuenta-logout')?.addEventListener('click', () => {
        detenerAutoRefrescoSeguimiento();
        AuthGuard.cerrarSesion('/index.html');
    });

    document.getElementById('btn-logo-inicio')?.addEventListener('click', () => {
        cambiarPestana('inicio');
        window.scrollTo({ top: 0, behavior: 'smooth' });
    });

    document.querySelectorAll('[data-hero-accion="pedir"]').forEach(btn => {
        btn.addEventListener('click', () => {
            abrirMenuCategoria('');
        });
    });

    document.querySelectorAll('[data-hero-accion="reservar"]').forEach(btn => {
        btn.addEventListener('click', async () => {
            await cambiarPestana('cuenta');
            document.getElementById('bloque-reservas-cliente')?.scrollIntoView({ behavior: 'smooth', block: 'start' });
        });
    });

    document.getElementById('btn-ver-todo-menu')?.addEventListener('click', () => {
        abrirMenuCategoria('');
    });

    document.getElementById('btn-ver-platos-menu')?.addEventListener('click', () => {
        abrirMenuCategoria('');
    });

    document.getElementById('btn-ver-todas-promos-inicio')?.addEventListener('click', () => {
        cambiarPestana('promos');
        window.scrollTo({ top: 0, behavior: 'smooth' });
    });

    document.getElementById('btn-promos-ir-catalogo')?.addEventListener('click', () => {
        abrirMenuCategoria('');
    });

    document.getElementById('btn-volver-inicio-catalogo')?.addEventListener('click', () => {
        cambiarPestana('inicio');
        window.scrollTo({ top: 0, behavior: 'smooth' });
    });

    document.getElementById('btn-banner-reservar-inicio')?.addEventListener('click', async () => {
        await cambiarPestana('cuenta');
        document.getElementById('bloque-reservas-cliente')?.scrollIntoView({ behavior: 'smooth', block: 'start' });
    });

    document.getElementById('btn-toggle-buscador-cliente')?.addEventListener('click', () => {
        const barra = document.getElementById('barra-busqueda-cliente');
        const input = document.getElementById('input-buscar-cliente');
        if (!barra) return;
        const estabaOculta = barra.classList.contains('hidden');
        if (estabaOculta) {
            barra.classList.remove('hidden');
            input?.focus();
        } else {
            barra.classList.add('hidden');
        }
    });

    document.getElementById('btn-limpiar-busqueda-cliente')?.addEventListener('click', () => {
        const barra = document.getElementById('barra-busqueda-cliente');
        const inputHeader = document.getElementById('input-buscar-cliente');
        const inputMenu = document.getElementById('input-buscar-menu');
        if (inputHeader) inputHeader.value = '';
        if (inputMenu) inputMenu.value = '';
        estado.textoBusqueda = '';
        barra?.classList.add('hidden');
        renderizarProductosCatalogo();
    });

    document.getElementById('input-buscar-cliente')?.addEventListener('input', async (e) => {
        const valor = e.target.value || '';
        estado.textoBusqueda = valor.trim();
        const inputMenu = document.getElementById('input-buscar-menu');
        if (inputMenu && inputMenu.value !== valor) {
            inputMenu.value = valor;
        }
        if (estado.pestanaActiva !== 'menu') {
            await cambiarPestana('menu');
        }
        renderizarProductosCatalogo();
    });

    document.getElementById('input-buscar-menu')?.addEventListener('input', (e) => {
        const valor = e.target.value || '';
        estado.textoBusqueda = valor.trim();
        const inputHeader = document.getElementById('input-buscar-cliente');
        if (inputHeader && inputHeader.value !== valor) {
            inputHeader.value = valor;
        }
        renderizarProductosCatalogo();
    });

    document.getElementById('btn-header-carrito')?.addEventListener('click', async () => {
        if (estado.pestanaActiva !== 'menu') {
            await cambiarPestana('menu');
        }
        mostrarPasoCarrito('revision');
        const formCarrito = document.getElementById('form-nuevo-pedido-cliente');
        formCarrito?.scrollIntoView({ behavior: 'smooth', block: 'start' });
    });

    document.getElementById('btn-seguir-comprando-carrito')?.addEventListener('click', () => {
        const encabezadoCatalogo = document.getElementById('catalogo-categoria-titulo') || document.getElementById('vista-menu');
        encabezadoCatalogo?.scrollIntoView({ behavior: 'smooth', block: 'start' });
    });

    document.getElementById('btn-ir-pagar-carrito')?.addEventListener('click', () => {
        if (estado.carrito.length === 0) {
            return;
        }
        mostrarPasoCarrito('entrega');
        const formCarrito = document.getElementById('form-nuevo-pedido-cliente');
        formCarrito?.scrollIntoView({ behavior: 'smooth', block: 'nearest' });
    });

    document.getElementById('btn-volver-revision-carrito')?.addEventListener('click', () => {
        mostrarPasoCarrito('revision');
    });

    document.getElementById('btn-volver-nuevo-pedido')?.addEventListener('click', () => {
        cambiarPestana('menu');
    });

    document.querySelectorAll('.tab-cliente').forEach(btn => {
        btn.addEventListener('click', () => cambiarPestana(btn.getAttribute('data-tab')));
    });

    document.querySelectorAll('[data-cuenta-ir]').forEach(btn => {
        btn.addEventListener('click', () => cambiarPestana(btn.getAttribute('data-cuenta-ir')));
    });

    // Enlaces rápidos del Footer compartido
    document.querySelectorAll('[data-footer-nav]').forEach(btn => {
        btn.addEventListener('click', async () => {
            const destino = btn.getAttribute('data-footer-nav');
            if (destino === 'reservas') {
                await cambiarPestana('cuenta');
                document.getElementById('bloque-reservas-cliente')?.scrollIntoView({ behavior: 'smooth', block: 'start' });
            } else {
                await cambiarPestana(destino);
                window.scrollTo({ top: 0, behavior: 'smooth' });
            }
        });
    });

    window.addEventListener('hashchange', () => {
        aplicarNavegacionInicialPorHashOParametro();
    });

    document.getElementById('filtro-categoria-cliente')?.addEventListener('change', (e) => {
        estado.categoriaActivaId = e.target.value || '';
        renderizarPildorasCategorias();
        actualizarEncabezadoCategoriaCatalogo();
        renderizarProductosCatalogo();
    });

    document.querySelectorAll('input[name="tipoPedido"]').forEach(radio => {
        radio.addEventListener('change', () => {
            const tipo = obtenerTipoPedidoSeleccionado();
            const contenedorDelivery = document.getElementById('campos-delivery-cliente');
            if (tipo === 'DELIVERY') {
                contenedorDelivery.classList.remove('hidden');
            } else {
                contenedorDelivery.classList.add('hidden');
            }
            renderizarCarrito();
            guardarContextoCliente();
        });
    });

    ['ped-direccion', 'ped-referencia', 'ped-telefono', 'ped-observaciones',
     'res-mesa-id', 'res-fecha-hora', 'res-personas', 'res-duracion', 'res-observaciones'].forEach(id => {
        document.getElementById(id)?.addEventListener('input', () => guardarContextoCliente());
    });

    document.getElementById('form-nuevo-pedido-cliente')?.addEventListener('submit', enviarNuevoPedido);
    document.getElementById('btn-refrescar-mis-pedidos')?.addEventListener('click', () => cargarMisPedidos({ silencioso: false }));
    document.getElementById('form-nueva-reserva-cliente')?.addEventListener('submit', enviarNuevaReserva);
    document.getElementById('btn-refrescar-reservas-cliente')?.addEventListener('click', cargarMisReservas);

    document.getElementById('btn-cerrar-modal-pago-cliente')?.addEventListener('click', cerrarModalPago);
    document.getElementById('form-pago-cliente')?.addEventListener('submit', enviarPagoCliente);

    // Eventos del modal de detalle y personalización del producto (Bloque 2.1 y 2.2)
    document.getElementById('btn-cerrar-detalle-producto')?.addEventListener('click', cerrarDetalleProducto);
    document.getElementById('modal-detalle-producto-cliente')?.addEventListener('click', (e) => {
        if (e.target.id === 'modal-detalle-producto-cliente') {
            cerrarDetalleProducto();
        }
    });
    document.getElementById('btn-detalle-cant-dec')?.addEventListener('click', () => {
        cambiarCantidadDetalleProducto(-1);
    });
    document.getElementById('btn-detalle-cant-inc')?.addEventListener('click', () => {
        cambiarCantidadDetalleProducto(1);
    });
    document.getElementById('detalle-input-notas-cocina')?.addEventListener('input', () => {
        actualizarContadorNotasDetalle();
    });
    document.getElementById('btn-detalle-agregar-carrito')?.addEventListener('click', () => {
        const prod = estado.productoDetalleActual;
        if (!prod) return;
        const stockRestante = obtenerStockRestanteProducto(prod);
        if (stockRestante <= 0) return;
        const cantidad = Math.min(Math.max(1, estado.detalleCantidad), stockRestante);
        const notasPersonalizadas = construirNotasCocinaDetalle();
        agregarAlCarrito('PRODUCTO', prod.id, prod.nombre, Number(prod.precio), cantidad, notasPersonalizadas);
        cerrarDetalleProducto();
    });
    document.addEventListener('keydown', (e) => {
        if (e.key === 'Escape') {
            const modalDetalle = document.getElementById('modal-detalle-producto-cliente');
            if (modalDetalle && !modalDetalle.classList.contains('hidden')) {
                cerrarDetalleProducto();
            }
        }
    });
}

async function abrirMenuCategoria(categoriaId = '') {
    estado.categoriaActivaId = categoriaId !== null && categoriaId !== undefined && categoriaId !== ''
        ? String(categoriaId)
        : '';
    const select = document.getElementById('filtro-categoria-cliente');
    if (select) {
        select.value = estado.categoriaActivaId;
    }
    renderizarPildorasCategorias();
    actualizarEncabezadoCategoriaCatalogo();
    renderizarProductosCatalogo();
    await cambiarPestana('menu');
    window.scrollTo({ top: 0, behavior: 'smooth' });
}

function actualizarEncabezadoCategoriaCatalogo() {
    const elTitulo = document.getElementById('catalogo-categoria-titulo');
    const elSubtitulo = document.getElementById('catalogo-categoria-subtitulo');
    if (!elTitulo || !elSubtitulo) return;

    if (!estado.categoriaActivaId) {
        elTitulo.textContent = 'Nuestra Carta Completa';
        elSubtitulo.textContent = 'Con papas crujientes, ensalada fresca y nuestras cremas de la casa';
        return;
    }

    const cat = estado.categorias.find(c => String(c.id) === String(estado.categoriaActivaId));
    if (cat) {
        elTitulo.textContent = cat.nombre;
        elSubtitulo.textContent = cat.descripcion || 'Con papas crujientes y nuestras cremas de la casa';
    } else {
        elTitulo.textContent = 'Platos Disponibles';
        elSubtitulo.textContent = 'Preparados al momento en Pollería Fusión 4 Sabores';
    }
}

async function aplicarNavegacionInicialPorHashOParametro() {
    const hash = (window.location.hash || '').replace('#', '').trim().toLowerCase();
    const params = new URLSearchParams(window.location.search);
    const tabParam = (params.get('tab') || '').trim().toLowerCase();
    const destino = hash || tabParam;

    if (!destino) {
        await cambiarPestana('inicio');
        return;
    }

    if (destino === 'mis-pedidos' || destino === 'seguimiento' || destino === 'pedidos') {
        await cambiarPestana('pedidos');
    } else if (destino === 'promociones' || destino === 'promos' || destino === 'seccion-promociones') {
        await cambiarPestana('promos');
    } else if (destino === 'menu' || destino === 'pedir' || destino === 'seccion-carta') {
        await cambiarPestana('menu');
    } else if (destino === 'reservas') {
        await cambiarPestana('cuenta');
        document.getElementById('bloque-reservas-cliente')?.scrollIntoView({ behavior: 'smooth', block: 'start' });
    } else if (destino === 'cuenta') {
        await cambiarPestana('cuenta');
    } else {
        await cambiarPestana('inicio');
    }
}

function iniciarAutoRefrescoSeguimiento() {
    detenerAutoRefrescoSeguimiento();
    estado.intervaloRefrescoId = window.setInterval(() => {
        if (estado.pestanaActiva === 'pedidos' && estado.sesion) {
            cargarMisPedidos({ silencioso: true });
        }
    }, INTERVALO_REFRESCO_PEDIDOS_MS);
}

function detenerAutoRefrescoSeguimiento() {
    if (estado.intervaloRefrescoId !== null) {
        window.clearInterval(estado.intervaloRefrescoId);
        estado.intervaloRefrescoId = null;
    }
}

async function cambiarPestana(tabSolicitado) {
    const tab = tabSolicitado === 'pedir' ? 'menu'
        : tabSolicitado === 'mis-pedidos' ? 'pedidos'
        : tabSolicitado === 'promociones' ? 'promos'
        : tabSolicitado === 'reservas' ? 'cuenta'
        : (tabSolicitado || 'inicio');

    if (tab === 'pedidos' && !estado.sesion) {
        abrirModalAuth(
            { tipo: 'ABRIR_PEDIDOS' },
            'Inicia sesión para consultar tus pedidos anteriores y realizar el seguimiento de tu entrega.'
        );
        return;
    }

    estado.pestanaActiva = tab;
    if (tab === 'inicio') {
        iniciarRotacionHero();
    } else {
        detenerRotacionHero();
    }
    const secciones = {
        'inicio': document.getElementById('vista-inicio'),
        'menu': document.getElementById('vista-menu'),
        'promos': document.getElementById('vista-promos'),
        'pedidos': document.getElementById('vista-pedidos'),
        'cuenta': document.getElementById('vista-cuenta')
    };

    Object.entries(secciones).forEach(([clave, el]) => {
        if (!el) return;
        if (clave === tab) {
            el.classList.remove('hidden');
        } else {
            el.classList.add('hidden');
        }
    });

    document.querySelectorAll('.tab-cliente').forEach(btn => {
        const activa = btn.getAttribute('data-tab') === tab;
        const enNavMovil = Boolean(btn.closest('nav[aria-label="Navegación inferior móvil"]'));

        if (enNavMovil) {
            btn.className = `tab-cliente flex flex-col items-center justify-center gap-1 text-[11px] transition ${
                activa
                    ? 'font-bold text-[#7c6034]'
                    : 'font-medium text-[#8c8278] hover:text-[#231f1d]'
            }`;
        } else {
            btn.className = `tab-cliente px-4 py-2 rounded-xl text-xs lg:text-sm whitespace-nowrap transition ${
                activa
                    ? 'font-bold bg-[#7c6034] text-white shadow-sm'
                    : 'font-semibold text-[#e6dac8] hover:bg-[#38271e] hover:text-white'
            }`;
        }
    });

    if (tab === 'pedidos' && estado.sesion) {
        await cargarMisPedidos({ silencioso: false });
    } else if (tab === 'cuenta') {
        if (estado.sesion) {
            await sincronizarResumenCuenta();
        } else {
            actualizarInterfazSegunSesion();
        }
    }
}

async function sincronizarResumenCuenta() {
    if (!estado.sesion) return;
    try {
        const [resPedidos, resReservas] = await Promise.all([
            ApiClient.get('/api/pedidos/mis-pedidos'),
            ApiClient.get('/api/reservas/mis-reservas')
        ]);
        estado.misPedidos = resPedidos?.datos || [];
        estado.misReservas = resReservas?.datos || [];
        renderizarMisReservas();
    } catch (error) {
        if (error?.status === 401) {
            await manejarSesionExpirada();
            return;
        }
    }
    renderizarVistaCuenta();
}

function renderizarVistaCuenta() {
    const sesion = estado.sesion;
    if (!sesion) return;

    const elIniciales = document.getElementById('cuenta-avatar-iniciales');
    const elRol = document.getElementById('cuenta-rol-badge');
    const elNombre = document.getElementById('cuenta-nombre-completo');
    const elEmail = document.getElementById('cuenta-email');
    const elTelefono = document.getElementById('cuenta-telefono');
    const elDireccion = document.getElementById('cuenta-direccion');
    const elStatPedidos = document.getElementById('cuenta-stat-pedidos');
    const elStatReservas = document.getElementById('cuenta-stat-reservas');
    const elStatCarrito = document.getElementById('cuenta-stat-carrito');

    if (elIniciales) elIniciales.textContent = obtenerInicialesNombre(sesion.nombreCompleto);
    if (elRol) elRol.textContent = AuthGuard.etiquetaRol(sesion.rol);
    if (elNombre) elNombre.textContent = sesion.nombreCompleto || '—';
    if (elEmail) elEmail.textContent = sesion.email || '—';
    if (elTelefono) elTelefono.textContent = sesion.telefono || 'No registrado en perfil';
    if (elDireccion) elDireccion.textContent = sesion.direccion || 'No registrada en perfil';
    if (elStatPedidos) elStatPedidos.textContent = String(estado.misPedidos.length);
    if (elStatReservas) elStatReservas.textContent = String(estado.misReservas.length);
    if (elStatCarrito) {
        const totalUnidades = estado.carrito.reduce((acc, item) => acc + Number(item.cantidad || 0), 0);
        elStatCarrito.textContent = String(totalUnidades);
    }
}

/* =========================================================
   CARGA Y RENDERIZADO DEL CATÁLOGO UNIFICADO (Diferenciando Carga, Vacío y Error)
   ========================================================= */

function construirBloqueEstadoCompacto({ tipo = 'vacio', titulo, detalle, textoAccion = null, atributoAccion = null }) {
    if (tipo === 'error') {
        return `
            <div class="col-span-full bg-red-50/90 rounded-2xl border border-red-200 px-5 py-4 flex flex-col sm:flex-row sm:items-center justify-between gap-3 text-xs text-red-900">
                <div class="space-y-0.5">
                    <p class="font-bold text-red-950">${UI.escaparHtml(titulo)}</p>
                    <p class="text-red-800">${UI.escaparHtml(detalle || 'No se pudo obtener la información desde el servidor.')}</p>
                </div>
                <button type="button" data-reintentar-catalogo="1" class="px-4 py-2 rounded-xl bg-[#b91c1c] hover:bg-[#991b1b] text-white font-bold text-xs transition shrink-0 self-start sm:self-auto">
                    Reintentar carga
                </button>
            </div>
        `;
    }

    if (tipo === 'cargando') {
        return `
            <div class="col-span-full bg-white rounded-2xl border border-[#e5dccf] px-5 py-4 flex items-center gap-3 text-xs text-[#665e57]">
                <span class="w-2.5 h-2.5 rounded-full bg-[#7c6034] animate-pulse shrink-0"></span>
                <span>${UI.escaparHtml(titulo || 'Consultando información del catálogo...')}</span>
            </div>
        `;
    }

    return `
        <div class="col-span-full bg-white rounded-2xl border border-[#e5dccf] px-5 py-4 flex flex-col sm:flex-row sm:items-center justify-between gap-3 text-xs text-[#665e57]">
            <div class="flex items-center gap-3">
                <span class="w-8 h-8 rounded-xl bg-[#faf6f0] border border-[#e5dccf] text-[#7c6034] font-display font-bold flex items-center justify-center shrink-0">
                    4S
                </span>
                <div>
                    <p class="font-bold text-[#231f1d] text-xs sm:text-sm">${UI.escaparHtml(titulo)}</p>
                    ${detalle ? `<p class="text-xs text-[#665e57] mt-0.5">${UI.escaparHtml(detalle)}</p>` : ''}
                </div>
            </div>
            ${textoAccion && atributoAccion ? `
                <button type="button" ${atributoAccion} class="px-3.5 py-1.5 rounded-xl border border-[#d4c6b4] bg-[#faf6f0] hover:bg-[#f3ece1] text-[#231f1d] font-bold text-xs transition shrink-0 self-start sm:self-auto">
                    ${UI.escaparHtml(textoAccion)}
                </button>
            ` : ''}
        </div>
    `;
}

function enlazarBotonesReintentarCatalogo(contenedor) {
    if (!contenedor) return;
    contenedor.querySelectorAll('[data-reintentar-catalogo]').forEach(btn => {
        btn.addEventListener('click', () => cargarDatosCatalogoYMesas());
    });
}

async function cargarDatosCatalogoYMesas() {
    const alerta = document.getElementById('alerta-cliente');
    alerta?.classList.add('hidden');

    estado.estadoCargaCatalogo = {
        categorias: 'cargando',
        productos: 'cargando',
        promociones: 'cargando'
    };
    estado.erroresCargaCatalogo = {
        categorias: null,
        productos: null,
        promociones: null
    };

    const [resCat, resProd, resPromo] = await Promise.allSettled([
        ApiClient.get('/api/categorias/activas'),
        ApiClient.get('/api/productos/disponibles'),
        ApiClient.get('/api/promociones/vigentes')
    ]);

    if (resCat.status === 'fulfilled') {
        estado.categorias = Array.isArray(resCat.value?.datos) ? resCat.value.datos : [];
        estado.estadoCargaCatalogo.categorias = 'listo';
    } else {
        estado.categorias = [];
        estado.estadoCargaCatalogo.categorias = 'error';
        estado.erroresCargaCatalogo.categorias = resCat.reason?.message || 'Error al consultar /api/categorias/activas';
    }

    if (resProd.status === 'fulfilled') {
        estado.productos = Array.isArray(resProd.value?.datos) ? resProd.value.datos : [];
        estado.estadoCargaCatalogo.productos = 'listo';
    } else {
        estado.productos = [];
        estado.estadoCargaCatalogo.productos = 'error';
        estado.erroresCargaCatalogo.productos = resProd.reason?.message || 'Error al consultar /api/productos/disponibles';
    }

    if (resPromo.status === 'fulfilled') {
        estado.promociones = Array.isArray(resPromo.value?.datos) ? resPromo.value.datos : [];
        estado.estadoCargaCatalogo.promociones = 'listo';
    } else {
        estado.promociones = [];
        estado.estadoCargaCatalogo.promociones = 'error';
        estado.erroresCargaCatalogo.promociones = resPromo.reason?.message || 'Error al consultar /api/promociones/vigentes';
    }

    const todosFallaron =
        estado.estadoCargaCatalogo.categorias === 'error'
        && estado.estadoCargaCatalogo.productos === 'error'
        && estado.estadoCargaCatalogo.promociones === 'error';

    if (todosFallaron && alerta) {
        alerta.classList.remove('hidden');
        alerta.innerHTML = `
            <div class="flex flex-col sm:flex-row sm:items-center justify-between gap-3">
                <div>
                    <strong class="block font-bold">No se pudo conectar con los servicios del catálogo</strong>
                    <span>${UI.escaparHtml(estado.erroresCargaCatalogo.productos || 'Verifique que el servidor Spring Boot y PostgreSQL estén activos.')}</span>
                </div>
                <button type="button" data-reintentar-catalogo="1" class="px-4 py-2 rounded-xl bg-[#b91c1c] hover:bg-[#991b1b] text-white font-bold text-xs transition shrink-0 self-start sm:self-auto">
                    Reintentar conexión
                </button>
            </div>
        `;
        enlazarBotonesReintentarCatalogo(alerta);
    }

    await cargarMesasSegunSesion();

    poblarSelectCategorias();
    renderizarCategoriasInicio();
    renderizarProductosDestacadosInicio();
    renderizarPildorasCategorias();
    actualizarEncabezadoCategoriaCatalogo();
    renderizarPromocionesCatalogo();
    renderizarProductosCatalogo();
    renderizarCarrito();
}

async function cargarMesasSegunSesion() {
    try {
        const endpointMesas = estado.sesion && ['CLIENTE', 'ADMIN', 'MOZO'].includes(estado.sesion.rol)
            ? '/api/mesas/activas'
            : '/api/mesas/disponibles';
        const resMesas = await ApiClient.get(endpointMesas);
        estado.mesas = resMesas?.datos || [];
        poblarSelectMesas();
    } catch (_) {
        estado.mesas = [];
        poblarSelectMesas();
    }
}

function poblarSelectCategorias() {
    const select = document.getElementById('filtro-categoria-cliente');
    if (!select) return;
    select.innerHTML = `<option value="">Todas las categorías (${estado.productos.length})</option>` +
        estado.categorias.map(c => `<option value="${c.id}">${UI.escaparHtml(c.nombre)}</option>`).join('');
    select.value = estado.categoriaActivaId;
}

function renderizarCategoriasInicio() {
    const contenedor = document.getElementById('cliente-grid-categorias-inicio');
    if (!contenedor) return;

    if (estado.estadoCargaCatalogo.categorias === 'cargando') {
        contenedor.innerHTML = construirBloqueEstadoCompacto({
            tipo: 'cargando',
            titulo: 'Cargando categorías del menú...'
        });
        return;
    }

    if (estado.estadoCargaCatalogo.categorias === 'error') {
        contenedor.innerHTML = construirBloqueEstadoCompacto({
            tipo: 'error',
            titulo: 'No se pudieron cargar las categorías del menú',
            detalle: estado.erroresCargaCatalogo.categorias
        });
        enlazarBotonesReintentarCatalogo(contenedor);
        return;
    }

    if (estado.categorias.length === 0) {
        contenedor.innerHTML = construirBloqueEstadoCompacto({
            tipo: 'vacio',
            titulo: 'Aún no hay categorías activas registradas en el catálogo',
            detalle: 'Cuando el administrador active categorías en la carta, aparecerán aquí automáticamente.',
            textoAccion: 'Actualizar',
            atributoAccion: 'data-reintentar-catalogo="1"'
        });
        enlazarBotonesReintentarCatalogo(contenedor);
        return;
    }

    contenedor.innerHTML = estado.categorias.map(cat => {
        const imgUrl = obtenerImagenRespaldoPorTexto(cat.nombre);
        return `
            <button
                type="button"
                data-abrir-categoria="${cat.id}"
                class="card-hover group bg-white rounded-2xl border border-[#e5dccf] overflow-hidden shadow-sm text-center flex flex-col focus:outline-none"
            >
                <div class="w-full h-20 sm:h-28 lg:h-32 bg-[#f3ece1] overflow-hidden relative">
                    <img
                        src="${UI.escaparHtml(imgUrl)}"
                        alt="${UI.escaparHtml(cat.nombre)}"
                        loading="lazy"
                        class="w-full h-full object-cover group-hover:scale-105 transition duration-300"
                    >
                </div>
                <div class="px-2.5 py-2.5 sm:py-3 flex-1 flex flex-col items-center justify-center">
                    <span class="text-xs sm:text-sm font-bold text-[#231f1d] group-hover:text-[#7c6034] transition line-clamp-1">${UI.escaparHtml(cat.nombre)}</span>
                    ${cat.descripcion ? `<span class="hidden lg:block text-[11px] text-[#665e57] line-clamp-1 mt-0.5">${UI.escaparHtml(cat.descripcion)}</span>` : ''}
                </div>
            </button>
        `;
    }).join('');

    contenedor.querySelectorAll('[data-abrir-categoria]').forEach(btn => {
        btn.addEventListener('click', () => {
            abrirMenuCategoria(btn.getAttribute('data-abrir-categoria'));
        });
    });
}

/**
 * Tarjeta para "Platos destacados" en Inicio:
 * - En móvil (< 640px): horizontal idéntica al diseño Figma.
 * - En tablet (2 por fila) y escritorio (4 por fila): vertical equilibrada con foto superior y botón alineado en la base.
 */
function construirTarjetaProductoDestacadoInicioHtml(prod) {
    const agotado = Number(prod.stockDiario ?? 0) <= 0;
    const imgUrl = obtenerImagenProducto(prod);
    return `
        <article data-ver-prod="${prod.id}" class="card-hover cursor-pointer rounded-2xl border border-[#e5dccf] bg-white p-3.5 sm:p-0 overflow-hidden shadow-sm flex flex-row sm:flex-col items-center sm:items-stretch gap-3.5 sm:gap-0">
            <div class="w-24 h-24 sm:w-full sm:h-40 rounded-xl sm:rounded-none bg-[#f3ece1] overflow-hidden shrink-0 border sm:border-0 sm:border-b border-[#efe7dc] relative">
                <img
                    src="${UI.escaparHtml(imgUrl)}"
                    alt="${UI.escaparHtml(prod.nombre)}"
                    loading="lazy"
                    class="w-full h-full object-cover"
                >
                <span class="hidden sm:inline-block absolute top-2.5 right-2.5 px-2.5 py-0.5 rounded-full text-[10px] font-bold shadow-sm ${
                    agotado ? 'bg-red-800 text-white' : 'bg-[#261a14]/85 text-[#fde68a]'
                }">
                    ${agotado ? 'Agotado' : `Stock: ${prod.stockDiario}`}
                </span>
            </div>

            <div class="flex-1 min-w-0 sm:p-4 flex flex-col justify-between gap-2">
                <div>
                    <div class="flex flex-wrap items-center justify-between gap-1 text-[11px]">
                        <span class="font-bold text-[#7c6034] truncate">${UI.escaparHtml(prod.categoriaNombre || 'Carta')}</span>
                        <span class="sm:hidden ${agotado ? 'text-red-700 font-bold' : 'text-emerald-800 font-semibold'}">
                            ${agotado ? 'Agotado' : `Disponible: ${prod.stockDiario}`}
                        </span>
                    </div>
                    <h3 class="font-display text-sm sm:text-base font-bold text-[#231f1d] leading-snug mt-0.5 line-clamp-1">
                        ${UI.escaparHtml(prod.nombre)}
                    </h3>
                    <p class="text-xs text-[#665e57] line-clamp-2 mt-0.5 leading-relaxed">
                        ${UI.escaparHtml(prod.descripcion || 'Preparado al momento en nuestro horno de brasa.')}
                    </p>
                </div>

                <div class="flex items-center justify-between gap-2 pt-2 sm:pt-3 sm:mt-1 sm:border-t sm:border-[#f3ece1]">
                    <span class="text-base sm:text-lg font-extrabold text-[#231f1d] tabular-nums">
                        ${UI.formatearMoneda(prod.precio)}
                    </span>
                    <button
                        type="button"
                        data-add-prod="${prod.id}"
                        ${agotado ? 'disabled' : ''}
                        class="px-4 py-1.5 rounded-full ${
                            agotado
                                ? 'bg-stone-200 text-stone-500 cursor-not-allowed'
                                : 'bg-[#7c6034] hover:bg-[#654d28] text-white shadow-sm'
                        } text-xs font-bold transition shrink-0"
                    >
                        + Agregar
                    </button>
                </div>
            </div>
        </article>
    `;
}

/**
 * Tarjeta horizontal de catálogo en la sección Menú (fiel a Figma en móvil y distribuida en 2 columnas en escritorio amplio).
 */
function construirTarjetaProductoHorizontalHtml(prod) {
    const agotado = Number(prod.stockDiario ?? 0) <= 0;
    const imgUrl = obtenerImagenProducto(prod);
    return `
        <article data-ver-prod="${prod.id}" class="card-hover cursor-pointer rounded-2xl border border-[#e5dccf] bg-white p-3.5 sm:p-4 shadow-sm flex items-center gap-3.5 sm:gap-4">
            <div class="w-24 h-24 sm:w-28 sm:h-28 rounded-xl bg-[#f3ece1] overflow-hidden shrink-0 border border-[#efe7dc]">
                <img
                    src="${UI.escaparHtml(imgUrl)}"
                    alt="${UI.escaparHtml(prod.nombre)}"
                    loading="lazy"
                    class="w-full h-full object-cover"
                >
            </div>

            <div class="flex-1 min-w-0 flex flex-col justify-between gap-2">
                <div>
                    <div class="flex flex-wrap items-center justify-between gap-1 text-[11px]">
                        <span class="font-bold text-[#7c6034] truncate">${UI.escaparHtml(prod.categoriaNombre || 'Carta')}</span>
                        <span class="${agotado ? 'text-red-700 font-bold' : 'text-emerald-800 font-semibold'}">
                            ${agotado ? 'Agotado' : `Disponible: ${prod.stockDiario}`}
                        </span>
                    </div>
                    <h3 class="font-display text-sm sm:text-base font-bold text-[#231f1d] leading-snug mt-0.5 truncate">
                        ${UI.escaparHtml(prod.nombre)}
                    </h3>
                    <p class="text-xs text-[#665e57] line-clamp-2 mt-0.5 leading-relaxed">
                        ${UI.escaparHtml(prod.descripcion || '')}
                    </p>
                </div>

                <div class="flex items-center justify-between gap-2 pt-1.5">
                    <span class="text-base sm:text-lg font-extrabold text-[#231f1d] tabular-nums">
                        ${UI.formatearMoneda(prod.precio)}
                    </span>
                    <button
                        type="button"
                        data-add-prod="${prod.id}"
                        ${agotado ? 'disabled' : ''}
                        class="px-4 py-1.5 rounded-full ${
                            agotado
                                ? 'bg-stone-200 text-stone-500 cursor-not-allowed'
                                : 'bg-[#7c6034] hover:bg-[#654d28] text-white shadow-sm'
                        } text-xs font-bold transition shrink-0"
                    >
                        + Agregar
                    </button>
                </div>
            </div>
        </article>
    `;
}

function obtenerUnidadesProductoEnCarrito(productoId) {
    return estado.carrito
        .filter(item => item.tipo === 'PRODUCTO' && Number(item.id) === Number(productoId))
        .reduce((acc, item) => acc + Number(item.cantidad || 0), 0);
}

function obtenerStockRestanteProducto(prod) {
    const stockTotal = Number(prod?.stockDiario ?? 0);
    const enCarrito = obtenerUnidadesProductoEnCarrito(prod?.id);
    return Math.max(0, stockTotal - enCarrito);
}

function construirNotasCocinaDetalle() {
    const partes = [];
    const op = estado.detalleOpcionesSeleccionadas;
    if (op.presa) partes.push(`Presa: ${op.presa}`);
    if (op.ensalada) partes.push(`Ensalada: ${op.ensalada}`);
    if (Array.isArray(op.cremas) && op.cremas.length > 0) {
        partes.push(`Cremas: ${op.cremas.join(', ')}`);
    }
    const indicacionLibre = (document.getElementById('detalle-input-notas-cocina')?.value || '').trim();
    if (indicacionLibre) {
        partes.push(indicacionLibre);
    }
    return partes.join(' | ').slice(0, 250);
}

function actualizarContadorNotasDetalle() {
    const elContador = document.getElementById('detalle-notas-contador');
    const totalCaracteres = construirNotasCocinaDetalle().length;
    if (elContador) {
        elContador.textContent = `${totalCaracteres}/250`;
    }
}

function renderizarOpcionesDefinidasProducto(prod) {
    const contenedor = document.getElementById('detalle-opciones-definidas-contenedor');
    if (!contenedor) return;

    const presas = Array.isArray(prod?.opcionesPresa) ? prod.opcionesPresa : [];
    const ensaladas = Array.isArray(prod?.opcionesEnsalada) ? prod.opcionesEnsalada : [];
    const cremas = Array.isArray(prod?.opcionesCremas) ? prod.opcionesCremas : [];

    if (presas.length === 0 && ensaladas.length === 0 && cremas.length === 0) {
        contenedor.innerHTML = '';
        contenedor.classList.add('hidden');
        return;
    }

    const bloques = [];
    if (presas.length > 0) {
        bloques.push(`
            <div class="space-y-1.5">
                <span class="text-xs font-bold text-[#231f1d] block">Tipo de presa</span>
                <div class="flex flex-wrap gap-2">
                    ${presas.map(op => {
                        const activa = estado.detalleOpcionesSeleccionadas.presa === op;
                        return `<button type="button" data-opcion-presa="${UI.escaparHtml(op)}" class="px-3.5 py-1.5 rounded-xl border text-xs font-semibold transition ${
                            activa ? 'bg-[#f3ece1] border-[#7c6034] text-[#231f1d]' : 'bg-white border-[#d4c6b4] text-[#665e57]'
                        }">${UI.escaparHtml(op)}</button>`;
                    }).join('')}
                </div>
            </div>
        `);
    }
    if (ensaladas.length > 0) {
        bloques.push(`
            <div class="space-y-1.5">
                <span class="text-xs font-bold text-[#231f1d] block">Ensalada</span>
                <div class="flex flex-wrap gap-2">
                    ${ensaladas.map(op => {
                        const activa = estado.detalleOpcionesSeleccionadas.ensalada === op;
                        return `<button type="button" data-opcion-ensalada="${UI.escaparHtml(op)}" class="px-3.5 py-1.5 rounded-xl border text-xs font-semibold transition ${
                            activa ? 'bg-[#f3ece1] border-[#7c6034] text-[#231f1d]' : 'bg-white border-[#d4c6b4] text-[#665e57]'
                        }">${UI.escaparHtml(op)}</button>`;
                    }).join('')}
                </div>
            </div>
        `);
    }
    if (cremas.length > 0) {
        bloques.push(`
            <div class="space-y-1.5">
                <span class="text-xs font-bold text-[#231f1d] block">Cremas</span>
                <div class="flex flex-wrap gap-2">
                    ${cremas.map(op => {
                        const activa = estado.detalleOpcionesSeleccionadas.cremas.includes(op);
                        return `<button type="button" data-opcion-crema="${UI.escaparHtml(op)}" class="px-3 py-1.5 rounded-full border text-xs font-semibold transition ${
                            activa ? 'bg-[#f3ece1] border-[#7c6034] text-[#231f1d]' : 'bg-white border-[#d4c6b4] text-[#665e57]'
                        }">${activa ? '&#10003; ' : ''}${UI.escaparHtml(op)}</button>`;
                    }).join('')}
                </div>
            </div>
        `);
    }

    contenedor.innerHTML = bloques.join('');
    contenedor.classList.remove('hidden');

    contenedor.querySelectorAll('[data-opcion-presa]').forEach(btn => {
        btn.addEventListener('click', () => {
            const val = btn.getAttribute('data-opcion-presa') || '';
            estado.detalleOpcionesSeleccionadas.presa = estado.detalleOpcionesSeleccionadas.presa === val ? '' : val;
            renderizarOpcionesDefinidasProducto(prod);
            actualizarContadorNotasDetalle();
        });
    });
    contenedor.querySelectorAll('[data-opcion-ensalada]').forEach(btn => {
        btn.addEventListener('click', () => {
            const val = btn.getAttribute('data-opcion-ensalada') || '';
            estado.detalleOpcionesSeleccionadas.ensalada = estado.detalleOpcionesSeleccionadas.ensalada === val ? '' : val;
            renderizarOpcionesDefinidasProducto(prod);
            actualizarContadorNotasDetalle();
        });
    });
    contenedor.querySelectorAll('[data-opcion-crema]').forEach(btn => {
        btn.addEventListener('click', () => {
            const val = btn.getAttribute('data-opcion-crema') || '';
            const idx = estado.detalleOpcionesSeleccionadas.cremas.indexOf(val);
            if (idx >= 0) {
                estado.detalleOpcionesSeleccionadas.cremas.splice(idx, 1);
            } else {
                estado.detalleOpcionesSeleccionadas.cremas.push(val);
            }
            renderizarOpcionesDefinidasProducto(prod);
            actualizarContadorNotasDetalle();
        });
    });
}

function actualizarControlesCantidadYBotonDetalle() {
    const prod = estado.productoDetalleActual;
    if (!prod) return;

    const stockRestante = obtenerStockRestanteProducto(prod);
    const sinStock = stockRestante <= 0;
    const elCant = document.getElementById('detalle-cant-valor');
    const btnDec = document.getElementById('btn-detalle-cant-dec');
    const btnInc = document.getElementById('btn-detalle-cant-inc');
    const btnAgregar = document.getElementById('btn-detalle-agregar-carrito');

    if (elCant) {
        elCant.textContent = String(sinStock ? 0 : estado.detalleCantidad);
    }
    if (btnDec) {
        btnDec.disabled = sinStock || estado.detalleCantidad <= 1;
    }
    if (btnInc) {
        btnInc.disabled = sinStock || estado.detalleCantidad >= stockRestante;
    }
    if (btnAgregar) {
        const importeTotal = Number(prod.precio || 0) * (sinStock ? 1 : estado.detalleCantidad);
        btnAgregar.disabled = sinStock;
        btnAgregar.textContent = sinStock
            ? (Number(prod.stockDiario ?? 0) <= 0 ? 'Producto agotado' : 'Stock máximo en tu carrito')
            : `Agregar · ${UI.formatearMoneda(importeTotal)}`;
        btnAgregar.className = `flex-1 h-12 px-4 rounded-2xl font-bold text-xs sm:text-sm tracking-wide transition flex items-center justify-center gap-2 tabular-nums ${
            sinStock
                ? 'bg-stone-200 text-stone-500 cursor-not-allowed'
                : 'bg-[#7c6034] hover:bg-[#654d28] text-white shadow-md'
        }`;
    }
}

function cambiarCantidadDetalleProducto(delta) {
    const prod = estado.productoDetalleActual;
    if (!prod) return;
    const stockRestante = obtenerStockRestanteProducto(prod);
    if (stockRestante <= 0) return;

    const nuevaCantidad = Math.min(Math.max(1, estado.detalleCantidad + delta), stockRestante);
    estado.detalleCantidad = nuevaCantidad;
    actualizarControlesCantidadYBotonDetalle();
}

function abrirDetalleProducto(prod) {
    if (!prod) return;
    estado.productoDetalleActual = prod;
    estado.detalleCantidad = 1;
    estado.detalleOpcionesSeleccionadas = { presa: '', ensalada: '', cremas: [] };

    const modal = document.getElementById('modal-detalle-producto-cliente');
    const elImg = document.getElementById('detalle-prod-imagen');
    const elCat = document.getElementById('detalle-prod-categoria');
    const elNombre = document.getElementById('detalle-prod-nombre');
    const elPrecio = document.getElementById('detalle-prod-precio');
    const elDesc = document.getElementById('detalle-prod-descripcion');
    const elDisp = document.getElementById('detalle-prod-disponibilidad');
    const elTiempo = document.getElementById('detalle-prod-tiempo');
    const elCodigo = document.getElementById('detalle-prod-codigo');
    const inputNotas = document.getElementById('detalle-input-notas-cocina');

    const stockRestante = obtenerStockRestanteProducto(prod);
    const agotado = Number(prod.stockDiario ?? 0) <= 0;

    if (elImg) {
        elImg.src = obtenerImagenProducto(prod);
        elImg.alt = prod.nombre || 'Producto';
    }
    if (elCat) elCat.textContent = prod.categoriaNombre || 'Carta';
    if (elNombre) elNombre.textContent = prod.nombre || '—';
    if (elPrecio) elPrecio.textContent = UI.formatearMoneda(prod.precio);
    if (elDesc) {
        elDesc.textContent = prod.descripcion || 'Preparado al momento con insumos frescos seleccionados.';
    }
    if (elDisp) {
        elDisp.textContent = agotado ? 'Agotado hoy' : `${stockRestante} disponibles`;
        elDisp.className = `mt-0.5 block ${stockRestante <= 0 ? 'text-red-700 font-bold' : 'text-emerald-800 font-bold'}`;
    }
    if (elTiempo) {
        elTiempo.textContent = prod.tiempoPreparacionMin ? `${prod.tiempoPreparacionMin} min` : 'Al momento';
    }
    if (elCodigo) {
        elCodigo.textContent = prod.codigo || '—';
    }
    if (inputNotas) {
        inputNotas.value = '';
    }

    renderizarOpcionesDefinidasProducto(prod);
    actualizarContadorNotasDetalle();
    actualizarControlesCantidadYBotonDetalle();

    modal?.classList.remove('hidden');
}

function cerrarDetalleProducto() {
    document.getElementById('modal-detalle-producto-cliente')?.classList.add('hidden');
    estado.productoDetalleActual = null;
}

function enlazarBotonesAgregarProducto(contenedor) {
    if (!contenedor) return;

    contenedor.querySelectorAll('[data-add-prod]').forEach(btn => {
        btn.addEventListener('click', (e) => {
            e.stopPropagation();
            const prod = estado.productos.find(p => p.id === Number(btn.getAttribute('data-add-prod')));
            if (prod) {
                agregarAlCarrito('PRODUCTO', prod.id, prod.nombre, Number(prod.precio));
            }
        });
    });

    contenedor.querySelectorAll('[data-ver-prod]').forEach(card => {
        card.addEventListener('click', (e) => {
            if (e.target.closest('[data-add-prod]')) return;
            const prod = estado.productos.find(p => p.id === Number(card.getAttribute('data-ver-prod')));
            if (prod) {
                abrirDetalleProducto(prod);
            }
        });
    });
}

function renderizarProductosDestacadosInicio() {
    const contenedor = document.getElementById('cliente-productos-destacados-inicio');
    if (!contenedor) return;

    if (estado.estadoCargaCatalogo.productos === 'cargando') {
        contenedor.innerHTML = construirBloqueEstadoCompacto({
            tipo: 'cargando',
            titulo: 'Cargando platos destacados...'
        });
        return;
    }

    if (estado.estadoCargaCatalogo.productos === 'error') {
        contenedor.innerHTML = construirBloqueEstadoCompacto({
            tipo: 'error',
            titulo: 'No se pudieron cargar los platos destacados',
            detalle: estado.erroresCargaCatalogo.productos
        });
        enlazarBotonesReintentarCatalogo(contenedor);
        return;
    }

    const disponibles = estado.productos.filter(p => Number(p.stockDiario ?? 0) > 0);
    const destacados = (disponibles.length > 0 ? disponibles : estado.productos).slice(0, MAX_PRODUCTOS_DESTACADOS_INICIO);

    if (destacados.length === 0) {
        contenedor.innerHTML = construirBloqueEstadoCompacto({
            tipo: 'vacio',
            titulo: 'No hay platos disponibles registrados en este momento',
            detalle: 'Consulta nuevamente en unos minutos o actualiza el catálogo.',
            textoAccion: 'Actualizar',
            atributoAccion: 'data-reintentar-catalogo="1"'
        });
        enlazarBotonesReintentarCatalogo(contenedor);
        return;
    }

    contenedor.innerHTML = destacados.map(prod => construirTarjetaProductoDestacadoInicioHtml(prod)).join('');
    enlazarBotonesAgregarProducto(contenedor);
}

function renderizarPildorasCategorias() {
    const contenedor = document.getElementById('cliente-pildoras-categorias');
    if (!contenedor) return;

    const todasActiva = !estado.categoriaActivaId;
    const pildoras = [
        `<button
            type="button"
            data-pildora-cat=""
            class="px-4 py-1.5 rounded-full text-xs font-bold whitespace-nowrap transition border ${
                todasActiva
                    ? 'bg-[#7c6034] text-white border-[#7c6034] shadow-sm'
                    : 'bg-[#faf6f0] text-[#4a423b] border-[#d4c6b4] hover:bg-[#f3ece1]'
            }"
        >
            Todos (${estado.productos.length})
        </button>`
    ];

    estado.categorias.forEach(cat => {
        const activa = String(cat.id) === String(estado.categoriaActivaId);
        pildoras.push(`
            <button
                type="button"
                data-pildora-cat="${cat.id}"
                class="px-4 py-1.5 rounded-full text-xs font-bold whitespace-nowrap transition border ${
                    activa
                        ? 'bg-[#7c6034] text-white border-[#7c6034] shadow-sm'
                        : 'bg-[#faf6f0] text-[#4a423b] border-[#d4c6b4] hover:bg-[#f3ece1]'
                }"
            >
                ${UI.escaparHtml(cat.nombre)}
            </button>
        `);
    });

    contenedor.innerHTML = pildoras.join('');

    contenedor.querySelectorAll('[data-pildora-cat]').forEach(btn => {
        btn.addEventListener('click', () => {
            const catId = btn.getAttribute('data-pildora-cat') || '';
            estado.categoriaActivaId = catId;
            const select = document.getElementById('filtro-categoria-cliente');
            if (select) select.value = catId;
            renderizarPildorasCategorias();
            actualizarEncabezadoCategoriaCatalogo();
            renderizarProductosCatalogo();
        });
    });
}

function poblarSelectMesas() {
    const select = document.getElementById('res-mesa-id');
    if (!select) return;
    const valorPrevio = select.value;
    const operativas = estado.mesas.filter(m => m.activa !== false && m.estado !== 'MANTENIMIENTO');
    if (operativas.length === 0) {
        select.innerHTML = '<option value="">No hay mesas disponibles en este momento</option>';
        return;
    }
    select.innerHTML = '<option value="">Seleccione una mesa...</option>' +
        operativas.map(m =>
            `<option value="${m.id}">Mesa ${UI.escaparHtml(m.numero)} — Capacidad: ${m.capacidad} pers. (${UI.escaparHtml(m.ubicacion)})</option>`
        ).join('');
    if (valorPrevio && operativas.some(m => String(m.id) === String(valorPrevio))) {
        select.value = valorPrevio;
    }
}

function construirTarjetaPromocionHtml(promo, detallada = false) {
    const imgUrl = obtenerImagenPromocion(promo);
    const itemsIncluidosHtml = detallada && Array.isArray(promo.items) && promo.items.length > 0
        ? `<ul class="mt-2 pt-2 border-t border-[#efe7dc] space-y-1 text-[11px] text-[#4a423b]">
            ${promo.items.map(it => `<li>&bull; <strong>${it.cantidad}x</strong> ${UI.escaparHtml(it.productoNombre)}</li>`).join('')}
           </ul>`
        : '';
    const ahorroVisible = Number(promo.ahorroEstimado || 0) > 0;

    return `
        <article class="card-hover rounded-2xl border border-[#e5dccf] bg-white overflow-hidden shadow-sm flex flex-col justify-between">
            <div>
                <div class="relative h-40 lg:h-44 bg-[#f3ece1] overflow-hidden">
                    <img
                        src="${UI.escaparHtml(imgUrl)}"
                        alt="${UI.escaparHtml(promo.nombre)}"
                        loading="lazy"
                        class="w-full h-full object-cover"
                    >
                    <span class="absolute top-2.5 left-2.5 px-2.5 py-0.5 rounded-full bg-[#261a14]/90 text-[#fde68a] text-[10px] font-bold uppercase tracking-wider">
                        ${UI.escaparHtml(promo.codigo)}
                    </span>
                    ${ahorroVisible
                        ? `<span class="absolute top-2.5 right-2.5 px-2.5 py-0.5 rounded-full bg-emerald-800 text-white text-[10px] font-bold tabular-nums shadow">
                                Ahorra ${UI.formatearMoneda(promo.ahorroEstimado)}
                           </span>`
                        : ''
                    }
                </div>
                <div class="p-4 space-y-1.5">
                    <h3 class="font-display text-sm sm:text-base font-bold text-[#231f1d] leading-snug">${UI.escaparHtml(promo.nombre)}</h3>
                    <p class="text-xs text-[#665e57] leading-relaxed line-clamp-2">${UI.escaparHtml(promo.descripcion || '')}</p>
                    ${itemsIncluidosHtml}
                </div>
            </div>
            <div class="px-4 pb-4 pt-2.5 flex items-center justify-between border-t border-[#f3ece1]">
                <div>
                    ${ahorroVisible
                        ? `<span class="text-[11px] text-[#8c8278] line-through block tabular-nums">${UI.formatearMoneda(promo.precioRegularReferencial)}</span>`
                        : ''
                    }
                    <span class="text-base sm:text-lg font-extrabold text-[#231f1d] tabular-nums">${UI.formatearMoneda(promo.precioPromocional)}</span>
                </div>
                <button type="button" data-add-promo="${promo.id}" class="px-4 py-2 rounded-full bg-[#7c6034] hover:bg-[#654d28] text-white text-xs font-bold transition shadow-sm">
                    + Agregar
                </button>
            </div>
        </article>
    `;
}

function enlazarBotonesAgregarPromo(contenedor) {
    if (!contenedor) return;
    contenedor.querySelectorAll('[data-add-promo]').forEach(btn => {
        btn.addEventListener('click', () => {
            const promo = estado.promociones.find(p => p.id === Number(btn.getAttribute('data-add-promo')));
            if (promo) {
                agregarAlCarrito('PROMOCION', promo.id, promo.nombre, Number(promo.precioPromocional));
            }
        });
    });
}

function renderizarPromocionesCatalogo() {
    const contenedorInicio = document.getElementById('cliente-lista-promociones');
    const contenedorTab = document.getElementById('cliente-grid-promociones-tab');

    if (estado.estadoCargaCatalogo.promociones === 'cargando') {
        const htmlCargando = construirBloqueEstadoCompacto({
            tipo: 'cargando',
            titulo: 'Cargando promociones vigentes...'
        });
        if (contenedorInicio) contenedorInicio.innerHTML = htmlCargando;
        if (contenedorTab) contenedorTab.innerHTML = htmlCargando;
        return;
    }

    if (estado.estadoCargaCatalogo.promociones === 'error') {
        const htmlError = construirBloqueEstadoCompacto({
            tipo: 'error',
            titulo: 'No se pudieron consultar las promociones vigentes',
            detalle: estado.erroresCargaCatalogo.promociones
        });
        if (contenedorInicio) {
            contenedorInicio.innerHTML = htmlError;
            enlazarBotonesReintentarCatalogo(contenedorInicio);
        }
        if (contenedorTab) {
            contenedorTab.innerHTML = htmlError;
            enlazarBotonesReintentarCatalogo(contenedorTab);
        }
        return;
    }

    if (estado.promociones.length === 0) {
        const vacioHtml = construirBloqueEstadoCompacto({
            tipo: 'vacio',
            titulo: 'No hay promociones vigentes para la fecha de hoy',
            detalle: 'Puedes explorar todos nuestros pollos a la brasa, parrillas y complementos en el Menú.',
            textoAccion: 'Explorar Menú',
            atributoAccion: 'data-ir-menu-vacio="1"'
        });
        [contenedorInicio, contenedorTab].forEach(cont => {
            if (!cont) return;
            cont.innerHTML = vacioHtml;
            cont.querySelectorAll('[data-ir-menu-vacio]').forEach(b => {
                b.addEventListener('click', () => abrirMenuCategoria(''));
            });
        });
        return;
    }

    if (contenedorInicio) {
        const promosDestacadas = estado.promociones.slice(0, MAX_PROMOCIONES_INICIO);
        contenedorInicio.innerHTML = promosDestacadas
            .map(promo => construirTarjetaPromocionHtml(promo, false))
            .join('');
        enlazarBotonesAgregarPromo(contenedorInicio);
    }

    if (contenedorTab) {
        contenedorTab.innerHTML = estado.promociones
            .map(promo => construirTarjetaPromocionHtml(promo, true))
            .join('');
        enlazarBotonesAgregarPromo(contenedorTab);
    }
}

function renderizarProductosCatalogo() {
    const contenedor = document.getElementById('cliente-lista-productos');
    if (!contenedor) return;

    if (estado.estadoCargaCatalogo.productos === 'cargando') {
        contenedor.innerHTML = construirBloqueEstadoCompacto({
            tipo: 'cargando',
            titulo: 'Cargando carta de productos...'
        });
        return;
    }

    if (estado.estadoCargaCatalogo.productos === 'error') {
        contenedor.innerHTML = construirBloqueEstadoCompacto({
            tipo: 'error',
            titulo: 'No se pudo cargar la carta de productos',
            detalle: estado.erroresCargaCatalogo.productos
        });
        enlazarBotonesReintentarCatalogo(contenedor);
        return;
    }

    const catId = estado.categoriaActivaId || document.getElementById('filtro-categoria-cliente')?.value || '';
    const termino = (estado.textoBusqueda || '').toLowerCase();

    const lista = estado.productos.filter(p => {
        const coincideCategoria = !catId || String(p.categoriaId) === String(catId);
        const coincideTexto = !termino
            || (p.nombre && p.nombre.toLowerCase().includes(termino))
            || (p.descripcion && p.descripcion.toLowerCase().includes(termino))
            || (p.codigo && p.codigo.toLowerCase().includes(termino));
        return coincideCategoria && coincideTexto;
    });

    if (lista.length === 0) {
        contenedor.innerHTML = construirBloqueEstadoCompacto({
            tipo: 'vacio',
            titulo: estado.productos.length === 0
                ? 'No hay platos disponibles registrados en la carta'
                : 'No se encontraron platos para el filtro seleccionado',
            detalle: estado.productos.length === 0
                ? 'Actualiza la página cuando el catálogo tenga productos activos.'
                : 'Prueba seleccionando otra categoría o limpiando el término de búsqueda.',
            textoAccion: estado.productos.length === 0 ? 'Actualizar' : 'Ver todos los platos',
            atributoAccion: estado.productos.length === 0 ? 'data-reintentar-catalogo="1"' : 'data-limpiar-filtros-menu="1"'
        });
        enlazarBotonesReintentarCatalogo(contenedor);
        contenedor.querySelectorAll('[data-limpiar-filtros-menu]').forEach(btn => {
            btn.addEventListener('click', () => {
                estado.categoriaActivaId = '';
                estado.textoBusqueda = '';
                const inputH = document.getElementById('input-buscar-cliente');
                const inputM = document.getElementById('input-buscar-menu');
                if (inputH) inputH.value = '';
                if (inputM) inputM.value = '';
                abrirMenuCategoria('');
            });
        });
        return;
    }

    contenedor.innerHTML = lista.map(prod => construirTarjetaProductoHorizontalHtml(prod)).join('');
    enlazarBotonesAgregarProducto(contenedor);
}

/* =========================================================
   CARRITO Y CONFIRMACIÓN DE PEDIDO (Con autenticación contextual)
   ========================================================= */

function actualizarContadorHeaderCarrito() {
    const badge = document.getElementById('badge-contador-carrito');
    const totalUnidades = estado.carrito.reduce((acc, item) => acc + Number(item.cantidad || 0), 0);

    if (badge) {
        badge.textContent = String(totalUnidades);
        if (totalUnidades > 0) {
            badge.classList.remove('hidden');
        } else {
            badge.classList.add('hidden');
        }
    }

    const elContadorTexto = document.getElementById('carrito-contador-texto');
    if (elContadorTexto) {
        elContadorTexto.textContent = `${totalUnidades} ${totalUnidades === 1 ? 'producto' : 'productos'}`;
    }

    const elStatCarrito = document.getElementById('cuenta-stat-carrito');
    if (elStatCarrito) {
        elStatCarrito.textContent = String(totalUnidades);
    }
}

function obtenerImagenItemCarrito(item) {
    if (!item) return IMAGENES_RESPALDO.pollo;
    if (item.tipo === 'PROMOCION') {
        const promo = estado.promociones.find(p => Number(p.id) === Number(item.id));
        return obtenerImagenPromocion(promo || { nombre: item.nombre });
    }
    const prod = estado.productos.find(p => Number(p.id) === Number(item.id));
    if (prod) {
        return obtenerImagenProducto(prod);
    }
    return obtenerImagenRespaldoPorTexto(item.nombre || '');
}

function agregarAlCarrito(tipo, id, nombre, precioUnitario, cantidadAAgregar = 1, notasCocina = '') {
    const cantidad = Math.max(1, Number(cantidadAAgregar || 1));
    const notasNormalizadas = String(notasCocina || '').trim().slice(0, 250);

    if (tipo === 'PRODUCTO') {
        const prod = estado.productos.find(p => Number(p.id) === Number(id));
        if (prod) {
            const stockRestante = obtenerStockRestanteProducto(prod);
            if (stockRestante <= 0) {
                UI.mostrarToast(`Ya alcanzaste el stock disponible de ${nombre}.`, 'advertencia');
                return;
            }
            if (cantidad > stockRestante) {
                UI.mostrarToast(`Solo quedan ${stockRestante} unidades disponibles de ${nombre}.`, 'advertencia');
                return;
            }
        }
    }

    // Solo combinar si coinciden el tipo, el ID y exactamente la misma personalización (notasCocina)
    const existente = estado.carrito.find(
        item => item.tipo === tipo
            && Number(item.id) === Number(id)
            && String(item.notasCocina || '').trim() === notasNormalizadas
    );

    if (existente) {
        existente.cantidad += cantidad;
    } else {
        estado.carrito.push({
            tipo,
            id,
            nombre,
            precioUnitario,
            cantidad,
            notasCocina: notasNormalizadas
        });
    }
    guardarContextoCliente();
    UI.mostrarToast(`${nombre} agregado al carrito`, 'exito');
    renderizarCarrito();
}

function obtenerTipoPedidoSeleccionado() {
    const seleccionado = document.querySelector('input[name="tipoPedido"]:checked');
    return seleccionado ? seleccionado.value : 'DELIVERY';
}

function mostrarPasoCarrito(paso = 'revision') {
    const tieneProductos = estado.carrito.length > 0;
    const pasoEfectivo = (paso === 'entrega' && tieneProductos) ? 'entrega' : 'revision';
    estado.pasoCarrito = pasoEfectivo;

    const panelRevision = document.getElementById('panel-revision-carrito');
    const panelEntrega = document.getElementById('panel-entrega-confirmacion-carrito');
    const btnSeguirComprando = document.getElementById('btn-seguir-comprando-carrito');
    const btnVolverRevision = document.getElementById('btn-volver-revision-carrito');
    const btnIrPagar = document.getElementById('btn-ir-pagar-carrito');
    const btnConfirmar = document.getElementById('btn-confirmar-pedido-cliente');
    const tituloPanel = document.getElementById('carrito-titulo-panel');
    const etiquetaPaso = document.getElementById('carrito-etiqueta-paso');

    if (pasoEfectivo === 'entrega') {
        panelRevision?.classList.add('hidden');
        panelEntrega?.classList.remove('hidden');
        btnSeguirComprando?.classList.add('hidden');
        btnVolverRevision?.classList.remove('hidden');
        btnIrPagar?.classList.add('hidden');
        btnConfirmar?.classList.remove('hidden');
        if (tituloPanel) tituloPanel.textContent = 'Entrega y confirmación';
        if (etiquetaPaso) etiquetaPaso.textContent = 'Paso 2 de 2';
    } else {
        panelRevision?.classList.remove('hidden');
        panelEntrega?.classList.add('hidden');
        btnSeguirComprando?.classList.remove('hidden');
        btnVolverRevision?.classList.add('hidden');
        btnIrPagar?.classList.remove('hidden');
        btnConfirmar?.classList.add('hidden');
        if (tituloPanel) tituloPanel.textContent = 'Mi carrito';
        if (etiquetaPaso) etiquetaPaso.textContent = 'Revisión';
    }
}

function renderizarCarrito() {
    actualizarContadorHeaderCarrito();

    const contenedor = document.getElementById('carrito-items-contenedor');
    if (!contenedor) return;
    const tipo = obtenerTipoPedidoSeleccionado();
    const costoEnvio = tipo === 'DELIVERY' ? COSTO_DELIVERY : 0.00;
    const btnIrPagar = document.getElementById('btn-ir-pagar-carrito');
    const txtIrPagar = document.getElementById('btn-ir-pagar-texto');

    if (estado.carrito.length === 0) {
        mostrarPasoCarrito('revision');
        contenedor.innerHTML = `
            <div class="py-7 px-4 text-center bg-white rounded-2xl border border-[#e5dccf] text-[#8c8278] text-xs">
                Tu carrito está vacío. Agrega platos o promociones de la carta para continuar.
            </div>
        `;
        document.getElementById('carrito-subtotal').textContent = UI.formatearMoneda(0);
        document.getElementById('carrito-envio').textContent = UI.formatearMoneda(costoEnvio);
        document.getElementById('carrito-total').textContent = UI.formatearMoneda(0);
        if (btnIrPagar) {
            btnIrPagar.disabled = true;
        }
        if (txtIrPagar) {
            txtIrPagar.textContent = `Ir a pagar · ${UI.formatearMoneda(0)}`;
        }
        return;
    }

    let subtotal = 0;
    contenedor.innerHTML = estado.carrito.map((item, idx) => {
        const subItem = item.cantidad * item.precioUnitario;
        subtotal += subItem;
        const imgUrl = obtenerImagenItemCarrito(item);
        const notaLimpia = String(item.notasCocina || '').trim();

        return `
            <article class="bg-white rounded-2xl border border-[#e5dccf] p-3 shadow-sm flex items-start gap-3">
                <div class="w-16 h-16 rounded-xl bg-[#f3ece1] overflow-hidden shrink-0 border border-[#efe7dc]">
                    <img
                        src="${UI.escaparHtml(imgUrl)}"
                        alt="${UI.escaparHtml(item.nombre)}"
                        loading="lazy"
                        class="w-full h-full object-cover"
                    >
                </div>

                <div class="flex-1 min-w-0 space-y-1.5">
                    <div class="flex items-start justify-between gap-2">
                        <div class="min-w-0">
                            <h4 class="font-display font-bold text-xs sm:text-sm text-[#231f1d] leading-snug truncate">
                                ${UI.escaparHtml(item.nombre)}
                            </h4>
                            ${notaLimpia ? `
                                <p class="text-[11px] text-[#665e57] leading-snug mt-0.5 break-words">
                                    ${UI.escaparHtml(notaLimpia)}
                                </p>
                            ` : ''}
                        </div>
                        <button
                            type="button"
                            data-cart-del="${idx}"
                            aria-label="Eliminar producto del carrito"
                            title="Eliminar producto"
                            class="w-7 h-7 rounded-lg text-[#dc2626] hover:bg-red-50 flex items-center justify-center shrink-0 transition"
                        >
                            <svg class="w-4 h-4" fill="none" stroke="currentColor" stroke-width="2" viewBox="0 0 24 24">
                                <path stroke-linecap="round" stroke-linejoin="round" d="M19 7l-.867 12.142A2 2 0 0116.138 21H7.862a2 2 0 01-1.995-1.858L5 7m5 4v6m4-6v6m1-10V4a1 1 0 00-1-1h-4a1 1 0 00-1 1v3M4 7h16"></path>
                            </svg>
                        </button>
                    </div>

                    <div class="flex items-center justify-between gap-2 pt-0.5">
                        <div>
                            <span class="font-extrabold text-xs sm:text-sm text-[#231f1d] tabular-nums">
                                ${UI.formatearMoneda(subItem)}
                            </span>
                            ${item.cantidad > 1 ? `
                                <span class="block text-[10px] text-[#8c8278] tabular-nums">
                                    ${UI.formatearMoneda(item.precioUnitario)} c/u
                                </span>
                            ` : ''}
                        </div>

                        <div class="inline-flex items-center border border-[#d4c6b4] rounded-xl overflow-hidden bg-[#faf6f0] h-8">
                            <button type="button" data-cart-dec="${idx}" aria-label="Disminuir cantidad" class="w-7 h-full flex items-center justify-center hover:bg-[#efe7dc] font-bold text-[#231f1d] transition">&minus;</button>
                            <span class="px-2 text-xs font-extrabold text-[#231f1d] tabular-nums select-none">${item.cantidad}</span>
                            <button type="button" data-cart-inc="${idx}" aria-label="Aumentar cantidad" class="w-7 h-full flex items-center justify-center hover:bg-[#efe7dc] font-bold text-[#231f1d] transition">+</button>
                        </div>
                    </div>
                </div>
            </article>
        `;
    }).join('');

    const total = subtotal + costoEnvio;
    document.getElementById('carrito-subtotal').textContent = UI.formatearMoneda(subtotal);
    document.getElementById('carrito-envio').textContent = UI.formatearMoneda(costoEnvio);
    document.getElementById('carrito-total').textContent = UI.formatearMoneda(total);

    if (btnIrPagar) {
        btnIrPagar.disabled = false;
    }
    if (txtIrPagar) {
        txtIrPagar.textContent = `Ir a pagar · ${UI.formatearMoneda(total)}`;
    }
    mostrarPasoCarrito(estado.pasoCarrito);

    contenedor.querySelectorAll('[data-cart-dec]').forEach(btn => {
        btn.addEventListener('click', () => {
            const idx = Number(btn.getAttribute('data-cart-dec'));
            if (estado.carrito[idx].cantidad > 1) {
                estado.carrito[idx].cantidad -= 1;
            } else {
                estado.carrito.splice(idx, 1);
            }
            guardarContextoCliente();
            renderizarCarrito();
        });
    });

    contenedor.querySelectorAll('[data-cart-inc]').forEach(btn => {
        btn.addEventListener('click', () => {
            const idx = Number(btn.getAttribute('data-cart-inc'));
            const item = estado.carrito[idx];
            if (item && item.tipo === 'PRODUCTO') {
                const prod = estado.productos.find(p => Number(p.id) === Number(item.id));
                if (prod && obtenerStockRestanteProducto(prod) <= 0) {
                    UI.mostrarToast(`Ya alcanzaste el stock disponible de ${item.nombre}.`, 'advertencia');
                    return;
                }
            }
            estado.carrito[idx].cantidad += 1;
            guardarContextoCliente();
            renderizarCarrito();
        });
    });

    contenedor.querySelectorAll('[data-cart-del]').forEach(btn => {
        btn.addEventListener('click', () => {
            const idx = Number(btn.getAttribute('data-cart-del'));
            estado.carrito.splice(idx, 1);
            guardarContextoCliente();
            renderizarCarrito();
        });
    });

    contenedor.querySelectorAll('[data-cart-nota]').forEach(input => {
        input.addEventListener('input', (e) => {
            const idx = Number(input.getAttribute('data-cart-nota'));
            estado.carrito[idx].notasCocina = e.target.value;
            guardarContextoCliente();
        });
    });
}

async function enviarNuevoPedido(e) {
    e.preventDefault();
    if (estado.carrito.length === 0) {
        UI.mostrarToast('Agrega al menos un producto o promoción al carrito.', 'advertencia');
        return;
    }

    if (estado.pasoCarrito !== 'entrega') {
        mostrarPasoCarrito('entrega');
        return;
    }

    if (!estado.sesion) {
        abrirModalAuth(
            { tipo: 'CONFIRMAR_PEDIDO' },
            'Inicia sesión para confirmar tu pedido. Tus productos en el carrito se conservarán.'
        );
        return;
    }

    const tipoPedido = obtenerTipoPedidoSeleccionado();
    const direccionEntrega = document.getElementById('ped-direccion').value.trim();
    const referenciaDireccion = document.getElementById('ped-referencia').value.trim();
    const telefonoDestinatario = document.getElementById('ped-telefono').value.trim();
    const observacionesGenerales = document.getElementById('ped-observaciones').value.trim();

    if (tipoPedido === 'DELIVERY' && (!direccionEntrega || !telefonoDestinatario)) {
        UI.mostrarToast('Completa la dirección y el teléfono para el envío por delivery.', 'advertencia');
        return;
    }

    const btn = document.getElementById('btn-confirmar-pedido-cliente');
    btn.disabled = true;
    btn.textContent = 'Procesando pedido...';

    try {
        const payload = {
            tipoPedido,
            direccionEntrega: tipoPedido === 'DELIVERY' ? direccionEntrega : null,
            referenciaDireccion: tipoPedido === 'DELIVERY' ? (referenciaDireccion || null) : null,
            telefonoDestinatario: tipoPedido === 'DELIVERY' ? telefonoDestinatario : null,
            observacionesGenerales: observacionesGenerales || null,
            items: estado.carrito.map(item => ({
                productoId: item.tipo === 'PRODUCTO' ? item.id : null,
                promocionId: item.tipo === 'PROMOCION' ? item.id : null,
                cantidad: item.cantidad,
                notasCocina: item.notasCocina.trim() || null
            }))
        };

        const respuesta = await ApiClient.post('/api/pedidos', payload);
        UI.mostrarToast(`Pedido ${respuesta.datos.numeroPedido} registrado con éxito`, 'exito');
        estado.carrito = [];
        estado.pasoCarrito = 'revision';
        document.getElementById('ped-observaciones').value = '';
        guardarContextoCliente();
        await cargarDatosCatalogoYMesas();
        await cambiarPestana('pedidos');
    } catch (error) {
        if (error?.status === 401) {
            await manejarSesionExpirada();
            return;
        }
        UI.mostrarToast(error.message, 'error');
    } finally {
        btn.disabled = false;
        btn.innerHTML = '<span>Confirmar Pedido</span><span aria-hidden="true">&rarr;</span>';
    }
}

/* =========================================================
   PEDIDOS, SEGUIMIENTO Y PAGOS
   ========================================================= */

async function cargarMisPedidos({ silencioso = false } = {}) {
    if (!estado.sesion || estado.cargandoMisPedidos) {
        return;
    }
    estado.cargandoMisPedidos = true;
    const contenedor = document.getElementById('contenedor-mis-pedidos');
    const elSync = document.getElementById('cliente-pedidos-ultima-sync');

    try {
        const respuesta = await ApiClient.get('/api/pedidos/mis-pedidos');
        estado.misPedidos = respuesta?.datos || [];
        estado.errorAutoRefrescoNotificado = false;
        if (elSync) {
            const ahora = new Date().toLocaleTimeString('es-PE', {
                hour: '2-digit',
                minute: '2-digit',
                second: '2-digit'
            });
            elSync.textContent = `Actualizado: ${ahora}`;
        }
        renderizarMisPedidos();
        renderizarVistaCuenta();
    } catch (error) {
        if (error?.status === 401) {
            await manejarSesionExpirada();
            return;
        }
        if (!silencioso && contenedor) {
            contenedor.innerHTML = `<div class="p-4 rounded-xl bg-red-50 border border-red-200 text-red-800 text-xs">${UI.escaparHtml(error.message)}</div>`;
        } else if (silencioso && !estado.errorAutoRefrescoNotificado) {
            estado.errorAutoRefrescoNotificado = true;
            UI.mostrarToast('No se pudo actualizar automáticamente el seguimiento. Reintentando...', 'advertencia');
        }
    } finally {
        estado.cargandoMisPedidos = false;
    }
}

async function refrescarPedidoIndividualCliente(pedidoId) {
    if (!estado.sesion) return;
    try {
        const respuesta = await ApiClient.get(`/api/pedidos/${pedidoId}`);
        const actualizado = respuesta?.datos;
        if (actualizado) {
            const idx = estado.misPedidos.findIndex(p => p.id === Number(pedidoId));
            if (idx >= 0) {
                estado.misPedidos[idx] = actualizado;
            } else {
                estado.misPedidos.unshift(actualizado);
            }
            renderizarMisPedidos();
            UI.mostrarToast(`Estado del pedido ${actualizado.numeroPedido} actualizado`, 'info');
        }
    } catch (error) {
        if (error?.status === 401) {
            await manejarSesionExpirada();
            return;
        }
        UI.mostrarToast(error.message || 'No se pudo consultar el pedido.', 'error');
    }
}

function etiquetaEstadoPedidoCliente(estadoPedido) {
    const mapa = {
        PENDIENTE: 'Pendiente de confirmación',
        CONFIRMADO: 'Confirmado en cocina',
        EN_PREPARACION: 'En preparación',
        LISTO: 'Listo para despacho',
        EN_CAMINO: 'En camino',
        ENTREGADO: 'Entregado',
        CANCELADO: 'Cancelado'
    };
    return mapa[estadoPedido] || estadoPedido || '—';
}

function etiquetaEstadoEntregaCliente(estadoEntrega) {
    const mapa = {
        PENDIENTE_ASIGNACION: 'Pendiente de asignación',
        ASIGNADO: 'Repartidor asignado',
        EN_RUTA: 'En ruta al domicilio',
        ENTREGADO: 'Entrega completada',
        INCIDENCIA: 'Incidencia / Cancelado'
    };
    return mapa[estadoEntrega] || estadoEntrega || '—';
}

function obtenerEstadoEtapasDelivery(estadoPedido) {
    let indiceActual = 0;
    if (estadoPedido === 'LISTO') {
        indiceActual = 1;
    } else if (estadoPedido === 'EN_CAMINO') {
        indiceActual = 2;
    } else if (estadoPedido === 'ENTREGADO') {
        indiceActual = 3;
    }

    const subdetallePreparacion =
        estadoPedido === 'PENDIENTE'
            ? 'Orden recibida, por confirmar en cocina'
            : estadoPedido === 'CONFIRMADO'
                ? 'Orden confirmada por cocina'
                : 'Preparándose en horno principal';

    const definicion = [
        {
            codigo: 'EN_PREPARACION',
            titulo: 'En preparación',
            descripcion: indiceActual === 0 ? subdetallePreparacion : 'Cocina completó la preparación'
        },
        {
            codigo: 'LISTO',
            titulo: 'Listo',
            descripcion: 'Empaquetado y listo para reparto'
        },
        {
            codigo: 'EN_CAMINO',
            titulo: 'En camino',
            descripcion: 'Motorizado en ruta hacia tu dirección'
        },
        {
            codigo: 'ENTREGADO',
            titulo: 'Entregado',
            descripcion: 'Pedido recibido en el destino'
        }
    ];

    return definicion.map((etapa, idx) => {
        let condicion = 'PENDIENTE';
        if (estadoPedido === 'ENTREGADO') {
            condicion = idx === 3 ? 'ACTUAL_COMPLETADO' : 'COMPLETADO';
        } else if (idx < indiceActual) {
            condicion = 'COMPLETADO';
        } else if (idx === indiceActual) {
            condicion = 'ACTUAL';
        }
        return {
            ...etapa,
            paso: idx + 1,
            condicion
        };
    });
}

function renderizarSeguimientoDelivery(ped) {
    if (ped.tipoPedido !== 'DELIVERY') {
        return '';
    }

    const entrega = ped.entrega || null;

    if (ped.estado === 'CANCELADO') {
        return `
            <div class="rounded-xl border border-red-200 bg-red-50/80 p-4 space-y-2 text-xs" data-seguimiento-delivery="${ped.id}">
                <div class="flex flex-wrap items-center justify-between gap-2">
                    <span class="font-bold uppercase tracking-wider text-red-900">Seguimiento de Delivery — Pedido Cancelado</span>
                    ${entrega?.estadoEntrega ? `<span class="px-2 py-0.5 rounded bg-red-100 text-red-800 font-semibold">${UI.escaparHtml(etiquetaEstadoEntregaCliente(entrega.estadoEntrega))} (${UI.escaparHtml(entrega.estadoEntrega)})</span>` : ''}
                </div>
                ${entrega ? `
                    <p class="text-red-900">
                        <strong>Dirección registrada:</strong> ${UI.escaparHtml(entrega.direccionEntrega)}
                        ${entrega.referenciaDireccion ? ` (${UI.escaparHtml(entrega.referenciaDireccion)})` : ''}
                        — <strong>Tel:</strong> ${UI.escaparHtml(entrega.telefonoDestinatario)}
                    </p>
                ` : ''}
            </div>
        `;
    }

    const etapas = obtenerEstadoEtapasDelivery(ped.estado);
    const pasosHtml = etapas.map(etapa => {
        const esCompletado = etapa.condicion === 'COMPLETADO';
        const esFinalEntregado = etapa.condicion === 'ACTUAL_COMPLETADO';
        const esActual = etapa.condicion === 'ACTUAL';

        let claseContenedor = 'bg-[#faf6f0] border-[#e5dccf] text-[#8c8278] opacity-80';
        let claseCirculo = 'bg-stone-200 text-stone-600 border border-stone-300';
        let iconoCirculo = String(etapa.paso);
        let etiquetaEstadoEtapa = '<span class="px-2 py-0.5 rounded bg-stone-200/80 text-stone-600 text-[10px] font-bold uppercase tracking-wide">Pendiente</span>';

        if (esCompletado) {
            claseContenedor = 'bg-emerald-50/90 border-emerald-500 text-emerald-950';
            claseCirculo = 'bg-emerald-700 text-white';
            iconoCirculo = '&#10003;';
            etiquetaEstadoEtapa = '<span class="px-2 py-0.5 rounded bg-emerald-100 text-emerald-800 text-[10px] font-bold uppercase tracking-wide">Completado</span>';
        } else if (esFinalEntregado) {
            claseContenedor = 'bg-emerald-100/90 border-emerald-700 ring-2 ring-emerald-700/20 text-emerald-950 shadow-sm';
            claseCirculo = 'bg-emerald-800 text-white';
            iconoCirculo = '&#10003;';
            etiquetaEstadoEtapa = '<span class="px-2 py-0.5 rounded bg-emerald-800 text-white text-[10px] font-bold uppercase tracking-wide">Estado actual &bull; Completado</span>';
        } else if (esActual) {
            claseContenedor = 'bg-[#fef3c7]/90 border-[#b45309] ring-2 ring-[#b45309]/25 text-[#231f1d] shadow-sm';
            claseCirculo = 'bg-[#7c1d1d] text-white';
            iconoCirculo = String(etapa.paso);
            etiquetaEstadoEtapa = '<span class="px-2 py-0.5 rounded bg-[#7c1d1d] text-white text-[10px] font-bold uppercase tracking-wide">Estado actual</span>';
        }

        return `
            <li data-etapa-codigo="${etapa.codigo}" data-etapa-condicion="${etapa.condicion}" class="rounded-xl border p-3 flex flex-col justify-between gap-2 transition ${claseContenedor}">
                <div class="flex items-center justify-between gap-2">
                    <span class="w-6 h-6 rounded-full text-xs font-extrabold flex items-center justify-center shrink-0 ${claseCirculo}">
                        ${iconoCirculo}
                    </span>
                    ${etiquetaEstadoEtapa}
                </div>
                <div>
                    <p class="font-display text-xs sm:text-sm font-bold leading-snug">${UI.escaparHtml(etapa.titulo)}</p>
                    <p class="text-[11px] leading-snug mt-0.5 opacity-90">${UI.escaparHtml(etapa.descripcion)}</p>
                </div>
            </li>
        `;
    }).join('');

    const datosEntregaHtml = entrega ? `
        <div class="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-2.5 pt-3 border-t border-[#dfd5c6] text-xs text-[#3d352e]">
            <div class="bg-[#fffdf9] rounded-lg p-2.5 border border-[#e5dccf]">
                <span class="text-[10px] font-bold uppercase tracking-wider text-[#7c1d1d] block">Destino de Entrega</span>
                <p class="font-semibold text-[#231f1d] mt-0.5">${UI.escaparHtml(entrega.direccionEntrega)}</p>
                ${entrega.referenciaDireccion ? `<p class="text-[11px] text-[#665e57] mt-0.5">Ref.: ${UI.escaparHtml(entrega.referenciaDireccion)}</p>` : ''}
            </div>
            <div class="bg-[#fffdf9] rounded-lg p-2.5 border border-[#e5dccf]">
                <span class="text-[10px] font-bold uppercase tracking-wider text-[#7c1d1d] block">Contacto y Estado de Reparto</span>
                <p class="font-semibold text-[#231f1d] mt-0.5">Tel. receptor: <span class="font-mono">${UI.escaparHtml(entrega.telefonoDestinatario)}</span></p>
                <p class="text-[11px] text-[#665e57] mt-0.5">
                    Estado despacho: <strong>${UI.escaparHtml(etiquetaEstadoEntregaCliente(entrega.estadoEntrega))}</strong>
                    <span class="font-mono text-[10px]">(${UI.escaparHtml(entrega.estadoEntrega)})</span>
                </p>
            </div>
            <div class="bg-[#fffdf9] rounded-lg p-2.5 border border-[#e5dccf] sm:col-span-2 lg:col-span-1">
                <span class="text-[10px] font-bold uppercase tracking-wider text-[#7c1d1d] block">Motorizado y Tiempos Registrados</span>
                <p class="font-semibold text-[#231f1d] mt-0.5">
                    ${entrega.repartidorNombreCompleto
                        ? `Repartidor: ${UI.escaparHtml(entrega.repartidorNombreCompleto)}`
                        : 'Repartidor: Por asignar en despacho'}
                </p>
                <div class="text-[11px] text-[#665e57] mt-0.5 space-y-0.5">
                    ${entrega.horaAsignacion ? `<p>Asignación: ${UI.formatearFechaHora(entrega.horaAsignacion)}</p>` : ''}
                    ${entrega.horaSalida ? `<p>Salida a ruta: ${UI.formatearFechaHora(entrega.horaSalida)}</p>` : ''}
                    ${entrega.horaEntregaReal ? `<p class="text-emerald-800 font-semibold">Entregado: ${UI.formatearFechaHora(entrega.horaEntregaReal)}</p>` : ''}
                </div>
            </div>
            ${entrega.observacionesEntrega ? `
                <div class="sm:col-span-2 lg:col-span-3 bg-[#fffdf9] rounded-lg p-2.5 border border-[#e5dccf]">
                    <span class="text-[10px] font-bold uppercase tracking-wider text-[#7c1d1d] block">Observaciones de Entrega</span>
                    <p class="text-xs text-[#3d352e] mt-0.5">${UI.escaparHtml(entrega.observacionesEntrega)}</p>
                </div>
            ` : ''}
        </div>
    ` : '';

    return `
        <section aria-label="Seguimiento por estados de pedido a domicilio" data-seguimiento-delivery="${ped.id}" class="rounded-xl border border-[#dfd5c6] bg-[#faf6f0] p-4 space-y-3">
            <div class="flex flex-wrap items-center justify-between gap-2">
                <div>
                    <span class="text-[10px] font-bold uppercase tracking-wider text-[#7c1d1d] block">Seguimiento de Pedido Delivery</span>
                    <h3 class="font-display text-sm font-bold text-[#231f1d]">
                        Estado actual: <span class="text-[#7c1d1d]">${UI.escaparHtml(etiquetaEstadoPedidoCliente(ped.estado))}</span>
                        <span class="font-mono text-xs text-[#665e57]">(${UI.escaparHtml(ped.estado)})</span>
                    </h3>
                </div>
                <button type="button" data-refrescar-pedido="${ped.id}" class="px-3 py-1 rounded-lg border border-[#d4c6b4] bg-[#fffdf9] hover:bg-[#f3ece1] text-[11px] font-bold text-[#4a423b] transition">
                    Actualizar estado
                </button>
            </div>

            <ol class="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-2.5">
                ${pasosHtml}
            </ol>

            ${datosEntregaHtml}
        </section>
    `;
}

function renderizarMisPedidos() {
    const contenedor = document.getElementById('contenedor-mis-pedidos');
    if (!contenedor) return;

    if (estado.misPedidos.length === 0) {
        contenedor.innerHTML = construirBloqueEstadoCompacto({
            tipo: 'vacio',
            titulo: 'Aún no tienes pedidos registrados en tu cuenta',
            detalle: 'Agrega tus platos favoritos desde el Menú para realizar tu primer pedido.',
            textoAccion: 'Ir al Menú',
            atributoAccion: 'data-ir-menu-pedidos="1"'
        });
        contenedor.querySelectorAll('[data-ir-menu-pedidos]').forEach(btn => {
            btn.addEventListener('click', () => cambiarPestana('menu'));
        });
        return;
    }

    contenedor.innerHTML = estado.misPedidos.map(ped => {
        const itemsHtml = (ped.detalles || []).map(d => `
            <li class="flex justify-between text-xs py-1.5 border-b border-[#e5dccf]/70 last:border-0">
                <span><strong class="text-[#7c1d1d]">${d.cantidad}x</strong> ${UI.escaparHtml(d.descripcionItem)} ${d.notasCocina ? `<em class="text-[#8c8278]">(${UI.escaparHtml(d.notasCocina)})</em>` : ''}</span>
                <span class="font-semibold tabular-nums">${UI.formatearMoneda(d.subtotal)}</span>
            </li>
        `).join('');

        const historialHtml = (ped.historial || []).map(h => `
            <span class="inline-flex items-center gap-1 px-2 py-0.5 rounded bg-[#faf6f0] border border-[#e5dccf] text-[#4a423b] text-[11px]">
                ${UI.escaparHtml(h.estadoNuevo)} (${UI.formatearFechaHora(h.fechaCambio)})
            </span>
        `).join(' &rarr; ');

        const puedeCancelar = ped.estado === 'PENDIENTE';
        const puedePagar = !ped.pagadoCompletamente && ped.estado !== 'CANCELADO';
        const seguimientoDeliveryHtml = renderizarSeguimientoDelivery(ped);

        return `
            <article class="bg-[#fffdf9] rounded-xl border border-[#dfd5c6] p-5 shadow-sm space-y-3.5">
                <div class="flex flex-wrap items-center justify-between gap-2 border-b border-[#e5dccf] pb-3">
                    <div class="flex flex-wrap items-center gap-1.5">
                        <span class="font-mono font-extrabold text-sm text-[#231f1d]">${UI.escaparHtml(ped.numeroPedido)}</span>
                        <span class="px-2.5 py-0.5 rounded-md text-xs font-bold bg-[#f3ece1] text-[#4a423b]">${UI.escaparHtml(ped.tipoPedido)}</span>
                        <span class="px-2.5 py-0.5 rounded-md text-xs font-bold ${
                            ped.estado === 'CANCELADO' ? 'bg-red-100 text-red-800' :
                            ped.estado === 'ENTREGADO' ? 'bg-emerald-100 text-emerald-800' : 'bg-[#fef3c7] text-[#92400e]'
                        }">${UI.escaparHtml(etiquetaEstadoPedidoCliente(ped.estado))} (${UI.escaparHtml(ped.estado)})</span>
                        <span class="px-2.5 py-0.5 rounded-md text-xs font-bold ${
                            ped.pagadoCompletamente ? 'bg-emerald-800 text-white' : 'bg-stone-200 text-stone-700'
                        }">${ped.pagadoCompletamente ? 'PAGADO' : 'PAGO PENDIENTE'}</span>
                    </div>
                    <span class="text-xs text-[#665e57]">${UI.formatearFechaHora(ped.creadoEn)}</span>
                </div>

                ${seguimientoDeliveryHtml}

                <ul class="divide-y divide-[#e5dccf]/70">${itemsHtml}</ul>

                <div class="flex flex-wrap items-center justify-between gap-3 pt-2.5 border-t border-[#e5dccf]">
                    <div class="text-xs space-y-1">
                        <div class="text-[#665e57] flex flex-wrap items-center gap-1">Trazabilidad: ${historialHtml}</div>
                    </div>
                    <div class="flex items-center gap-2.5">
                        <span class="text-lg font-extrabold text-[#7c1d1d] tabular-nums">${UI.formatearMoneda(ped.total)}</span>
                        ${puedePagar ? `
                            <button type="button" data-pagar-pedido="${ped.id}" class="px-3.5 py-1.5 rounded-lg bg-emerald-800 hover:bg-emerald-900 text-white text-xs font-bold transition shadow-sm">
                                Pagar Ahora
                            </button>
                        ` : ''}
                        ${puedeCancelar ? `
                            <button type="button" data-cancelar-pedido="${ped.id}" class="px-3.5 py-1.5 rounded-lg border border-red-300 text-red-800 hover:bg-red-50 text-xs font-bold transition">
                                Cancelar Pedido
                            </button>
                        ` : ''}
                    </div>
                </div>
            </article>
        `;
    }).join('');

    contenedor.querySelectorAll('[data-refrescar-pedido]').forEach(btn => {
        btn.addEventListener('click', () => refrescarPedidoIndividualCliente(Number(btn.getAttribute('data-refrescar-pedido'))));
    });

    contenedor.querySelectorAll('[data-cancelar-pedido]').forEach(btn => {
        btn.addEventListener('click', () => cancelarPedidoCliente(Number(btn.getAttribute('data-cancelar-pedido'))));
    });

    contenedor.querySelectorAll('[data-pagar-pedido]').forEach(btn => {
        btn.addEventListener('click', () => {
            const ped = estado.misPedidos.find(p => p.id === Number(btn.getAttribute('data-pagar-pedido')));
            if (ped) abrirModalPago(ped);
        });
    });
}

async function cancelarPedidoCliente(pedidoId) {
    try {
        await ApiClient.patch(`/api/pedidos/${pedidoId}/estado`, {
            estadoNuevo: 'CANCELADO',
            comentario: 'Cancelado por el cliente desde su portal web'
        });
        UI.mostrarToast('Pedido cancelado correctamente', 'info');
        await cargarMisPedidos();
        await cargarDatosCatalogoYMesas();
    } catch (error) {
        if (error?.status === 401) {
            await manejarSesionExpirada();
            return;
        }
        UI.mostrarToast(error.message, 'error');
    }
}

function calcularSaldoPendientePedido(pedido) {
    const pagado = (pedido.pagos || [])
        .filter(pg => pg.estado === 'COMPLETADO')
        .reduce((acc, pg) => acc + Number(pg.monto || 0), 0);
    return Math.max(0, Number((Number(pedido.total || 0) - pagado).toFixed(2)));
}

function abrirModalPago(pedido) {
    estado.pedidoPagoActual = pedido;
    const saldoPendiente = calcularSaldoPendientePedido(pedido);
    document.getElementById('pago-cliente-pedido-id').value = pedido.id;
    document.getElementById('pago-cliente-numero-pedido').textContent = pedido.numeroPedido;
    document.getElementById('pago-cliente-monto-texto').textContent = UI.formatearMoneda(saldoPendiente);
    document.getElementById('pago-cliente-referencia').value = '';
    document.getElementById('modal-pago-cliente').classList.remove('hidden');
}

function cerrarModalPago() {
    document.getElementById('modal-pago-cliente').classList.add('hidden');
    estado.pedidoPagoActual = null;
}

async function enviarPagoCliente(e) {
    e.preventDefault();
    if (!estado.pedidoPagoActual) return;

    const saldoPendiente = calcularSaldoPendientePedido(estado.pedidoPagoActual);
    try {
        const payload = {
            pedidoId: estado.pedidoPagoActual.id,
            metodoPago: document.getElementById('pago-cliente-metodo').value,
            monto: saldoPendiente,
            montoRecibido: saldoPendiente,
            referenciaTransaccion: document.getElementById('pago-cliente-referencia').value.trim()
        };
        await ApiClient.post('/api/pagos', payload);
        UI.mostrarToast('Pago registrado exitosamente', 'exito');
        cerrarModalPago();
        await cargarMisPedidos();
    } catch (error) {
        if (error?.status === 401) {
            cerrarModalPago();
            await manejarSesionExpirada();
            return;
        }
        UI.mostrarToast(error.message, 'error');
    }
}

/* =========================================================
   RESERVAS DE MESA (Integrada en Cuenta con autenticación contextual)
   ========================================================= */

async function enviarNuevaReserva(e) {
    e.preventDefault();
    const mesaId = Number(document.getElementById('res-mesa-id').value);
    const fechaLocal = document.getElementById('res-fecha-hora').value;
    const cantidadPersonas = Number(document.getElementById('res-personas').value);
    const duracionEstimadaMin = Number(document.getElementById('res-duracion').value);
    const observaciones = document.getElementById('res-observaciones').value.trim();

    if (!mesaId || !fechaLocal) {
        UI.mostrarToast('Selecciona una mesa y la fecha/hora de reserva.', 'advertencia');
        return;
    }

    if (!estado.sesion) {
        guardarContextoCliente();
        abrirModalAuth(
            { tipo: 'CONFIRMAR_RESERVA' },
            'Inicia sesión para confirmar tu reserva de mesa. Los datos ingresados se conservarán.'
        );
        return;
    }

    try {
        const fechaIsoOffset = new Date(fechaLocal).toISOString();
        const payload = {
            mesaId,
            fechaHoraReserva: fechaIsoOffset,
            duracionEstimadaMin,
            cantidadPersonas,
            observaciones: observaciones || null
        };
        const res = await ApiClient.post('/api/reservas', payload);
        UI.mostrarToast(`Reserva ${res.datos.codigoReserva} creada con éxito`, 'exito');
        document.getElementById('res-observaciones').value = '';
        guardarContextoCliente();
        await cargarMisReservas();
    } catch (error) {
        if (error?.status === 401) {
            await manejarSesionExpirada();
            return;
        }
        UI.mostrarToast(error.message, 'error');
    }
}

async function cargarMisReservas() {
    const contenedor = document.getElementById('contenedor-mis-reservas');
    if (!estado.sesion) {
        if (contenedor) {
            contenedor.innerHTML = '<p class="text-xs text-[#665e57]">Inicia sesión para consultar tus reservas registradas.</p>';
        }
        return;
    }
    try {
        const respuesta = await ApiClient.get('/api/reservas/mis-reservas');
        estado.misReservas = respuesta?.datos || [];
        renderizarMisReservas();
        renderizarVistaCuenta();
    } catch (error) {
        if (error?.status === 401) {
            await manejarSesionExpirada();
            return;
        }
        if (contenedor) {
            contenedor.innerHTML = `<div class="p-4 rounded-xl bg-red-50 border border-red-200 text-red-800 text-xs">${UI.escaparHtml(error.message)}</div>`;
        }
    }
}

function renderizarMisReservas() {
    const contenedor = document.getElementById('contenedor-mis-reservas');
    if (!contenedor) return;

    if (estado.misReservas.length === 0) {
        contenedor.innerHTML = `
            <div class="bg-[#fffdf9] rounded-xl border border-[#e5dccf] p-5 text-center text-[#665e57] text-xs">
                No tienes reservas registradas.
            </div>
        `;
        return;
    }

    contenedor.innerHTML = estado.misReservas.map(r => {
        const cancelable = r.estado === 'PENDIENTE' || r.estado === 'CONFIRMADA';
        return `
            <div class="bg-[#fffdf9] rounded-xl border border-[#dfd5c6] p-4 shadow-sm flex flex-wrap items-center justify-between gap-3">
                <div class="space-y-1 text-xs">
                    <div class="flex items-center gap-2">
                        <span class="font-mono font-bold text-[#231f1d]">${UI.escaparHtml(r.codigoReserva)}</span>
                        <span class="px-2 py-0.5 rounded-md text-[11px] font-bold bg-[#fef3c7] text-[#92400e]">${UI.escaparHtml(r.estado)}</span>
                    </div>
                    <p class="text-[#3d352e]">
                        <strong class="text-[#7c1d1d]">Mesa ${UI.escaparHtml(r.mesaNumero)}</strong> (${r.cantidadPersonas} personas) &bull;
                        ${UI.formatearFechaHora(r.fechaHoraReserva)}
                    </p>
                    ${r.observaciones ? `<p class="text-[#665e57] italic">${UI.escaparHtml(r.observaciones)}</p>` : ''}
                </div>
                ${cancelable ? `
                    <button type="button" data-cancelar-reserva="${r.id}" class="px-3.5 py-1.5 rounded-lg border border-red-300 text-red-800 hover:bg-red-50 text-xs font-bold transition">
                        Cancelar Reserva
                    </button>
                ` : ''}
            </div>
        `;
    }).join('');

    contenedor.querySelectorAll('[data-cancelar-reserva]').forEach(btn => {
        btn.addEventListener('click', async () => {
            const id = Number(btn.getAttribute('data-cancelar-reserva'));
            try {
                await ApiClient.patch(`/api/reservas/${id}/estado`, {
                    estado: 'CANCELADA',
                    observaciones: 'Cancelada por el cliente'
                });
                UI.mostrarToast('Reserva cancelada', 'info');
                await cargarMisReservas();
            } catch (error) {
                if (error?.status === 401) {
                    await manejarSesionExpirada();
                    return;
                }
                UI.mostrarToast(error.message, 'error');
            }
        });
    });
}

await inicializarPortalCliente();
