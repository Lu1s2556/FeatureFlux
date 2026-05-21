package com.luisrojas.featureflux.model;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * DTO que contiene la respuesta de la evaluación de un Feature Flag.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class RespuestaEvaluacion {

    /**
     * Indica si la característica está activa o no para el usuario especificado.
     */
    private boolean activo;
}
