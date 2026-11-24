package com.polleria.support;

import com.polleria.model.Mesa;
import com.polleria.model.Pedido;
import com.polleria.model.Producto;
import com.polleria.model.Reserva;
import com.polleria.repository.MesaRepository;
import com.polleria.repository.PedidoRepository;
import com.polleria.repository.ProductoRepository;
import com.polleria.repository.ReservaRepository;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Function;

/**
 * Auxiliar exclusivo de pruebas unitarias para registrar el orden exacto de adquisición
 * de bloqueos pesimistas ({@code findByIdForUpdate} / {@code findAllByIdInForUpdateOrderByIdAsc})
 * y verificar la jerarquía canónica {@code Mesa -> Reserva -> Pedido -> Productos (ID ascendente)}.
 */
public final class LockRecorder {

    public enum TipoRecurso {
        MESA(1, "M"),
        RESERVA(2, "R"),
        PEDIDO(3, "P"),
        PRODUCTO(4, "X");

        private final int nivelJerarquia;
        private final String prefijo;

        TipoRecurso(int nivelJerarquia, String prefijo) {
            this.nivelJerarquia = nivelJerarquia;
            this.prefijo = prefijo;
        }

        public int nivelJerarquia() {
            return nivelJerarquia;
        }

        public String prefijo() {
            return prefijo;
        }
    }

    public record EventoBloqueo(TipoRecurso tipo, Long id) {
        public EventoBloqueo {
            Objects.requireNonNull(tipo, "tipo no puede ser nulo");
            Objects.requireNonNull(id, "id no puede ser nulo");
        }

        public String etiqueta() {
            return tipo.prefijo() + ":" + id;
        }
    }

    private final List<EventoBloqueo> eventos = new CopyOnWriteArrayList<>();

    public void registrar(TipoRecurso tipo, Long id) {
        eventos.add(new EventoBloqueo(tipo, id));
    }

    public List<EventoBloqueo> eventos() {
        return List.copyOf(eventos);
    }

    public List<String> etiquetas() {
        return eventos.stream()
                .map(EventoBloqueo::etiqueta)
                .toList();
    }

    public void limpiar() {
        eventos.clear();
    }

    public MesaRepository crearProxyMesa(Function<Long, Optional<Mesa>> proveedor) {
        return crearProxySimple(MesaRepository.class, TipoRecurso.MESA, proveedor);
    }

    public ReservaRepository crearProxyReserva(Function<Long, Optional<Reserva>> proveedor) {
        return crearProxySimple(ReservaRepository.class, TipoRecurso.RESERVA, proveedor);
    }

    public PedidoRepository crearProxyPedido(Function<Long, Optional<Pedido>> proveedor) {
        return crearProxySimple(PedidoRepository.class, TipoRecurso.PEDIDO, proveedor);
    }

    public ProductoRepository crearProxyProducto(Map<Long, Producto> catalogoPorId) {
        return (ProductoRepository) Proxy.newProxyInstance(
                ProductoRepository.class.getClassLoader(),
                new Class<?>[]{ProductoRepository.class},
                (proxy, method, args) -> {
                    String nombre = method.getName();
                    if ("equals".equals(nombre)) {
                        return proxy == (args != null && args.length > 0 ? args[0] : null);
                    }
                    if ("hashCode".equals(nombre)) {
                        return System.identityHashCode(proxy);
                    }
                    if ("toString".equals(nombre)) {
                        return "LockRecorderProxy[ProductoRepository@" + System.identityHashCode(proxy) + "]";
                    }
                    if ("findByIdForUpdate".equals(nombre) && args != null && args.length == 1) {
                        Long id = (Long) args[0];
                        registrar(TipoRecurso.PRODUCTO, id);
                        return Optional.ofNullable(catalogoPorId.get(id));
                    }
                    if ("findAllByIdInForUpdateOrderByIdAsc".equals(nombre) && args != null && args.length == 1) {
                        @SuppressWarnings("unchecked")
                        Collection<Long> ids = (Collection<Long>) args[0];
                        for (Long id : ids) {
                            registrar(TipoRecurso.PRODUCTO, id);
                        }
                        return ids.stream()
                                .map(catalogoPorId::get)
                                .filter(Objects::nonNull)
                                .toList();
                    }
                    if (method.isDefault()) {
                        return InvocationHandler.invokeDefault(proxy, method, args);
                    }
                    throw new UnsupportedOperationException("Método no soportado en proxy de prueba: " + method);
                }
        );
    }

    @SuppressWarnings("unchecked")
    private <R, E> R crearProxySimple(
            Class<R> interfaz,
            TipoRecurso tipo,
            Function<Long, Optional<E>> proveedor
    ) {
        return (R) Proxy.newProxyInstance(
                interfaz.getClassLoader(),
                new Class<?>[]{interfaz},
                (proxy, method, args) -> {
                    String nombre = method.getName();
                    if ("equals".equals(nombre)) {
                        return proxy == (args != null && args.length > 0 ? args[0] : null);
                    }
                    if ("hashCode".equals(nombre)) {
                        return System.identityHashCode(proxy);
                    }
                    if ("toString".equals(nombre)) {
                        return "LockRecorderProxy[" + interfaz.getSimpleName() + "@" + System.identityHashCode(proxy) + "]";
                    }
                    if ("findByIdForUpdate".equals(nombre) && args != null && args.length == 1) {
                        Long id = (Long) args[0];
                        registrar(tipo, id);
                        return proveedor.apply(id);
                    }
                    if (method.isDefault()) {
                        return InvocationHandler.invokeDefault(proxy, method, args);
                    }
                    throw new UnsupportedOperationException("Método no soportado en proxy de prueba: " + method);
                }
        );
    }

    /**
     * Verifica que los bloqueos registrados respeten estrictamente el orden global
     * {@code MESA -> RESERVA -> PEDIDO -> PRODUCTO}, sin duplicados del mismo recurso
     * y con IDs estrictamente ascendentes cuando se bloquean múltiples instancias del mismo tipo.
     */
    public void verificarOrdenCanonicoSinDuplicados() {
        List<EventoBloqueo> snapshot = eventos();
        Set<EventoBloqueo> vistos = new HashSet<>();
        EventoBloqueo previo = null;

        for (EventoBloqueo actual : snapshot) {
            if (!vistos.add(actual)) {
                throw new IllegalStateException(
                        "Bloqueo duplicado detectado: " + actual.etiqueta() + " en secuencia " + etiquetas()
                );
            }
            if (previo != null) {
                if (actual.tipo().nivelJerarquia() < previo.tipo().nivelJerarquia()) {
                    throw new IllegalStateException(String.format(
                            "Inversión de jerarquía de bloqueo (%s después de %s) en secuencia %s",
                            actual.etiqueta(), previo.etiqueta(), etiquetas()
                    ));
                }
                if (actual.tipo() == previo.tipo() && actual.id() <= previo.id()) {
                    throw new IllegalStateException(String.format(
                            "Orden no ascendente dentro de %s (%s después de %s) en secuencia %s",
                            actual.tipo(), actual.etiqueta(), previo.etiqueta(), etiquetas()
                    ));
                }
            }
            previo = actual;
        }
    }
}

