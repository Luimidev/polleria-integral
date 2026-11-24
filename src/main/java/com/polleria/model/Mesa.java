package com.polleria.model;

import com.polleria.enums.EstadoMesa;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.util.Objects;

@Entity
@Table(
        name = "mesas",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_mesas_numero", columnNames = "numero")
        },
        indexes = {
                @Index(name = "idx_mesas_estado", columnList = "estado")
        }
)
public class Mesa {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "numero", nullable = false, length = 15)
    private String numero;

    @Column(name = "capacidad", nullable = false)
    private Integer capacidad;

    @Column(name = "ubicacion", nullable = false, length = 50)
    private String ubicacion = "PRIMER_PISO";

    @Enumerated(EnumType.STRING)
    @Column(name = "estado", nullable = false, length = 25)
    private EstadoMesa estado = EstadoMesa.DISPONIBLE;

    @Column(name = "activa", nullable = false)
    private Boolean activa = true;

    public Mesa() {
    }

    @PrePersist
    public void prePersist() {
        if (this.ubicacion == null) {
            this.ubicacion = "PRIMER_PISO";
        }
        if (this.estado == null) {
            this.estado = EstadoMesa.DISPONIBLE;
        }
        if (this.activa == null) {
            this.activa = true;
        }
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getNumero() {
        return numero;
    }

    public void setNumero(String numero) {
        this.numero = numero;
    }

    public Integer getCapacidad() {
        return capacidad;
    }

    public void setCapacidad(Integer capacidad) {
        this.capacidad = capacidad;
    }

    public String getUbicacion() {
        return ubicacion;
    }

    public void setUbicacion(String ubicacion) {
        this.ubicacion = ubicacion;
    }

    public EstadoMesa getEstado() {
        return estado;
    }

    public void setEstado(EstadoMesa estado) {
        this.estado = estado;
    }

    public Boolean getActiva() {
        return activa;
    }

    public void setActiva(Boolean activa) {
        this.activa = activa;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Mesa mesa)) return false;
        return id != null && Objects.equals(id, mesa.id);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }
}

