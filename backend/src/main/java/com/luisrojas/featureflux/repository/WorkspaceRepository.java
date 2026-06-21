package com.luisrojas.featureflux.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import com.luisrojas.featureflux.model.Workspace;

/**
 * Repositorio JPA para operaciones de persistencia sobre Workspace.
 */
public interface WorkspaceRepository extends JpaRepository<Workspace, Long> {
}
