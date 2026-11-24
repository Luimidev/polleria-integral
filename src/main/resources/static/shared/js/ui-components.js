/**
 * Componentes de interfaz de usuario reutilizables y formateadores para Pollería Integral.
 */
export const UI = {

    formatearMoneda(valor) {
        const numero = Number(valor ?? 0);
        return new Intl.NumberFormat('es-PE', {
            style: 'currency',
            currency: 'PEN',
            minimumFractionDigits: 2
        }).format(Number.isNaN(numero) ? 0 : numero);
    },

    formatearFecha(fechaIso) {
        if (!fechaIso) return '—';
        const fecha = new Date(fechaIso);
        if (Number.isNaN(fecha.getTime())) return fechaIso;
        return fecha.toLocaleDateString('es-PE', {
            year: 'numeric',
            month: 'short',
            day: '2-digit'
        });
    },

    formatearFechaHora(fechaIso) {
        if (!fechaIso) return '—';
        const fecha = new Date(fechaIso);
        if (Number.isNaN(fecha.getTime())) return fechaIso;
        return fecha.toLocaleString('es-PE', {
            year: 'numeric',
            month: 'short',
            day: '2-digit',
            hour: '2-digit',
            minute: '2-digit'
        });
    },

    escaparHtml(texto) {
        if (texto === null || texto === undefined) return '';
        const div = document.createElement('div');
        div.textContent = String(texto);
        return div.innerHTML;
    },

    mostrarToast(mensaje, tipo = 'info') {
        let contenedor = document.getElementById('toast-container');
        if (!contenedor) {
            contenedor = document.createElement('div');
            contenedor.id = 'toast-container';
            contenedor.className = 'fixed top-5 right-5 z-50 flex flex-col gap-3 max-w-sm w-full pointer-events-none';
            document.body.appendChild(contenedor);
        }

        const estilosPorTipo = {
            exito: 'bg-[#fdfbf7] text-stone-900 border-emerald-700 ring-1 ring-stone-200',
            error: 'bg-[#fdfbf7] text-red-950 border-[#8b1e1e] ring-1 ring-red-200',
            advertencia: 'bg-[#fdfbf7] text-amber-950 border-amber-700 ring-1 ring-amber-200',
            info: 'bg-[#fdfbf7] text-stone-900 border-[#7c1d1d] ring-1 ring-stone-200'
        };

        const indicadorPorTipo = {
            exito: 'bg-emerald-700',
            error: 'bg-[#8b1e1e]',
            advertencia: 'bg-amber-600',
            info: 'bg-[#7c1d1d]'
        };

        const toast = document.createElement('div');
        toast.className = `toast-enter pointer-events-auto border-l-4 px-4 py-3.5 rounded-lg shadow-lg flex items-start justify-between gap-3 text-sm font-medium ${estilosPorTipo[tipo] || estilosPorTipo.info}`;
        toast.innerHTML = `
            <div class="flex items-start gap-2.5">
                <span class="w-2 h-2 rounded-full mt-1.5 shrink-0 ${indicadorPorTipo[tipo] || indicadorPorTipo.info}"></span>
                <span class="leading-snug">${this.escaparHtml(mensaje)}</span>
            </div>
            <button type="button" aria-label="Cerrar notificación" class="text-stone-400 hover:text-stone-800 font-bold text-base leading-none px-1">&times;</button>
        `;

        toast.querySelector('button').addEventListener('click', () => toast.remove());
        contenedor.appendChild(toast);

        setTimeout(() => {
            if (toast.parentNode) {
                toast.remove();
            }
        }, 4500);
    }
};

