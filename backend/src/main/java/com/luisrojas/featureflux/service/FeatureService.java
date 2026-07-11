package com.luisrojas.featureflux.service;

import java.util.*;
import java.util.stream.Collectors;

import org.springframework.cache.annotation.CacheEvict;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.luisrojas.featureflux.model.*;
import com.luisrojas.featureflux.repository.*;
import java.time.LocalDateTime;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Servicio encargado de la gestión administrativa y evaluación de Feature Flags.
 * Proporciona operaciones CRUD completas con invalidación de caché Caffeine,
 * soporte multi-entorno, auditoría y telemetría integrada.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class FeatureService {

    private final FeatureRepository repository;
    private final FlagEnvironmentStateRepository envStateRepository;
    private final AuditLogRepository auditLogRepository;
    private final FlagMetricsRepository metricsRepository;

    // ── CRUD Principal ──────────────────────────────────────────────

    /**
     * Obtiene el listado completo de todas las banderas registradas.
     *
     * @return Lista de todas las banderas.
     */
    public List<FeatureFlag> obtenerTodas() {
        log.info("Obteniendo listado de todas las banderas");
        return repository.findAll();
    }

    /**
     * Obtiene una bandera específica por su identificador numérico.
     *
     * @param id Identificador de la bandera.
     * @return Un Optional con la bandera si existe.
     */
    public Optional<FeatureFlag> obtenerPorId(Long id) {
        log.info("Obteniendo bandera con ID: {}", id);
        return repository.findById(id);
    }

    /**
     * Busca y obtiene la definición de un Feature Flag por su clave técnica.
     *
     * @param clave Clave técnica del flag.
     * @return Un Optional con el FeatureFlag si existe.
     */
    public Optional<FeatureFlag> obtenerFlagPorClave(String clave) {
        log.info("Obteniendo definición de Feature Flag '{}'", clave);
        return repository.findByClave(clave);
    }

    /**
     * Crea una nueva bandera en el sistema. Invalida toda la caché de flags.
     *
     * @param flag Datos de la nueva bandera.
     * @return La bandera creada con su ID generado.
     * @throws IllegalArgumentException Si ya existe una bandera con la misma clave técnica.
     */
    @CacheEvict(value = "flags", allEntries = true)
    @Transactional
    public FeatureFlag crear(FeatureFlag flag) {
        log.info("Creando nueva bandera: {}", flag.getClave());
        if (repository.findByClave(flag.getClave()).isPresent()) {
            throw new IllegalArgumentException("Ya existe una bandera con la clave técnica: " + flag.getClave());
        }
        FeatureFlag nueva = repository.save(flag);

        registrarAuditoria(nueva.getClave(), "CREAR",
                "Bandera creada con estrategia: " + nueva.getEstrategia(), null);
        return nueva;
    }

    /**
     * Actualiza todos los campos de una bandera existente. Invalida toda la caché de flags.
     *
     * @param id Identificador de la bandera a actualizar.
     * @param datosActualizados Datos nuevos para la bandera.
     * @return La bandera actualizada.
     * @throws IllegalArgumentException Si la bandera no existe o la nueva clave ya está en uso.
     */
    @CacheEvict(value = "flags", allEntries = true)
    public FeatureFlag actualizar(Long id, FeatureFlag datosActualizados) {
        log.info("Actualizando bandera con ID: {}", id);
        return repository.findById(id).map(flag -> {
            flag.setNombre(datosActualizados.getNombre());
            flag.setDescripcion(datosActualizados.getDescripcion());
            flag.setActivo(datosActualizados.isActivo());
            flag.setEstrategia(datosActualizados.getEstrategia());
            flag.setPorcentajeRollout(datosActualizados.getPorcentajeRollout());
            flag.setReglaPais(datosActualizados.getReglaPais());
            flag.setReglaRol(datosActualizados.getReglaRol());
            // Si la clave cambia, validamos que no colisione con otra existente
            if (!flag.getClave().equals(datosActualizados.getClave())) {
                if (repository.findByClave(datosActualizados.getClave()).isPresent()) {
                    throw new IllegalArgumentException(
                            "Ya existe otra bandera con la clave técnica: " + datosActualizados.getClave());
                }
                flag.setClave(datosActualizados.getClave());
            }

            registrarAuditoria(flag.getClave(), "ACTUALIZAR",
                    "Estado: " + (flag.isActivo() ? "ON" : "OFF") + ", Estrategia: " + flag.getEstrategia(), null);
            return repository.save(flag);
        }).orElseThrow(() -> new IllegalArgumentException("No se encontró la bandera con ID: " + id));
    }

    /**
     * Elimina una bandera del sistema por su identificador. Invalida toda la caché de flags.
     *
     * @param id Identificador de la bandera a eliminar.
     */
    @CacheEvict(value = "flags", allEntries = true)
    @Transactional
    public void eliminar(Long id) {
        log.info("Eliminando bandera con ID: {}", id);
        repository.findById(id).ifPresent(flag -> {
            registrarAuditoria(flag.getClave(), "ELIMINAR", "Bandera eliminada del sistema", null);
            envStateRepository.deleteByFlagId(id);
        });
        repository.deleteById(id);
    }

    // ── Multi-entorno ───────────────────────────────────────────────

    /**
     * Obtiene los estados de todas las flags en un entorno específico.
     */
    public List<FlagEnvironmentState> obtenerEstadosPorEntorno(String environment) {
        return envStateRepository.findByEnvironment(environment.toUpperCase());
    }

    /**
     * Obtiene los estados de un flag en todos los entornos.
     */
    public List<FlagEnvironmentState> obtenerEstadosDeFlag(Long flagId) {
        return envStateRepository.findByFlagId(flagId);
    }

    /**
     * Actualiza el estado de un flag en un entorno específico.
     */
    @CacheEvict(value = "flags", allEntries = true)
    public FlagEnvironmentState actualizarEstadoEntorno(Long flagId, String environment,
            FlagEnvironmentState datos) {
        String env = environment.toUpperCase();
        FlagEnvironmentState state = envStateRepository.findByFlagIdAndEnvironment(flagId, env)
                .orElseGet(() -> {
                    FlagEnvironmentState nuevo = new FlagEnvironmentState();
                    nuevo.setFlag(repository.findById(flagId)
                            .orElseThrow(() -> new IllegalArgumentException("Flag no encontrado: " + flagId)));
                    nuevo.setEnvironment(env);
                    return nuevo;
                });

        state.setActivo(datos.isActivo());
        state.setEstrategia(datos.getEstrategia());
        state.setPorcentajeRollout(datos.getPorcentajeRollout());
        state.setReglaPais(datos.getReglaPais());
        state.setReglaRol(datos.getReglaRol());

        String clave = state.getFlag().getClave();
        registrarAuditoria(clave, "ACTUALIZAR_ENTORNO",
                env + " -> " + (datos.isActivo() ? "ON" : "OFF") + " (" + datos.getEstrategia() + ")", env);

        return envStateRepository.save(state);
    }

    // ── Evaluación ──────────────────────────────────────────────────

    /**
     * Evalúa si un Feature Flag está activo para un usuario específico y su contexto.
     * Aplica filtros en cascada: estado global → país → rol → rollout porcentual.
     *
     * @param contexto Contexto de evaluación del usuario.
     * @return true si la característica está activa, false de lo contrario.
     */
    public boolean evaluarFlag(ContextoUsuario contexto) {
        if (contexto == null || contexto.getNombreFlag() == null || contexto.getNombreFlag().isBlank()) {
            log.warn("Intento de evaluación con contexto o nombre de flag nulo/vacío");
            return false;
        }

        String claveFlag = contexto.getNombreFlag();
        Optional<FeatureFlag> flagOpt = obtenerFlagPorClave(claveFlag);

        if (flagOpt.isEmpty()) {
            log.warn("Feature Flag '{}' no encontrado en el sistema", claveFlag);
            return false;
        }

        FeatureFlag flag = flagOpt.get();

        // 1. Verificar estado global del flag
        if (!flag.isActivo()) {
            log.debug("Feature Flag '{}' inactivo globalmente", claveFlag);
            this.registrarEvaluacion(claveFlag, "DEV", false);
            return false;
        }

        // 2. Evaluar segmentación por País
        String reglaPais = flag.getReglaPais();
        if (reglaPais != null && !reglaPais.isBlank()) {
            String paisUsuario = contexto.getPais();
            if (paisUsuario == null || paisUsuario.isBlank()) {
                log.debug("Feature Flag '{}' requiere regla de país, pero el usuario no tiene país asignado", claveFlag);
                this.registrarEvaluacion(claveFlag, "DEV", false);
                return false;
            }
            boolean paisCoincide = Arrays.stream(reglaPais.split(","))
                    .map(String::trim)
                    .anyMatch(p -> p.equalsIgnoreCase(paisUsuario.trim()));
            if (!paisCoincide) {
                log.debug("Usuario con país '{}' no califica para el flag '{}' (países permitidos: {})",
                        paisUsuario, claveFlag, reglaPais);
                this.registrarEvaluacion(claveFlag, "DEV", false);
                return false;
            }
        }

        // 3. Evaluar segmentación por Rol
        String reglaRol = flag.getReglaRol();
        if (reglaRol != null && !reglaRol.isBlank()) {
            String rolUsuario = contexto.getRol();
            if (rolUsuario == null || rolUsuario.isBlank()) {
                log.debug("Feature Flag '{}' requiere regla de rol, pero el usuario no tiene rol asignado", claveFlag);
                this.registrarEvaluacion(claveFlag, "DEV", false);
                return false;
            }
            boolean rolCoincide = Arrays.stream(reglaRol.split(","))
                    .map(String::trim)
                    .anyMatch(r -> r.equalsIgnoreCase(rolUsuario.trim()));
            if (!rolCoincide) {
                log.debug("Usuario con rol '{}' no califica para el flag '{}' (roles permitidos: {})",
                        rolUsuario, claveFlag, reglaRol);
                this.registrarEvaluacion(claveFlag, "DEV", false);
                return false;
            }
        }

        // 4. Evaluar Rollout Porcentual (solo si la estrategia lo requiere)
        Integer porcentaje = flag.getPorcentajeRollout();
        if ("porcentual".equalsIgnoreCase(flag.getEstrategia()) && porcentaje != null) {
            String usuarioId = contexto.getUsuarioId();
            if (usuarioId == null || usuarioId.isBlank()) {
                log.warn("Feature Flag '{}' requiere rollout porcentual, pero el usuarioId está vacío", claveFlag);
                this.registrarEvaluacion(claveFlag, "DEV", false);
                return false;
            }

            int porcentajeUsuario = calcularPorcentaje(claveFlag, usuarioId);
            if (porcentajeUsuario >= porcentaje) {
                log.debug("Usuario '{}' (hash: {}) quedó fuera del rollout de '{}' (porcentaje del flag: {}%)",
                        usuarioId, porcentajeUsuario, claveFlag, porcentaje);
                this.registrarEvaluacion(claveFlag, "DEV", false);
                return false;
            }
            log.debug("Usuario '{}' (hash: {}) califica para el rollout de '{}' (porcentaje del flag: {}%)",
                    usuarioId, porcentajeUsuario, claveFlag, porcentaje);
        }

        // Si supera todos los filtros, el flag está activo
        this.registrarEvaluacion(claveFlag, "DEV", true);
        return true;
    }

    /**
     * Evalúa un flag específicamente en un entorno dado, usando el estado de ese entorno.
     */
    public boolean evaluarFlagEnEntorno(ContextoUsuario contexto, String environment) {
        if (contexto == null || contexto.getNombreFlag() == null || contexto.getNombreFlag().isBlank()) {
            return false;
        }

        String claveFlag = contexto.getNombreFlag();
        Optional<FeatureFlag> flagOpt = obtenerFlagPorClave(claveFlag);
        if (flagOpt.isEmpty()) return false;

        FeatureFlag flag = flagOpt.get();
        String env = environment.toUpperCase();

        // Buscar el estado del entorno
        Optional<FlagEnvironmentState> stateOpt = envStateRepository.findByFlagIdAndEnvironment(flag.getId(), env);
        if (stateOpt.isEmpty() || !stateOpt.get().isActivo()) {
            this.registrarEvaluacion(claveFlag, env, false);
            return false;
        }

        FlagEnvironmentState state = stateOpt.get();

        // Evaluar reglas del entorno
        if (state.getReglaPais() != null && !state.getReglaPais().isBlank()) {
            if (contexto.getPais() == null || Arrays.stream(state.getReglaPais().split(","))
                    .map(String::trim)
                    .noneMatch(p -> p.equalsIgnoreCase(contexto.getPais().trim()))) {
                this.registrarEvaluacion(claveFlag, env, false);
                return false;
            }
        }

        if (state.getReglaRol() != null && !state.getReglaRol().isBlank()) {
            if (contexto.getRol() == null || Arrays.stream(state.getReglaRol().split(","))
                    .map(String::trim)
                    .noneMatch(r -> r.equalsIgnoreCase(contexto.getRol().trim()))) {
                this.registrarEvaluacion(claveFlag, env, false);
                return false;
            }
        }

        if ("porcentual".equalsIgnoreCase(state.getEstrategia()) && state.getPorcentajeRollout() != null) {
            if (contexto.getUsuarioId() == null || contexto.getUsuarioId().isBlank()) {
                this.registrarEvaluacion(claveFlag, env, false);
                return false;
            }
            int hash = calcularPorcentaje(claveFlag, contexto.getUsuarioId());
            if (hash >= state.getPorcentajeRollout()) {
                this.registrarEvaluacion(claveFlag, env, false);
                return false;
            }
        }

        this.registrarEvaluacion(claveFlag, env, true);
        return true;
    }

    // ── Exportación / Importación (Config-as-Code) ──────────────────

    /**
     * Exporta todas las banderas a una estructura de mapas para serializar a JSON.
     */
    public List<Map<String, Object>> exportarFlags() {
        List<FeatureFlag> flags = repository.findAll();
        List<Map<String, Object>> resultado = new ArrayList<>();

        for (FeatureFlag flag : flags) {
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("clave", flag.getClave());
            entry.put("nombre", flag.getNombre());
            entry.put("descripcion", flag.getDescripcion());
            entry.put("activo", flag.isActivo());
            entry.put("estrategia", flag.getEstrategia());
            entry.put("porcentajeRollout", flag.getPorcentajeRollout());
            entry.put("reglaPais", flag.getReglaPais());
            entry.put("reglaRol", flag.getReglaRol());

            // Incluir estados por entorno
            List<FlagEnvironmentState> envStates = envStateRepository.findByFlagId(flag.getId());
            Map<String, Object> entornos = new LinkedHashMap<>();
            for (FlagEnvironmentState s : envStates) {
                Map<String, Object> envData = new LinkedHashMap<>();
                envData.put("activo", s.isActivo());
                envData.put("estrategia", s.getEstrategia());
                envData.put("porcentajeRollout", s.getPorcentajeRollout());
                envData.put("reglaPais", s.getReglaPais());
                envData.put("reglaRol", s.getReglaRol());
                entornos.put(s.getEnvironment(), envData);
            }
            entry.put("entornos", entornos);
            resultado.add(entry);
        }
        return resultado;
    }

    /**
     * Importa banderas desde una lista de mapas (deserializado de JSON).
     * Si la bandera ya existe (por clave), la actualiza; si no, la crea.
     */
    @CacheEvict(value = "flags", allEntries = true)
    @Transactional
    @SuppressWarnings("unchecked")
    public int importarFlags(List<Map<String, Object>> datos) {
        int importados = 0;
        for (Map<String, Object> entry : datos) {
            String clave = (String) entry.get("clave");
            if (clave == null || clave.isBlank()) continue;

            FeatureFlag flag = repository.findByClave(clave).orElse(new FeatureFlag());
            flag.setClave(clave);
            flag.setNombre((String) entry.getOrDefault("nombre", clave));
            flag.setDescripcion((String) entry.get("descripcion"));
            flag.setActivo(Boolean.TRUE.equals(entry.get("activo")));
            flag.setEstrategia((String) entry.getOrDefault("estrategia", "global"));
            if (entry.get("porcentajeRollout") != null) {
                flag.setPorcentajeRollout(((Number) entry.get("porcentajeRollout")).intValue());
            }
            flag.setReglaPais((String) entry.get("reglaPais"));
            flag.setReglaRol((String) entry.get("reglaRol"));
            repository.save(flag);

            // Importar estados por entorno si existen
            Object entornosObj = entry.get("entornos");
            if (entornosObj instanceof Map) {
                Map<String, Object> entornos = (Map<String, Object>) entornosObj;
                for (Map.Entry<String, Object> envEntry : entornos.entrySet()) {
                    if (envEntry.getValue() instanceof Map) {
                        Map<String, Object> envData = (Map<String, Object>) envEntry.getValue();
                        FlagEnvironmentState state = envStateRepository
                                .findByFlagIdAndEnvironment(flag.getId(), envEntry.getKey())
                                .orElse(new FlagEnvironmentState());
                        state.setFlag(flag);
                        state.setEnvironment(envEntry.getKey());
                        state.setActivo(Boolean.TRUE.equals(envData.get("activo")));
                        state.setEstrategia((String) envData.getOrDefault("estrategia", "global"));
                        if (envData.get("porcentajeRollout") != null) {
                            state.setPorcentajeRollout(((Number) envData.get("porcentajeRollout")).intValue());
                        }
                        state.setReglaPais((String) envData.get("reglaPais"));
                        state.setReglaRol((String) envData.get("reglaRol"));
                        envStateRepository.save(state);
                    }
                }
            }

            registrarAuditoria(clave, "IMPORTAR", "Flag importado desde configuración externa", null);
            importados++;
        }
        return importados;
    }

    // ── Auditoría ───────────────────────────────────────────────────

    /**
     * Registra un evento de auditoría.
     */
    public void registrarAuditoria(String flagClave, String accion, String detalle, String entorno) {
        AuditLog log = new AuditLog();
        log.setFlagClave(flagClave);
        log.setAccion(accion);
        log.setDetalle(detalle);
        log.setEntorno(entorno);
        auditLogRepository.save(log);
    }

    /**
     * Obtiene los últimos registros de auditoría.
     */
    public List<AuditLog> obtenerAuditoria() {
        return auditLogRepository.findTop100ByOrderByFechaDesc();
    }

    /**
     * Obtiene la configuración de todos los flags para un entorno específico (SDK Bootstrap).
     * Retorna un mapa clave -> estado para que el SDK pueda evaluarlos localmente.
     */
    public List<Map<String, Object>> obtenerConfigSdk(String environment) {
        String env = environment.toUpperCase();
        List<FeatureFlag> flags = repository.findAll();
        List<Map<String, Object>> resultado = new ArrayList<>();

        for (FeatureFlag flag : flags) {
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("clave", flag.getClave());

            // Buscar estado del entorno específico
            Optional<FlagEnvironmentState> stateOpt = envStateRepository.findByFlagIdAndEnvironment(flag.getId(), env);
            if (stateOpt.isPresent()) {
                FlagEnvironmentState s = stateOpt.get();
                entry.put("activo", s.isActivo());
                entry.put("estrategia", s.getEstrategia());
                entry.put("porcentajeRollout", s.getPorcentajeRollout());
                entry.put("reglaPais", s.getReglaPais());
                entry.put("reglaRol", s.getReglaRol());
            } else {
                // Fallback al estado global del flag
                entry.put("activo", flag.isActivo());
                entry.put("estrategia", flag.getEstrategia());
                entry.put("porcentajeRollout", flag.getPorcentajeRollout());
                entry.put("reglaPais", flag.getReglaPais());
                entry.put("reglaRol", flag.getReglaRol());
            }
            resultado.add(entry);
        }
        return resultado;
    }

    public void registrarEvaluacion(String flagClave, String entorno, boolean activo) {
        FlagMetrics metrica = new FlagMetrics();
        metrica.setFlagClave(flagClave);
        metrica.setEntorno(entorno);
        metrica.setFechaHora(LocalDateTime.now());
        metrica.setEvaluaciones(1L);
        metrica.setActivaciones(activo ? 1L : 0L);
        metricsRepository.save(metrica);
    }

    public static int calcularPorcentaje(String nombreFlag, String usuarioId) {
        if (nombreFlag == null || nombreFlag.isBlank()) {
            throw new IllegalArgumentException("El nombre del flag no puede estar vacio");
        }
        if (usuarioId == null || usuarioId.isBlank()) {
            throw new IllegalArgumentException("El ID de usuario no puede estar vacio");
        }
        String entrada = nombreFlag + usuarioId;
        int hash = 0;
        for (int i = 0; i < entrada.length(); i++) {
            hash = ((hash << 5) - hash) + entrada.charAt(i);
        }
        return Math.abs(hash) % 100;
    }
}
