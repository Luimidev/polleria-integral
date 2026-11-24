package com.polleria.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.polleria.enums.EstadoEntrega;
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
import jakarta.persistence.OneToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.OffsetDateTime;
import java.util.Objects;

@Entity
@Table(
        name = "entregas",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_entregas_pedido", columnNames = "pedido_id")
        },
        indexes = {
                @Index(name = "idx_entregas_repartidor_estado", columnList = "repartidor_id, estado_entrega")
        }
)
public class Entrega {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @JsonIgnore
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "pedido_id", nullable = false, foreignKey = @ForeignKey(name = "fk_entregas_pedido"))
    private Pedido pedido;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "repartidor_id", foreignKey = @ForeignKey(name = "fk_entregas_repartidor"))
    private Usuario repartidor;

    @Column(name = "direccion_entrega", nullable = false, length = 250)
    private String direccionEntrega;

    @Column(name = "referencia_direccion", length = 250)
    private String referenciaDireccion;

    @Column(name = "telefono_destinatario", nullable = false, length = 20)
    private String telefonoDestinatario;

    @Enumerated(EnumType.STRING)
    @Column(name = "estado_entrega", nullable = false, length = 25)
    private EstadoEntrega estadoEntrega = EstadoEntrega.PENDIENTE_ASIGNACION;

    @Column(name = "hora_asignacion")
    private OffsetDateTime horaAsignacion;

    @Column(name = "hora_salida")
    private OffsetDateTime horaSalida;

    @Column(name = "hora_entrega_real")
    private OffsetDateTime horaEntregaReal;

    @Column(name = "observaciones_entrega", length = 300)
    private String observacionesEntrega;

    public Entrega() {
    }

    @PrePersist
    public void prePersist() {
        if (this.estadoEntrega == null) {
            this.estadoEntrega = EstadoEntrega.PENDIENTE_ASIGNACION;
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

    public Usuario getRepartidor() {
        return repartidor;
    }

    public void setRepartidor(Usuario repartidor) {
        this.repartidor = repartidor;
    }

    public String getDireccionEntrega() {
        return direccionEntrega;
    }

    public void setDireccionEntrega(String direccionEntrega) {
        this.direccionEntrega = direccionEntrega;
    }

    public String getReferenciaDireccion() {
        return referenciaDireccion;
    }

    public void setReferenciaDireccion(String referenciaDireccion) {
        this.referenciaDireccion = referenciaDireccion;
    }

    public String getTelefonoDestinatario() {
        return telefonoDestinatario;
    }

    public void setTelefonoDestinatario(String telefonoDestinatario) {
        this.telefonoDestinatario = telefonoDestinatario;
    }

    public EstadoEntrega getEstadoEntrega() {
        return estadoEntrega;
    }

    public void setEstadoEntrega(EstadoEntrega estadoEntrega) {
        this.estadoEntrega = estadoEntrega;
    }

    public OffsetDateTime getHoraAsignacion() {
        return horaAsignacion;
    }

    public void setHoraAsignacion(OffsetDateTime horaAsignacion) {
        this.horaAsignacion = horaAsignacion;
    }

    public OffsetDateTime getHoraSalida() {
        return horaSalida;
    }

    public void setHoraSalida(OffsetDateTime horaSalida) {
        this.horaSalida = horaSalida;
    }

    public OffsetDateTime getHoraEntregaReal() {
        return horaEntregaReal;
    }

    public void setHoraEntregaReal(OffsetDateTime horaEntregaReal) {
        this.horaEntregaReal = horaEntregaReal;
    }

    public String getObservacionesEntrega() {
        return observacionesEntrega;
    }

    public void setObservacionesEntrega(String observacionesEntrega) {
        this.observacionesEntrega = observacionesEntrega;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Entrega entrega)) return false;
        return id != null && Objects.equals(id, entrega.id);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }
}

