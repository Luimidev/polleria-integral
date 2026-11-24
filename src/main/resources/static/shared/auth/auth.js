import { ApiClient } from '../js/api-client.js';
import { AuthGuard } from '../js/auth-guard.js';

const byId = id => document.getElementById(id);
const forms = { login: byId('form-login'), registro: byId('form-registro') };
const alert = byId('alerta-formulario');
const status = byId('auth-status');
let busy = false;
let authenticated = null;

function message(text, success = false) {
    alert.textContent = text;
    alert.className = `auth-alert ${success ? 'success' : 'error'}`;
    alert.hidden = !text;
}

function fieldError(input, text = '') {
    const error = byId(`${input.id}-error`);
    input.setCustomValidity(text);
    input.setAttribute('aria-invalid', String(Boolean(text)));
    error.textContent = text;
    error.hidden = !text;
}

Object.values(forms).forEach(form => {
    form.querySelectorAll('input').forEach(input => {
        const error = document.createElement('span');
        error.id = `${input.id}-error`;
        error.className = 'field-error';
        error.hidden = true;
        input.closest('.auth-field').append(error);
        input.setAttribute('aria-describedby', `${input.getAttribute('aria-describedby') || ''} ${error.id}`.trim());
        input.addEventListener('input', () => fieldError(input));
    });
});

function passwordRules(value) {
    return {
        length: value.length >= 8 && value.length <= 100,
        upper: /\p{Lu}/u.test(value),
        lower: /\p{Ll}/u.test(value),
        number: /\p{Nd}/u.test(value),
        symbol: /[\p{P}\p{S}]/u.test(value)
    };
}

function updatePassword() {
    const password = byId('reg-password').value;
    const confirm = byId('reg-password-confirm').value;
    const rules = passwordRules(password);
    document.querySelectorAll('[data-rule]').forEach(item => {
        const passed = rules[item.dataset.rule];
        item.classList.toggle('passed', passed);
        item.querySelector('span').textContent = passed ? '✓' : '○';
    });
    const match = byId('password-match');
    match.textContent = confirm ? (password === confirm ? 'Las contraseñas coinciden.' : 'Las contraseñas no coinciden.') : '';
    match.className = `auth-help ${confirm ? (password === confirm ? 'match' : 'mismatch') : ''}`;
}
byId('reg-password').addEventListener('input', updatePassword);
byId('reg-password-confirm').addEventListener('input', updatePassword);

document.querySelectorAll('[data-toggle-password]').forEach(button => {
    const originalLabel = button.getAttribute('aria-label');
    button.addEventListener('click', () => {
        const input = byId(button.dataset.togglePassword);
        const visible = input.type === 'password';
        input.type = visible ? 'text' : 'password';
        button.textContent = visible ? 'Ocultar' : 'Mostrar';
        button.setAttribute('aria-pressed', String(visible));
        button.setAttribute('aria-label', visible ? originalLabel.replace('Mostrar', 'Ocultar') : originalLabel);
    });
});

function setMode(mode, updateUrl = false) {
    if (busy) return;
    mode = mode === 'registro' ? 'registro' : 'login';
    Object.keys(forms).forEach(key => {
        byId(`${key}-panel`).hidden = key !== mode;
        const tab = byId(`tab-btn-${key}`);
        tab.classList.toggle('active', key === mode);
        tab.setAttribute('aria-selected', String(key === mode));
        tab.tabIndex = key === mode ? 0 : -1;
    });
    message('');
    if (updateUrl) {
        const url = new URL(location.href);
        url.searchParams.set('modo', mode);
        url.hash = '';
        history.replaceState(null, '', url);
    }
}
Object.keys(forms).forEach(mode => byId(`tab-btn-${mode}`).addEventListener('click', () => setMode(mode, true)));
document.querySelectorAll('[data-mode]').forEach(button => button.addEventListener('click', () => setMode(button.dataset.mode, true)));
document.querySelectorAll('[role="tab"]').forEach(tab => tab.addEventListener('keydown', event => {
    if (busy || !['ArrowLeft', 'ArrowRight', 'Home', 'End'].includes(event.key)) return;
    event.preventDefault();
    const mode = event.key === 'Home' ? 'login' : event.key === 'End' ? 'registro' : (tab.id.endsWith('login') ? 'registro' : 'login');
    setMode(mode, true);
    byId(`tab-btn-${mode}`).focus();
}));
function readMode() {
    setMode(location.hash === '#registro' || new URLSearchParams(location.search).get('modo') === 'registro' ? 'registro' : 'login');
}
window.addEventListener('hashchange', readMode);
window.addEventListener('popstate', readMode);
readMode();

