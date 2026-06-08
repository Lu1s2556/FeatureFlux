package com.luisrojas.featureflux.controller;

import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.CopyOnWriteArrayList;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import com.luisrojas.featureflux.model.*;
import com.luisrojas.featureflux.service.FeatureMetricsService;
import com.luisrojas.featureflux.service.FeatureService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Controlador REST para la gestión administrativa y evaluación de Feature Flags.
 * Expone endpoints CRUD completos para el panel de administración (SPA),
 * el endpoint de evaluación para aplicaciones cliente, SSE para actualizaciones
 * en tiempo real, telemetría, auditoría y configuración de SDK.
 */
@RestController
@RequestMapping("/api/flags")
@RequiredArgsConstructor
@Slf4j
@CrossOrigin(origins = "*")
public class FeatureController {

    private final FeatureService featureService;
    private final FeatureMetricsService metricsService;

    /** Lista de emisores SSE conectados para notificaciones en tiempo real. */
    private final CopyOnWriteArrayList<SseEmitter> sseEmitters = new CopyOnWriteArrayList<>();

    // ── CRUD Principal ──────────────────────────────────────────────

    /**
     * Obtiene el listado completo de todas las banderas registradas.
     */
    @GetMapping
    public ResponseEntity<List<FeatureFlag>> obtenerTodas() {
        log.info("REST: Solicitud para obtener todas las banderas");
        return ResponseEntity.ok(featureService.obtenerTodas());
    }

