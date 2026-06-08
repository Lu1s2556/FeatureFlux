package com.luisrojas.featureflux.service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import com.luisrojas.featureflux.model.FlagMetrics;
import com.luisrojas.featureflux.repository.FlagMetricsRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Servicio de telemetría que acumula evaluaciones de flags en un buffer concurrente
 * en memoria y los vuelca periódicamente a la base de datos.
 *
 * El intervalo de volcado es parametrizable:
 * - Demo local (8GB RAM): 10 segundos para visualización reactiva.
 * - Producción: 60 segundos para preservar recursos.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class FeatureMetricsService {

    private final FlagMetricsRepository metricsRepository;

    /** Buffer de evaluaciones: clave = "flagClave|entorno", valor = contador. */
    private final ConcurrentHashMap<String, AtomicLong> bufferEvaluaciones = new ConcurrentHashMap<>();

    /** Buffer de activaciones: clave = "flagClave|entorno", valor = contador. */
    private final ConcurrentHashMap<String, AtomicLong> bufferActivaciones = new ConcurrentHashMap<>();

    /**
     * Registra una evaluación de flag en el buffer en memoria.
     *
     * @param flagClave Clave del flag evaluado.
     * @param entorno   Entorno de la evaluación (DEV, QA, PROD).
     * @param activo    true si la evaluación resultó activa.
     */
    public void registrarEvaluacion(String flagClave, String entorno, boolean activo) {
        String key = flagClave + "|" + entorno;
        bufferEvaluaciones.computeIfAbsent(key, k -> new AtomicLong(0)).incrementAndGet();
        if (activo) {
            bufferActivaciones.computeIfAbsent(key, k -> new AtomicLong(0)).incrementAndGet();
        }
    }

    /**
     * Volcado programado del buffer a la base de datos.
     * El intervalo se controla desde application.properties (${METRICS_DUMP_INTERVAL:10000}).
     */
    @Scheduled(fixedDelayString = "${featureflux.metrics.dump-interval:10000}")
    public void volcarMetricas() {
        if (bufferEvaluaciones.isEmpty()) {
            return;
        }

        LocalDateTime ahora = LocalDateTime.now();
        List<FlagMetrics> lote = new ArrayList<>();

        // Snapshot y vaciado atómico del buffer
        for (Map.Entry<String, AtomicLong> entry : bufferEvaluaciones.entrySet()) {
            long evals = entry.getValue().getAndSet(0);
            if (evals == 0) continue;

            String[] partes = entry.getKey().split("\\|", 2);
            String clave = partes[0];
            String entorno = partes.length > 1 ? partes[1] : "DEV";

            long acts = 0;
            AtomicLong actCounter = bufferActivaciones.get(entry.getKey());
            if (actCounter != null) {
                acts = actCounter.getAndSet(0);
            }

            FlagMetrics metrica = new FlagMetrics();
            metrica.setFlagClave(clave);
            metrica.setEntorno(entorno);
            metrica.setFechaHora(ahora);
            metrica.setEvaluaciones(evals);
            metrica.setActivaciones(acts);
            lote.add(metrica);
        }

        if (!lote.isEmpty()) {
            metricsRepository.saveAll(lote);
            log.debug("Volcado de métricas: {} registros guardados", lote.size());
        }
    }

    /**
     * Obtiene el resumen de métricas por flag desde una fecha específica.
     *
     * @param desde Fecha de inicio del rango.
     * @return Lista de arreglos [flagClave, totalEvaluaciones, totalActivaciones].
     */
    public List<Object[]> obtenerResumen(LocalDateTime desde) {
        return metricsRepository.obtenerResumenPorFlag(desde);
    }

    /**
     * Obtiene métricas detalladas en un rango de tiempo.
     */
    public List<FlagMetrics> obtenerDetalle(LocalDateTime desde, LocalDateTime hasta) {
        return metricsRepository.findByFechaHoraBetweenOrderByFechaHoraAsc(desde, hasta);
    }
}
