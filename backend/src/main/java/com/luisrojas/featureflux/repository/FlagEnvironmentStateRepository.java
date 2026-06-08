package com.luisrojas.featureflux.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import com.luisrojas.featureflux.model.FlagEnvironmentState;

/**
 * Repositorio JPA para gestionar estados de flags por entorno.
 */
public interface FlagEnvironmentStateRepository extends JpaRepository<FlagEnvironmentState, Long> {

    /** Obtiene todos los estados de un entorno específico. */
    List<FlagEnvironmentState> findByEnvironment(String environment);

    /** Obtiene el estado de un flag en un entorno específico. */
    Optional<FlagEnvironmentState> findByFlagIdAndEnvironment(Long flagId, String environment);

    /** Obtiene todos los estados de un flag en todos los entornos. */
    List<FlagEnvironmentState> findByFlagId(Long flagId);

    /** Elimina todos los estados asociados a un flag. */
    void deleteByFlagId(Long flagId);
}