function lock(value, mode) {
    busy = value;
    document.querySelectorAll('form input, form button, [role="tab"], [data-mode]').forEach(element => { element.disabled = value; });
    Object.entries(forms).forEach(([key, form]) => {
        form.setAttribute('aria-busy', String(value && key === mode));
        byId(`btn-submit-${key}`).textContent = value && key === mode ? (key === 'login' ? 'Verificando…' : 'Creando cuenta…') : (key === 'login' ? 'Iniciar sesión' : 'Crear mi cuenta');
    });
    status.textContent = value ? 'Procesando tu solicitud. Espera un momento.' : '';
}

function validate(mode) {
    let first = null;
    forms[mode].querySelectorAll('input').forEach(input => {
        fieldError(input);
        const value = input.type === 'password' || input.name.startsWith('password') ? input.value : input.value.trim();
        if (input.type === 'email') input.value = value;
        let error = '';
        if (input.required && !value.trim()) error = 'Completa este campo.';
        else if (input.type === 'email' && input.validity.typeMismatch) error = 'Ingresa un correo electrónico válido.';
        else if (input.id === 'reg-email' && !/^[^@\s]+@(gmail\.com|hotmail\.com)$/i.test(value)) error = 'Solo se permiten correos @gmail.com o @hotmail.com.';
        else if (value.length > input.maxLength && input.maxLength > 0) error = `Usa como máximo ${input.maxLength} caracteres.`;
        else if (input.id === 'reg-telefono' && !/^[0-9+\-\s]{7,20}$/.test(value)) error = 'Ingresa un teléfono de 7 a 20 caracteres (números, espacios, + o -).';
        else if (input.id === 'reg-dni' && value && value.length < 8) error = 'El documento debe tener entre 8 y 15 caracteres.';
        else if (input.id === 'reg-password' && !Object.values(passwordRules(value)).every(Boolean)) error = 'Usa de 8 a 100 caracteres con mayúscula, minúscula, número y símbolo.';
        else if (input.id === 'reg-password-confirm' && value !== byId('reg-password').value) error = 'Las contraseñas no coinciden.';
        if (error) { fieldError(input, error); first ||= input; }
    });
    if (first) { message('Revisa los campos indicados antes de continuar.'); first.focus(); }
    return !first;
}

const csrfReady = ApiClient.get('/api/auth/csrf').catch(() => {
    message('No se pudo preparar la conexión segura. Al enviar volveremos a intentarlo.');
});

async function redirect() {
    try {
        status.textContent = 'Acceso confirmado. Abriendo tu espacio…';
        await AuthGuard.redirigirSegunRol(authenticated);
    } catch (_) {
        message('El acceso fue confirmado, pero no se pudo abrir tu espacio. Pulsa «Continuar a mi espacio».');
        byId('continue-auth').hidden = false;
    }
}
byId('continue-auth').addEventListener('click', redirect);

Object.entries(forms).forEach(([mode, form]) => form.addEventListener('submit', async event => {
    event.preventDefault();
    if (busy || authenticated) return;
    message('');
    if (!validate(mode)) return;
    lock(true, mode);
    try {
        await csrfReady;
        let response;
        if (mode === 'login') {
            response = await AuthGuard.iniciarSesion(byId('login-email').value.trim(), byId('login-password').value);
        } else {
            const value = field => byId(`reg-${field}`).value.trim();
            response = await ApiClient.post('/api/auth/registro-cliente', {
                nombres: value('nombres'), apellidos: value('apellidos'), email: value('email'),
                telefono: value('telefono'), dni: value('dni') || null, direccion: value('direccion') || null,
                password: byId('reg-password').value
            });
        }
        if (!response?.datos) throw new Error('El servidor no confirmó el acceso. Intenta iniciar sesión antes de repetir el registro.');
        authenticated = response.datos;
        form.querySelectorAll('input[name^="password"]').forEach(input => { input.value = ''; });
        if (mode === 'registro') updatePassword();
        await redirect();
    } catch (error) {
        let text = error.message || 'No se pudo completar la solicitud. Vuelve a intentarlo.';
        if (mode === 'registro' && (error.status === 0 || error.status >= 500)) text += ' No pudimos confirmar si se creó la cuenta. Intenta iniciar sesión antes de repetir el registro.';
        if (error.erroresValidacion && typeof error.erroresValidacion === 'object') {
            Object.entries(error.erroresValidacion).forEach(([name, detail]) => {
                const input = Array.from(form.querySelectorAll('input')).find(field => field.name === name);
                if (input) fieldError(input, String(detail));
            });
        }
        message(text);
        alert.focus();
    } finally {
        if (!authenticated) lock(false, mode);
    }
}));
lock(false);
