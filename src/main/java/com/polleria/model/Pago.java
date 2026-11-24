package com.polleria.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.polleria.enums.EstadoPago;
import com.polleria.enums.MetodoPago;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(
        name = "pagos",
        indexes = {
                @Index(name = "idx_pagos_pedido_estado", columnList = "pedido_id, estado"),
                @Index(name = "idx_pagos_fecha", columnList = "fecha_pago")
        }
)
public class Pago {

    // Nulos en pagos anteriores y de otros canales; una operacion SALON puede tener varias lineas.
    @Column(name = "operacion_id")
    private UUID operacionId;

    @Column(name = "huella_solicitud", length = 64)
    private String huellaSolicitud;

    public UUID getOperacionId() { return operacionId; }
    public void setOperacionId(UUID operacionId) { this.operacionId = operacionId; }
    public String getHuellaSolicitud() { return huellaSolicitud; }
    public void setHuellaSolicitud(String huellaSolicitud) { this.huellaSolicitud = huellaSolicitud; }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "pedido_id", nullable = false, foreignKey = @ForeignKey(name = "fk_pagos_pedido"))
    private Pedido pedido;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "cajero_usuario_id", foreignKey = @ForeignKey(name = "fk_pagos_cajero"))
    private Usuario cajeroUsuario;

    @Enumerated(EnumType.STRING)
    @Column(name = "metodo_pago", nullable = false, length = 25)
    private MetodoPago metodoPago;

    @Enumerated(EnumType.STRING)
    @Column(name = "estado", nullable = false, length = 25)
    private EstadoPago estado = EstadoPago.PENDIENTE;

    @Column(name = "monto", nullable = false, precision = 10, scale = 2)
    private BigDecimal monto;

    @Column(name = "monto_recibido", precision = 10, scale = 2)
    private BigDecimal montoRecibido;

    @Column(name = "vuelto", nullable = false, precision = 10, scale = 2)
    private BigDecimal vuelto = BigDecimal.ZERO;

    @Column(name = "referencia_transaccion", length = 80)
    private String referenciaTransaccion;

    @Column(name = "fecha_pago", nullable = false)
    private OffsetDateTime fechaPago;

    public Pago() {
    }

    @PrePersist
    public void prePersist() {
        if (this.fechaPago == null) {
            this.fechaPago = OffsetDateTime.now();
        }
        if (this.estado == null) {
            this.estado = EstadoPago.PENDIENTE;
        }
        if (this.vuelto == null) {
            this.vuelto = BigDecimal.ZERO;
        }
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Pedido getPedido() {
        return pedido;
    }

    public void setPedido(Pedido pedido) {
        this.pedido = pedido;
    }

    public Usuario getCajeroUsuario() {
        return cajeroUsuario;
    }

    public void setCajeroUsuario(Usuario cajeroUsuario) {
        this.cajeroUsuario = cajeroUsuario;
    }

    public MetodoPago getMetodoPago() {
        return metodoPago;
    }

    public void setMetodoPago(MetodoPago metodoPago) {
        this.metodoPago = metodoPago;
    }

    public EstadoPago getEstado() {
        return estado;
    }

    public void setEstado(EstadoPago estado) {
        this.estado = estado;
    }

    public BigDecimal getMonto() {
        return monto;
    }

    public void setMonto(BigDecimal monto) {
        this.monto = monto;
    }

    public BigDecimal getMontoRecibido() {
        return montoRecibido;
    }

    public void setMontoRecibido(BigDecimal montoRecibido) {
        this.montoRecibido = montoRecibido;
    }

    public BigDecimal getVuelto() {
        return vuelto;
    }

    public void setVuelto(BigDecimal vuelto) {
        this.vuelto = vuelto;
    }

    public String getReferenciaTransaccion() {
        return referenciaTransaccion;
    }

    public void setReferenciaTransaccion(String referenciaTransaccion) {
        this.referenciaTransaccion = referenciaTransaccion;
    }

    public OffsetDateTime getFechaPago() {
        return fechaPago;
    }

    public void setFechaPago(OffsetDateTime fechaPago) {
        this.fechaPago = fechaPago;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Pago pago)) return false;
        return id != null && Objects.equals(id, pago.id);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }
}

