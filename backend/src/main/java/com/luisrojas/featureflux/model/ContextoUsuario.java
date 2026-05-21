package com.luisrojas.featureflux.model;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * DTO que encapsula la información del usuario para la evaluación de un Feature Flag.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ContextoUsuario {

    /**
     * Nombre del Feature Flag que se desea evaluar.
     */
    private String nombreFlag;

    /**
     * Identificador único del usuario (usado para la lógica de rollout porcentual).
     */
    private String usuarioId;

    /**
     * Código de país del usuario (usado para reglas de segmentación geográfica).
     */
    private String pais;

    /**
     * Rol del usuario en el sistema (usado para reglas de segmentación por rol).
     */
    private String rol;
}
