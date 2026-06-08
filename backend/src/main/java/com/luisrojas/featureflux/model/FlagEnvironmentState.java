package com.luisrojas.featureflux.model;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Estado de un Feature Flag dentro de un entorno específico (DEV, QA, PROD).
 * Permite configuraciones independientes por entorno para cada bandera.
 */
@Entity
@Table(name = "flag_environment_state", uniqueConstraints = {
    @UniqueConstraint(columnNames = {"flag_id", "environment"})
})
@Data
@NoArgsConstructor
@AllArgsConstructor
public class FlagEnvironmentState {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "flag_id", nullable = false)
    private FeatureFlag flag;

    /** Entorno al que pertenece este estado: "DEV", "QA" o "PROD". */
    @Column(nullable = false, length = 20)
    private String environment;

    /** Estado del flag en este entorno: true = activo. */
    @Column(nullable = false)
    private boolean activo;

    /** Estrategia de rollout en este entorno. */
    @Column(nullable = false, length = 50)
    private String estrategia;

    @Column(name = "porcentaje_rollout")
    private Integer porcentajeRollout;

    @Column(name = "regla_pais", length = 250)
    private String reglaPais;

    @Column(name = "regla_rol", length = 250)
    private String reglaRol;
}
