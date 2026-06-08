package com.luisrojas.featureflux.model;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * Registro de auditoría que captura quién, cuándo y qué cambió en un Feature Flag.
 */
@Entity
@Table(name = "audit_log", indexes = {
    @Index(name = "idx_audit_flag_clave", columnList = "flag_clave"),
    @Index(name = "idx_audit_fecha", columnList = "fecha")
})
@Data
@NoArgsConstructor
@AllArgsConstructor
public class AuditLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Clave técnica del flag afectado. */
    @Column(name = "flag_clave", nullable = false, length = 100)
    private String flagClave;

    /** Tipo de acción: CREAR, ACTUALIZAR, ELIMINAR, TOGGLE. */
    @Column(nullable = false, length = 30)
    private String accion;

    /** Descripción del cambio realizado. */
    @Column(length = 500)
    private String detalle;

    /** Marca de tiempo del evento. */
    @Column(nullable = false)
    private LocalDateTime fecha;

    /** Entorno donde se realizó el cambio (opcional). */
    @Column(length = 20)
    private String entorno;

    @PrePersist
    public void prePersist() {
        if (this.fecha == null) {
            this.fecha = LocalDateTime.now();
        }
    }
}
