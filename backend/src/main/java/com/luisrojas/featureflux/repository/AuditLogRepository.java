package com.luisrojas.featureflux.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import com.luisrojas.featureflux.model.AuditLog;

/**
 * Repositorio JPA para registros de auditoría de Feature Flags.
 */
public interface AuditLogRepository extends JpaRepository<AuditLog, Long> {

    /** Obtiene los últimos N registros de auditoría ordenados por fecha descendente. */
    List<AuditLog> findTop100ByOrderByFechaDesc();

    /** Obtiene auditoría filtrada por clave de flag. */
    List<AuditLog> findByFlagClaveOrderByFechaDesc(String flagClave);
}