    /**
     * Obtiene una bandera específica por su identificador numérico.
     */
    @GetMapping("/{id}")
    public ResponseEntity<FeatureFlag> obtenerPorId(@PathVariable Long id) {
        log.info("REST: Solicitud para obtener bandera con ID: {}", id);
        return featureService.obtenerPorId(id)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    /**
     * Crea una nueva bandera en el sistema.
     */
    @PostMapping
    public ResponseEntity<?> crear(@RequestBody FeatureFlag flag) {
        log.info("REST: Solicitud para crear bandera: {}", flag.getClave());
        try {
            FeatureFlag nueva = featureService.crear(flag);
            notificarCambioSSE("CREATE", nueva.getClave());
            return ResponseEntity.status(HttpStatus.CREATED).body(nueva);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        }
    }

    /**
     * Actualiza todos los campos de una bandera existente.
     */
    @PutMapping("/{id}")
    public ResponseEntity<?> actualizar(@PathVariable Long id, @RequestBody FeatureFlag flag) {
        log.info("REST: Solicitud para actualizar bandera con ID: {}", id);
        try {
            FeatureFlag actualizada = featureService.actualizar(id, flag);
            notificarCambioSSE("UPDATE", actualizada.getClave());
            return ResponseEntity.ok(actualizada);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        }
    }

    /**
     * Elimina una bandera del sistema por su identificador.
     */
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> eliminar(@PathVariable Long id) {
        log.info("REST: Solicitud para eliminar bandera con ID: {}", id);
        featureService.eliminar(id);
        notificarCambioSSE("DELETE", String.valueOf(id));
        return ResponseEntity.noContent().build();
    }

    // ── Evaluación ──────────────────────────────────────────────────

    /**
     * Evalúa un Feature Flag según el contexto de usuario provisto.
     */
    @PostMapping("/evaluar")
    public ResponseEntity<?> evaluarFlag(@RequestBody ContextoUsuario contexto) {
        log.info("REST: Solicitud de evaluación para el flag: {}",
                contexto != null ? contexto.getNombreFlag() : "nulo");

        if (contexto == null || contexto.getNombreFlag() == null || contexto.getNombreFlag().isBlank()) {
            return ResponseEntity.badRequest()
                    .body("El nombre del flag ('nombreFlag') es requerido y no puede estar vacío.");
        }

        boolean resultado = featureService.evaluarFlag(contexto);
        RespuestaEvaluacion respuesta = new RespuestaEvaluacion(resultado);

        return ResponseEntity.ok(respuesta);
    }

    /**
     * Evalúa un flag en un entorno específico.
     */
    @PostMapping("/evaluar/{entorno}")
    public ResponseEntity<?> evaluarFlagEnEntorno(@RequestBody ContextoUsuario contexto,
            @PathVariable String entorno) {
        if (contexto == null || contexto.getNombreFlag() == null || contexto.getNombreFlag().isBlank()) {
            return ResponseEntity.badRequest()
                    .body("El nombre del flag ('nombreFlag') es requerido y no puede estar vacío.");
        }
        boolean resultado = featureService.evaluarFlagEnEntorno(contexto, entorno);
        return ResponseEntity.ok(new RespuestaEvaluacion(resultado));
    }

    // ── Multi-entorno ───────────────────────────────────────────────

    /**
     * Obtiene los estados de todas las flags en un entorno específico.
     */
    @GetMapping("/entornos/{env}")
    public ResponseEntity<List<FlagEnvironmentState>> obtenerEstadosPorEntorno(@PathVariable String env) {
        return ResponseEntity.ok(featureService.obtenerEstadosPorEntorno(env));
    }

    /**
     * Obtiene los estados de un flag en todos los entornos.
     */
    @GetMapping("/{id}/entornos")
    public ResponseEntity<List<FlagEnvironmentState>> obtenerEstadosDeFlag(@PathVariable Long id) {
        return ResponseEntity.ok(featureService.obtenerEstadosDeFlag(id));
    }

    /**
     * Actualiza el estado de un flag en un entorno específico.
     */
    @PutMapping("/{id}/entornos/{env}")
    public ResponseEntity<?> actualizarEstadoEntorno(@PathVariable Long id, @PathVariable String env,
            @RequestBody FlagEnvironmentState datos) {
        try {
            FlagEnvironmentState actualizado = featureService.actualizarEstadoEntorno(id, env, datos);
            notificarCambioSSE("ENV_UPDATE", id + ":" + env);
            return ResponseEntity.ok(actualizado);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        }
    }

    // ── SDK Config (Bootstrap) ──────────────────────────────────────

    /**
     * Endpoint de configuración para el SDK: devuelve todos los flags con su estado
     * en un entorno dado para que el SDK pueda evaluarlos localmente.
     */
    @GetMapping("/sdk/config")
    public ResponseEntity<List<Map<String, Object>>> obtenerConfigSdk(
            @RequestParam(defaultValue = "DEV") String env) {
        return ResponseEntity.ok(featureService.obtenerConfigSdk(env));
    }

    // ── SSE (Server-Sent Events) ────────────────────────────────────

    /**
     * Endpoint SSE para que los clientes reciban notificaciones en tiempo real
     * cuando las flags cambian.
     */
    @GetMapping(value = "/sse", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter sseStream() {
        SseEmitter emitter = new SseEmitter(Long.MAX_VALUE);
        sseEmitters.add(emitter);

        emitter.onCompletion(() -> sseEmitters.remove(emitter));
        emitter.onTimeout(() -> sseEmitters.remove(emitter));
        emitter.onError(e -> sseEmitters.remove(emitter));

        log.info("SSE: Nuevo cliente conectado. Total activos: {}", sseEmitters.size());
        return emitter;
    }

    /** Notifica a todos los clientes SSE conectados sobre un cambio. */
    private void notificarCambioSSE(String tipo, String detalle) {
        String evento = "{\"tipo\":\"" + tipo + "\",\"detalle\":\"" + detalle + "\",\"ts\":"
                + System.currentTimeMillis() + "}";
        List<SseEmitter> muertos = new ArrayList<>();

        for (SseEmitter emitter : sseEmitters) {
            try {
                emitter.send(SseEmitter.event().name("flag-change").data(evento));
            } catch (Exception e) {
                muertos.add(emitter);
            }
        }
        sseEmitters.removeAll(muertos);
    }

    // ── Métricas ────────────────────────────────────────────────────

    /**
     * Obtiene el resumen de métricas por flag en las últimas N horas.
     */
    @GetMapping("/metricas/resumen")
    public ResponseEntity<List<Map<String, Object>>> obtenerResumenMetricas(
            @RequestParam(defaultValue = "24") int horas) {
        LocalDateTime desde = LocalDateTime.now().minusHours(horas);
        List<Object[]> datos = metricsService.obtenerResumen(desde);
        List<Map<String, Object>> resultado = new ArrayList<>();

        for (Object[] fila : datos) {
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("flagClave", fila[0]);
            entry.put("evaluaciones", fila[1]);
            entry.put("activaciones", fila[2]);
            resultado.add(entry);
        }
        return ResponseEntity.ok(resultado);
    }

    /**
     * Obtiene métricas detalladas (timeline) en un rango de horas.
     */
    @GetMapping("/metricas/detalle")
    public ResponseEntity<List<FlagMetrics>> obtenerDetalleMetricas(
            @RequestParam(defaultValue = "24") int horas) {
        LocalDateTime hasta = LocalDateTime.now();
        LocalDateTime desde = hasta.minusHours(horas);
        return ResponseEntity.ok(metricsService.obtenerDetalle(desde, hasta));
    }

    // ── Auditoría ───────────────────────────────────────────────────

    /**
     * Obtiene los últimos registros de auditoría.
     */
    @GetMapping("/auditoria")
    public ResponseEntity<List<AuditLog>> obtenerAuditoria() {
        return ResponseEntity.ok(featureService.obtenerAuditoria());
    }

    // ── Exportación / Importación ───────────────────────────────────

    /**
     * Exporta todas las banderas y sus estados por entorno a JSON.
     */
    @GetMapping("/export")
    public ResponseEntity<List<Map<String, Object>>> exportar() {
        return ResponseEntity.ok(featureService.exportarFlags());
    }

    /**
     * Importa banderas desde un JSON. Crea o actualiza según la clave.
     */
    @PostMapping("/import")
    public ResponseEntity<Map<String, Object>> importar(@RequestBody List<Map<String, Object>> datos) {
        int importados = featureService.importarFlags(datos);
        notificarCambioSSE("IMPORT", importados + " flags");
        Map<String, Object> resultado = new LinkedHashMap<>();
        resultado.put("importados", importados);
        resultado.put("mensaje", importados + " banderas importadas exitosamente");
        return ResponseEntity.ok(resultado);
    }

    // ── Sandbox de Diagnóstico ──────────────────────────────────────

    @PostMapping("/telemetria")
    public ResponseEntity<Void> registrarTelemetria(@RequestBody Map<String, Object> payload) {
        try {
            String entorno = (String) payload.getOrDefault("entorno", "DEV");
            List<Map<String, Object>> evaluaciones = (List<Map<String, Object>>) payload.get("evaluaciones");
            if (evaluaciones != null) {
                for (Map<String, Object> eval : evaluaciones) {
                    String flagClave = (String) eval.get("flag");
                    Boolean activo = (Boolean) eval.get("activo");
                    if (flagClave != null && activo != null) {
                        metricsService.registrarEvaluacion(flagClave, entorno, activo);
                    }
                }
            }
        } catch (Exception e) {
            log.warn("Error al procesar telemetría del SDK: {}", e.getMessage());
        }
        return ResponseEntity.accepted().build();
    }

    /**
     * Endpoint de diagnóstico: evalúa un flag paso a paso y retorna el detalle
     * de cada regla aplicada para depuración.
     */
    @PostMapping("/sandbox")
    public ResponseEntity<Map<String, Object>> diagnosticarFlag(@RequestBody ContextoUsuario contexto) {
        Map<String, Object> diagnostico = new LinkedHashMap<>();
        List<Map<String, String>> pasos = new ArrayList<>();

        if (contexto == null || contexto.getNombreFlag() == null || contexto.getNombreFlag().isBlank()) {
            diagnostico.put("resultado", false);
            diagnostico.put("error", "nombreFlag es requerido");
            return ResponseEntity.badRequest().body(diagnostico);
        }

        String clave = contexto.getNombreFlag();
        diagnostico.put("flag", clave);
        diagnostico.put("contexto", Map.of(
                "usuarioId", contexto.getUsuarioId() != null ? contexto.getUsuarioId() : "",
                "pais", contexto.getPais() != null ? contexto.getPais() : "",
                "rol", contexto.getRol() != null ? contexto.getRol() : ""));

        var flagOpt = featureService.obtenerFlagPorClave(clave);
        if (flagOpt.isEmpty()) {
            pasos.add(Map.of("regla", "EXISTENCIA", "resultado", "FALLO", "detalle", "Flag no encontrado"));
            diagnostico.put("pasos", pasos);
            diagnostico.put("resultado", false);
            return ResponseEntity.ok(diagnostico);
        }

        FeatureFlag flag = flagOpt.get();

        // Paso 1: Estado global
        pasos.add(Map.of("regla", "ESTADO_GLOBAL", "resultado", flag.isActivo() ? "OK" : "FALLO",
                "detalle", flag.isActivo() ? "Flag activo globalmente" : "Flag inactivo globalmente"));
        if (!flag.isActivo()) {
            diagnostico.put("pasos", pasos);
            diagnostico.put("resultado", false);
            return ResponseEntity.ok(diagnostico);
        }

        // Paso 2: País
        if (flag.getReglaPais() != null && !flag.getReglaPais().isBlank()) {
            boolean pasa = contexto.getPais() != null && !contexto.getPais().isBlank() &&
                    java.util.Arrays.stream(flag.getReglaPais().split(","))
                            .map(String::trim)
                            .anyMatch(p -> p.equalsIgnoreCase(contexto.getPais().trim()));
            pasos.add(Map.of("regla", "PAIS", "resultado", pasa ? "OK" : "FALLO",
                    "detalle", pasa ? "País '" + contexto.getPais() + "' permitido (regla: " + flag.getReglaPais() + ")"
                            : "País '" + (contexto.getPais() != null ? contexto.getPais() : "vacío")
                                    + "' no permitido (regla: " + flag.getReglaPais() + ")"));
            if (!pasa) {
                diagnostico.put("pasos", pasos);
                diagnostico.put("resultado", false);
                return ResponseEntity.ok(diagnostico);
            }
        } else {
            pasos.add(Map.of("regla", "PAIS", "resultado", "OMITIDO", "detalle", "Sin regla de país configurada"));
        }

        // Paso 3: Rol
        if (flag.getReglaRol() != null && !flag.getReglaRol().isBlank()) {
            boolean pasa = contexto.getRol() != null && !contexto.getRol().isBlank() &&
                    java.util.Arrays.stream(flag.getReglaRol().split(","))
                            .map(String::trim)
                            .anyMatch(r -> r.equalsIgnoreCase(contexto.getRol().trim()));
            pasos.add(Map.of("regla", "ROL", "resultado", pasa ? "OK" : "FALLO",
                    "detalle", pasa ? "Rol '" + contexto.getRol() + "' permitido (regla: " + flag.getReglaRol() + ")"
                            : "Rol '" + (contexto.getRol() != null ? contexto.getRol() : "vacío")
                                    + "' no permitido (regla: " + flag.getReglaRol() + ")"));
            if (!pasa) {
                diagnostico.put("pasos", pasos);
                diagnostico.put("resultado", false);
                return ResponseEntity.ok(diagnostico);
            }
        } else {
            pasos.add(Map.of("regla", "ROL", "resultado", "OMITIDO", "detalle", "Sin regla de rol configurada"));
        }

        // Paso 4: Rollout porcentual
        if ("porcentual".equalsIgnoreCase(flag.getEstrategia()) && flag.getPorcentajeRollout() != null) {
            if (contexto.getUsuarioId() != null && !contexto.getUsuarioId().isBlank()) {
                int hash = com.luisrojas.featureflux.util.UtilidadHash.calcularPorcentaje(clave,
                        contexto.getUsuarioId());
                boolean pasa = hash < flag.getPorcentajeRollout();
                pasos.add(Map.of("regla", "ROLLOUT_PORCENTUAL", "resultado", pasa ? "OK" : "FALLO",
                        "detalle", "Hash usuario: " + hash + "%, Umbral: " + flag.getPorcentajeRollout() + "%"));
                if (!pasa) {
                    diagnostico.put("pasos", pasos);
                    diagnostico.put("resultado", false);
                    return ResponseEntity.ok(diagnostico);
                }
            } else {
                pasos.add(Map.of("regla", "ROLLOUT_PORCENTUAL", "resultado", "FALLO",
                        "detalle", "usuarioId vacío, requerido para rollout porcentual"));
                diagnostico.put("pasos", pasos);
                diagnostico.put("resultado", false);
                return ResponseEntity.ok(diagnostico);
            }
        } else {
            pasos.add(Map.of("regla", "ROLLOUT_PORCENTUAL", "resultado", "OMITIDO",
                    "detalle", "Estrategia: " + flag.getEstrategia()));
        }

        diagnostico.put("pasos", pasos);
        diagnostico.put("resultado", true);
        return ResponseEntity.ok(diagnostico);
    }
}
