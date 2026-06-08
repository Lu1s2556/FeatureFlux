package com.luisrojas.featureflux.repository;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.luisrojas.featureflux.model.FlagMetrics;

/**
 * Repositorio JPA para métricas de evaluación de Feature Flags.
 */
public interface FlagMetricsRepository extends JpaRepository<FlagMetrics, Long> {

    /** Obtiene métricas de un flag en un rango de fechas. */
    List<FlagMetrics> findByFlagClaveAndFechaHoraBetweenOrderByFechaHoraAsc(
            String flagClave, LocalDateTime desde, LocalDateTime hasta);

    /** Obtiene todas las métricas en un rango de fechas. */
    List<FlagMetrics> findByFechaHoraBetweenOrderByFechaHoraAsc(
            LocalDateTime desde, LocalDateTime hasta);

    /** Suma total de evaluaciones y activaciones por flag en un rango de tiempo. */
    @Query("SELECT m.flagClave, SUM(m.evaluaciones), SUM(m.activaciones) " +
           "FROM FlagMetrics m WHERE m.fechaHora >= :desde " +
           "GROUP BY m.flagClave ORDER BY SUM(m.evaluaciones) DESC")
    List<Object[]> obtenerResumenPorFlag(@Param("desde") LocalDateTime desde);
}
