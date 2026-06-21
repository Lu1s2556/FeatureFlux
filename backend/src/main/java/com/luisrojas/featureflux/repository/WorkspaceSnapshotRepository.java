package com.luisrojas.featureflux.repository;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import com.luisrojas.featureflux.model.WorkspaceSnapshot;

/**
 * Repositorio JPA para operaciones de persistencia sobre WorkspaceSnapshot.
 */
public interface WorkspaceSnapshotRepository extends JpaRepository<WorkspaceSnapshot, Long> {

    /** Obtiene todos los snapshots de un workspace ordenados por fecha descendente. */
    List<WorkspaceSnapshot> findByWorkspaceIdOrderByFechaDesc(Long workspaceId);
}
