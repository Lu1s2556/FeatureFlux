package com.luisrojas.featureflux.model;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * Representa un espacio de trabajo (proyecto web) conectado a FeatureFlux.
 * Puede ser una carpeta local o un repositorio Git (remoto o local).
 */
@Entity
@Table(name = "workspace", indexes = {
    @Index(name = "idx_workspace_nombre", columnList = "nombre")
})
@Data
@NoArgsConstructor
@AllArgsConstructor
public class Workspace {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Nombre amigable del workspace (ej. "Mi Tienda Online"). */
    @Column(nullable = false, length = 150)
    private String nombre;

    /** Tipo de fuente: "LOCAL" o "GIT". */
    @Column(nullable = false, length = 10)
    private String tipo;

    /** Ruta absoluta de la carpeta (LOCAL) o URL del repositorio (GIT). */
    @Column(nullable = false, length = 500)
    private String rutaOrigen;

    /** Rama activa seleccionada (solo GIT). */
    @Column(length = 100)
    private String ramaActiva;

    /** Ruta donde se clonó el repositorio localmente (solo GIT). */
    @Column(length = 500)
    private String rutaClonLocal;

    /** Fecha de creación del workspace. */
    @Column(nullable = false)
    private LocalDateTime fechaCreacion;

    /** Fecha de última sincronización. */
    private LocalDateTime ultimaSincronizacion;

    @PrePersist
    public void prePersist() {
        if (this.fechaCreacion == null) {
            this.fechaCreacion = LocalDateTime.now();
        }
    }
}
