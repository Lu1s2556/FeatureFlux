package com.luisrojas.featureflux.model;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * Entidad que almacena métricas agregadas de evaluaciones de Feature Flags.
 * Se puebla periódicamente desde el buffer en memoria.
 */
@Entity
@Table(name = "flag_metrics", indexes = {
    @Index(name = "idx_metrics_clave", columnList = "flag_clave"),
    @Index(name = "idx_metrics_fecha", columnList = "fecha_hora")
})
@Data
@NoArgsConstructor
@AllArgsConstructor
public class FlagMetrics {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Clave técnica del flag evaluado. */
    @Column(name = "flag_clave", nullable = false, length = 100)
    private String flagClave;

    /** Entorno en el que ocurrieron las evaluaciones. */
    @Column(nullable = false, length = 10)
    private String entorno;

    /** Marca de tiempo del volcado de métricas. */
    @Column(name = "fecha_hora", nullable = false)
    private LocalDateTime fechaHora;

    /** Número total de evaluaciones en este periodo. */
    @Column(nullable = false)
    private long evaluaciones;

    /** Número de evaluaciones que resultaron activas. */
    @Column(nullable = false)
    private long activaciones;
}
