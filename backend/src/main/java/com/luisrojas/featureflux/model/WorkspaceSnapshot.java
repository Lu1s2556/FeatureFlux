package com.luisrojas.featureflux.model;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * Instantánea (snapshot) con nombre de un workspace en un momento dado.
 * Internamente corresponde a un commit Git en el repositorio oculto de versionamiento.
 */
@Entity
@Table(name = "workspace_snapshot", indexes = {
    @Index(name = "idx_snapshot_workspace", columnList = "workspace_id"),
    @Index(name = "idx_snapshot_fecha", columnList = "fecha")
})
@Data
@NoArgsConstructor
@AllArgsConstructor
public class WorkspaceSnapshot {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "workspace_id", nullable = false)
    private Workspace workspace;

    /** Nombre de la versión asignado por el usuario (ej. "v1.0-estable"). */
    @Column(nullable = false, length = 150)
    private String nombre;

    /** Descripción opcional del snapshot. */
    @Column(length = 500)
    private String descripcion;

    /** Hash del commit Git interno que representa este snapshot. */
    @Column(length = 60)
    private String commitHash;

    /** Fecha de creación del snapshot. */
    @Column(nullable = false)
    private LocalDateTime fecha;

    @PrePersist
    public void prePersist() {
        if (this.fecha == null) {
            this.fecha = LocalDateTime.now();
        }
    }
}
