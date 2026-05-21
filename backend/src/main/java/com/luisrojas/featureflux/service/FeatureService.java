package com.luisrojas.featureflux.service;

import java.util.Arrays;
import java.util.Optional;

import org.springframework.stereotype.Service;

import com.luisrojas.featureflux.model.ContextoUsuario;
import com.luisrojas.featureflux.model.FeatureFlag;
import com.luisrojas.featureflux.repository.FeatureRepository;
import com.luisrojas.featureflux.util.UtilidadHash;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Servicio encargado de la gestión y evaluación de Feature Flags.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class FeatureService {

    private final FeatureRepository repository;

    /**
     * Busca y obtiene la definición de un Feature Flag por su nombre.
     *
     * @param nombre Nombre del flag.
     * @return Un Optional con el FeatureFlag si existe.
     */
    public Optional<FeatureFlag> obtenerFlagPorNombre(String nombre) {
        log.info("Obteniendo definición de Feature Flag '{}'", nombre);
        return repository.findByNombre(nombre);
    }

    /**
     * Evalúa si un Feature Flag está activo para un usuario específico y su contexto.
     *
     * @param contexto Contexto de evaluación del usuario.
     * @return true si la característica está activa, false de lo contrario.
     */
    public boolean evaluarFlag(ContextoUsuario contexto) {
        if (contexto == null || contexto.getNombreFlag() == null || contexto.getNombreFlag().isBlank()) {
            log.warn("Intento de evaluación con contexto o nombre de flag nulo/vacío");
            return false;
        }

        String nombreFlag = contexto.getNombreFlag();
        Optional<FeatureFlag> flagOpt = obtenerFlagPorNombre(nombreFlag);

        if (flagOpt.isEmpty()) {
            log.warn("Feature Flag '{}' no encontrado en el sistema", nombreFlag);
            return false;
        }

        FeatureFlag flag = flagOpt.get();

        // 1. Verificar estado global del flag
        if (!flag.isActivo()) {
            log.debug("Feature Flag '{}' inactivo globalmente", nombreFlag);
            return false;
        }

        // 2. Evaluar segmentación por País
        String reglaPais = flag.getReglaPais();
        if (reglaPais != null && !reglaPais.isBlank()) {
            String paisUsuario = contexto.getPais();
            if (paisUsuario == null || paisUsuario.isBlank()) {
                log.debug("Feature Flag '{}' requiere regla de país, pero el usuario no tiene país asignado", nombreFlag);
                return false;
            }
            boolean paisCoincide = Arrays.stream(reglaPais.split(","))
                    .map(String::trim)
                    .anyMatch(p -> p.equalsIgnoreCase(paisUsuario.trim()));
            if (!paisCoincide) {
                log.debug("Usuario con país '{}' no califica para el flag '{}' (países permitidos: {})", 
                        paisUsuario, nombreFlag, reglaPais);
                return false;
            }
        }

        // 3. Evaluar segmentación por Rol
        String reglaRol = flag.getReglaRol();
        if (reglaRol != null && !reglaRol.isBlank()) {
            String rolUsuario = contexto.getRol();
            if (rolUsuario == null || rolUsuario.isBlank()) {
                log.debug("Feature Flag '{}' requiere regla de rol, pero el usuario no tiene rol asignado", nombreFlag);
                return false;
            }
            boolean rolCoincide = Arrays.stream(reglaRol.split(","))
                    .map(String::trim)
                    .anyMatch(r -> r.equalsIgnoreCase(rolUsuario.trim()));
            if (!rolCoincide) {
                log.debug("Usuario con rol '{}' no califica para el flag '{}' (roles permitidos: {})", 
                        rolUsuario, nombreFlag, reglaRol);
                return false;
            }
        }

        // 4. Evaluar Rollout Porcentual
        Integer porcentaje = flag.getPorcentajeRollout();
        if (porcentaje != null) {
            String usuarioId = contexto.getUsuarioId();
            if (usuarioId == null || usuarioId.isBlank()) {
                log.warn("Feature Flag '{}' requiere rollout porcentual, pero el usuarioId está vacío", nombreFlag);
                return false;
            }
            
            int porcentajeUsuario = UtilidadHash.calcularPorcentaje(nombreFlag, usuarioId);
            if (porcentajeUsuario >= porcentaje) {
                log.debug("Usuario '{}' (hash: {}) quedó fuera del rollout de '{}' (porcentaje del flag: {}%)", 
                        usuarioId, porcentajeUsuario, nombreFlag, porcentaje);
                return false;
            }
            log.debug("Usuario '{}' (hash: {}) califica para el rollout de '{}' (porcentaje del flag: {}%)", 
                    usuarioId, porcentajeUsuario, nombreFlag, porcentaje);
        }

        // Si supera todos los filtros, el flag está activo
        return true;
    }
}
