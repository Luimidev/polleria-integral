package com.polleria.mapper;

import com.polleria.dto.response.MesaResponse;
import com.polleria.dto.response.ReservaResponse;
import com.polleria.model.Mesa;
import com.polleria.model.Reserva;
import com.polleria.model.Usuario;
import org.springframework.stereotype.Component;

@Component
public class MesaReservaMapper {

    public MesaResponse toMesaResponse(Mesa mesa) {
        if (mesa == null) {
            return null;
        }
        return new MesaResponse(
                mesa.getId(),
                mesa.getNumero(),
                mesa.getCapacidad(),
                mesa.getUbicacion(),
                mesa.getEstado(),
                mesa.getActiva()
        );
    }

    public ReservaResponse toReservaResponse(Reserva reserva) {
        if (reserva == null) {
            return null;
        }
        Usuario cliente = reserva.getCliente();
        Mesa mesa = reserva.getMesa();

        String nombreCliente = cliente != null
                ? (cliente.getNombres() + " " + cliente.getApellidos()).trim()
                : null;

        return new ReservaResponse(
                reserva.getId(),
                reserva.getCodigoReserva(),
                cliente != null ? cliente.getId() : null,
                nombreCliente,
                cliente != null ? cliente.getTelefono() : null,
                mesa != null ? mesa.getId() : null,
                mesa != null ? mesa.getNumero() : null,
                mesa != null ? mesa.getCapacidad() : null,
                mesa != null ? mesa.getUbicacion() : null,
                reserva.getFechaHoraReserva(),
                reserva.getDuracionEstimadaMin(),
                reserva.getCantidadPersonas(),
                reserva.getEstado(),
                reserva.getObservaciones(),
                reserva.getCreadoEn(),
                reserva.getActualizadoEn()
        );
    }
}

