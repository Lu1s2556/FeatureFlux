package com.luisrojas.featureflux.model;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * Entidad que representa un Feature Flag (bandera de característica) en el sistema.
 * Incluye campos de clave técnica, nombre amigable, estrategia de rollout y reglas de segmentación.
 */
@Entity
@Table(name = "feature_flag", indexes = {
    @Index(name = "idx_flag_clave", columnList = "clave", unique = true)
})
@Data
@NoArgsConstructor
@AllArgsConstructor
@JsonIgnoreProperties({"hibernateLazyInitializer", "handler"})
public class FeatureFlag {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Identificador técnico único (ej: "prestamo-calculadora-v2"). */
    @Column(nullable = false, unique = true, length = 100)
    private String clave;

    /** Nombre amigable descriptivo (ej: "Calculadora de Préstamos V2"). */
    @Column(nullable = false, length = 150)
    private String nombre;

    /** Descripción detallada de la funcionalidad que controla este flag. */
    @Column(length = 500)
    private String descripcion;

    /** Estado global del flag: true = activo, false = inactivo. */
    @Column(nullable = false)
    private boolean activo;

    /** Estrategia de rollout: "global", "porcentual" o "usuarios". */
    @Column(nullable = false, length = 50)
    private String estrategia;

    /** Porcentaje de rollout para estrategia porcentual. Rango: 0 a 100. */
    @Column(name = "porcentaje_rollout")
    private Integer porcentajeRollout;

    /** Códigos de país separados por comas (ej: "ES,MX,CO"). */
    @Column(name = "regla_pais", length = 250)
    private String reglaPais;

    /** Roles permitidos separados por comas (ej: "ADMIN,BETA_TESTER"). */
    @Column(name = "regla_rol", length = 250)
    private String reglaRol;
}
