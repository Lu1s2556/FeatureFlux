package com.luisrojas.featureflux.repository;

import java.util.Optional;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.jpa.repository.JpaRepository;
import com.luisrojas.featureflux.model.FeatureFlag;

/**
 * Repositorio JPA para realizar operaciones de persistencia sobre FeatureFlag.
 */
public interface FeatureRepository extends JpaRepository<FeatureFlag, Long> {
    
    /**
     * Busca un feature flag por su nombre único.
     * La consulta se cachea usando Caffeine para optimizar el rendimiento y evitar accesos a la BD.
     *
     * @param nombre Nombre del flag a buscar.
     * @return Un Optional con el FeatureFlag encontrado o vacío si no existe.
     */
    @Cacheable(value = "flags", key = "#nombre")
    Optional<FeatureFlag> findByNombre(String nombre);
}