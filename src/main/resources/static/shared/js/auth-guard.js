import { ApiClient } from './api-client.js';

export const CLAVE_CONTEXTO_CLIENTE = 'polleria_contexto_cliente';

/**
 * Guardia de autenticación y utilidades de sesión basadas en el endpoint real /api/auth/me.
 */
export const AuthGuard = {

    async obtenerSesionActiva() {
        try {
            const respuesta = await ApiClient.get('/api/auth/me');
            return respuesta?.datos || null;
        } catch (_) {
            return null;
        }
    },

    async iniciarSesion(email, password) {
        const payload = {
            email: String(email || '').trim(),
            password: String(password || '')
        };
        return ApiClient.post('/api/auth/login', payload);
    },

    async redirigirSegunRol(datosAuth) {
        const ruta = datosAuth?.rutaDestino || '/index.html';
        try {
            const verificacion = await fetch(ruta, { method: 'HEAD', credentials: 'same-origin' });
            if (verificacion.ok) {
                window.location.href = ruta;
                return;
            }
        } catch (_) {
            // Si la vista específica aún no está disponible, redirige al portal principal
        }
        window.location.href = '/index.html';
    },

    limpiarContextoCliente() {
        try {
            window.sessionStorage.removeItem(CLAVE_CONTEXTO_CLIENTE);
        } catch (_) {
            // Ignorar si sessionStorage no está disponible
        }
    },

    async verificarRol(rolesPermitidos = []) {
        const sesion = await this.obtenerSesionActiva();
        if (!sesion) {
            window.location.href = '/login.html';
            return null;
        }
        if (rolesPermitidos.length > 0 && !rolesPermitidos.includes(sesion.rol)) {
            window.location.href = sesion.rutaDestino || '/index.html';
            return null;
        }
        return sesion;
    },

    async cerrarSesion(redireccion = '/login.html') {
        this.limpiarContextoCliente();
        try {
            await ApiClient.post('/api/auth/logout', {});
        } finally {
            window.location.href = redireccion;
        }
    },

    etiquetaRol(rol) {
        const mapa = {
            ADMIN: 'Administrador',
            MOZO: 'Mozo de Salón',
            CAJERO: 'Cajero de Salón',
            COCINERO: 'Cocinero / Horno',
            REPARTIDOR: 'Repartidor Delivery',
            CLIENTE: 'Cliente'
        };
        return mapa[rol] || rol;
    }
};

