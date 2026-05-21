package com.luisrojas.featureflux.model;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Entidad que representa un Feature Flag (bandera de característica) en el sistema.
 */
@Entity
@Table(name = "feature_flag", indexes = {
    @Index(name = "idx_flag_nombre", columnList = "nombre", unique = true)
})
@Data
@NoArgsConstructor
@AllArgsConstructor
public class FeatureFlag {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String nombre;

    @Column(length = 500)
    private String descripcion;

    @Column(nullable = false)
    private boolean activo;

    @Column(name = "porcentaje_rollout")
    private Integer porcentajeRollout; // Rango: 0 a 100

    @Column(name = "regla_pais", length = 250)
    private String reglaPais; // Códigos de país separados por comas (ej. "ES,MX,CO")

    @Column(name = "regla_rol", length = 250)
    private String reglaRol; // Roles permitidos separados por comas (ej. "ADMIN,VIP")
}
