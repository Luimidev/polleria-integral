package com.polleria.model;

import com.polleria.enums.EstadoAtencion;
import jakarta.persistence.*;
import java.time.OffsetDateTime;

@Entity
@Table(name = "atenciones_mesa")
public class AtencionMesa {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "mesa_id", nullable = false)
    private Mesa mesa;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "mozo_id", nullable = false)
    private Usuario mozo;
    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reserva_id", unique = true)
    private Reserva reserva;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 25)
    private EstadoAtencion estado = EstadoAtencion.ABIERTA;
    @Column(name = "abierta_en", nullable = false, updatable = false)
    private OffsetDateTime abiertaEn;
    @Column(name = "cuenta_solicitada_en")
    private OffsetDateTime cuentaSolicitadaEn;
    @Column(name = "reabierta_en")
    private OffsetDateTime reabiertaEn;
    @Column(name = "motivo_reapertura", length = 250)
    private String motivoReapertura;
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "reabierta_por_id")
    private Usuario reabiertaPor;
    @Column(name = "finalizada_en")
    private OffsetDateTime finalizadaEn;
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "finalizada_por_id")
    private Usuario finalizadaPor;
    @Version private Long version;
    @PrePersist void inicializar() { if (abiertaEn == null) abiertaEn = OffsetDateTime.now(); }
    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Mesa getMesa() { return mesa; }
    public void setMesa(Mesa mesa) { this.mesa = mesa; }
    public Usuario getMozo() { return mozo; }
    public void setMozo(Usuario mozo) { this.mozo = mozo; }
    public Reserva getReserva() { return reserva; }
    public void setReserva(Reserva reserva) { this.reserva = reserva; }
    public EstadoAtencion getEstado() { return estado; }
    public void setEstado(EstadoAtencion estado) { this.estado = estado; }
    public OffsetDateTime getAbiertaEn() { return abiertaEn; }
    public OffsetDateTime getCuentaSolicitadaEn() { return cuentaSolicitadaEn; }
    public void setCuentaSolicitadaEn(OffsetDateTime fecha) { cuentaSolicitadaEn = fecha; }
    public OffsetDateTime getReabiertaEn() { return reabiertaEn; }
    public void setReabiertaEn(OffsetDateTime fecha) { reabiertaEn = fecha; }
    public String getMotivoReapertura() { return motivoReapertura; }
    public void setMotivoReapertura(String motivo) { motivoReapertura = motivo; }
    public void setReabiertaPor(Usuario usuario) { reabiertaPor = usuario; }
    public OffsetDateTime getFinalizadaEn() { return finalizadaEn; }
    public void setFinalizadaEn(OffsetDateTime fecha) { finalizadaEn = fecha; }
    public void setFinalizadaPor(Usuario usuario) { finalizadaPor = usuario; }
}