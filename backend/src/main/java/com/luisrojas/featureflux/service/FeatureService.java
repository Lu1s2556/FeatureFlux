package com.luisrojas.featureflux.service;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import org.springframework.cache.annotation.CacheEvict;
import org.springframework.stereotype.Service;

import com.luisrojas.featureflux.model.ContextoUsuario;
import com.luisrojas.featureflux.model.FeatureFlag;
import com.luisrojas.featureflux.repository.FeatureRepository;
import com.luisrojas.featureflux.util.UtilidadHash;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Servicio encargado de la gestión administrativa y evaluación de Feature Flags.
 * Proporciona operaciones CRUD completas con invalidación de caché Caffeine,
 * y el motor de evaluación determinista basado en SHA-256.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class FeatureService {

    private final FeatureRepository repository;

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
    public FeatureFlag crear(FeatureFlag flag) {
        log.info("Creando nueva bandera: {}", flag.getClave());
        if (repository.findByClave(flag.getClave()).isPresent()) {
            throw new IllegalArgumentException("Ya existe una bandera con la clave técnica: " + flag.getClave());
        }
        return repository.save(flag);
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
            return repository.save(flag);
        }).orElseThrow(() -> new IllegalArgumentException("No se encontró la bandera con ID: " + id));
    }

    /**
     * Elimina una bandera del sistema por su identificador. Invalida toda la caché de flags.
     *
     * @param id Identificador de la bandera a eliminar.
     */
    @CacheEvict(value = "flags", allEntries = true)
    public void eliminar(Long id) {
        log.info("Eliminando bandera con ID: {}", id);
        repository.deleteById(id);
    }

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
            return false;
        }

        // 2. Evaluar segmentación por País
        String reglaPais = flag.getReglaPais();
        if (reglaPais != null && !reglaPais.isBlank()) {
            String paisUsuario = contexto.getPais();
            if (paisUsuario == null || paisUsuario.isBlank()) {
                log.debug("Feature Flag '{}' requiere regla de país, pero el usuario no tiene país asignado", claveFlag);
                return false;
            }
            boolean paisCoincide = Arrays.stream(reglaPais.split(","))
                    .map(String::trim)
                    .anyMatch(p -> p.equalsIgnoreCase(paisUsuario.trim()));
            if (!paisCoincide) {
                log.debug("Usuario con país '{}' no califica para el flag '{}' (países permitidos: {})",
                        paisUsuario, claveFlag, reglaPais);
                return false;
            }
        }

        // 3. Evaluar segmentación por Rol
        String reglaRol = flag.getReglaRol();
        if (reglaRol != null && !reglaRol.isBlank()) {
            String rolUsuario = contexto.getRol();
            if (rolUsuario == null || rolUsuario.isBlank()) {
                log.debug("Feature Flag '{}' requiere regla de rol, pero el usuario no tiene rol asignado", claveFlag);
                return false;
            }
            boolean rolCoincide = Arrays.stream(reglaRol.split(","))
                    .map(String::trim)
                    .anyMatch(r -> r.equalsIgnoreCase(rolUsuario.trim()));
            if (!rolCoincide) {
                log.debug("Usuario con rol '{}' no califica para el flag '{}' (roles permitidos: {})",
                        rolUsuario, claveFlag, reglaRol);
                return false;
            }
        }

        // 4. Evaluar Rollout Porcentual (solo si la estrategia lo requiere)
        Integer porcentaje = flag.getPorcentajeRollout();
        if ("porcentual".equalsIgnoreCase(flag.getEstrategia()) && porcentaje != null) {
            String usuarioId = contexto.getUsuarioId();
            if (usuarioId == null || usuarioId.isBlank()) {
                log.warn("Feature Flag '{}' requiere rollout porcentual, pero el usuarioId está vacío", claveFlag);
                return false;
            }

            int porcentajeUsuario = UtilidadHash.calcularPorcentaje(claveFlag, usuarioId);
            if (porcentajeUsuario >= porcentaje) {
                log.debug("Usuario '{}' (hash: {}) quedó fuera del rollout de '{}' (porcentaje del flag: {}%)",
                        usuarioId, porcentajeUsuario, claveFlag, porcentaje);
                return false;
            }
            log.debug("Usuario '{}' (hash: {}) califica para el rollout de '{}' (porcentaje del flag: {}%)",
                    usuarioId, porcentajeUsuario, claveFlag, porcentaje);
        }

        // Si supera todos los filtros, el flag está activo
        return true;
    }
}
