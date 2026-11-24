/**
 * Cliente HTTP centralizado para consumir la API REST de Pollería Integral.
 * Gestiona automáticamente cookies de sesión HTTP (JSESSIONID) y protección CSRF (XSRF-TOKEN).
 */
export const ApiClient = {

    leerCookie(nombre) {
        const valor = `; ${document.cookie}`;
        const partes = valor.split(`; ${nombre}=`);
        if (partes.length === 2) {
            return decodeURIComponent(partes.pop().split(';').shift());
        }
        return null;
    },

    async asegurarTokenCsrf() {
        let token = this.leerCookie('XSRF-TOKEN');
        if (!token) {
            try {
                const resp = await fetch('/api/auth/csrf', {
                    method: 'GET',
                    credentials: 'same-origin',
                    headers: { 'Accept': 'application/json' }
                });
                if (resp.ok) {
                    const body = await resp.json();
                    token = this.leerCookie('XSRF-TOKEN') || (body?.datos?.token ?? null);
                }
            } catch (_) {
                // Si el servidor no responde aún, se propagará en la petición principal
            }
        }
        return token;
    },

    async request(url, options = {}) {
        const metodo = (options.method || 'GET').toUpperCase();
        const esMutacion = ['POST', 'PUT', 'PATCH', 'DELETE'].includes(metodo);

        const headers = {
            'Accept': 'application/json',
            ...(options.headers || {})
        };

        if (options.body && !(options.body instanceof FormData) && !headers['Content-Type']) {
            headers['Content-Type'] = 'application/json';
        }

        if (esMutacion) {
            const csrfToken = await this.asegurarTokenCsrf();
            if (csrfToken) {
                headers['X-XSRF-TOKEN'] = csrfToken;
            }
        }

        const config = {
            ...options,
            method: metodo,
            credentials: 'same-origin',
            headers
        };

        if (config.body && typeof config.body === 'object' && !(config.body instanceof FormData)) {
            config.body = JSON.stringify(config.body);
        }

        let response;
        try {
            response = await fetch(url, config);
        } catch (networkError) {
            const error = new Error('No se pudo conectar con el servidor. Verifique que la aplicación Spring Boot esté en ejecución.');
            error.status = 0;
            error.causaRed = true;
            throw error;
        }

        let payload = null;
        const contentType = response.headers.get('content-type') || '';
        if (contentType.includes('application/json')) {
            try {
                payload = await response.json();
            } catch (_) {
                payload = null;
            }
        }

        if (!response.ok) {
            const mensajePorDefecto = response.status >= 500
                ? 'El servidor o la base de datos no están disponibles en este momento.'
                : `Error HTTP ${response.status}`;
            const error = new Error(payload?.mensaje || mensajePorDefecto);
            error.status = response.status;
            error.erroresValidacion = payload?.erroresValidacion || null;
            error.payload = payload;
            throw error;
        }

        return payload;
    },

    get(url) {
        return this.request(url, { method: 'GET' });
    },

    post(url, body) {
        return this.request(url, { method: 'POST', body });
    },

    put(url, body) {
        return this.request(url, { method: 'PUT', body });
    },

    patch(url, body) {
        return this.request(url, { method: 'PATCH', body });
    },

    delete(url) {
        return this.request(url, { method: 'DELETE' });
    }
};

