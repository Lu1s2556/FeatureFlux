package com.luisrojas.featureflux.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.luisrojas.featureflux.model.ContextoUsuario;
import com.luisrojas.featureflux.model.RespuestaEvaluacion;
import com.luisrojas.featureflux.service.FeatureService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Controlador REST para interactuar con la lógica de Feature Flags.
 */
@RestController
@RequestMapping("/api/flags")
@RequiredArgsConstructor
@Slf4j
public class FeatureController {

    private final FeatureService featureService;

    /**
     * Evalúa un Feature Flag según el contexto de usuario provisto.
     *
     * @param contexto Contexto con la información del usuario y del flag.
     * @return Un objeto RespuestaEvaluacion indicando si la característica está activa.
     */
    @PostMapping("/evaluar")
    public ResponseEntity<?> evaluarFlag(@RequestBody ContextoUsuario contexto) {
        log.info("Recibida solicitud de evaluación para el flag: {}", 
                contexto != null ? contexto.getNombreFlag() : "nulo");

        if (contexto == null || contexto.getNombreFlag() == null || contexto.getNombreFlag().isBlank()) {
            return ResponseEntity.badRequest()
                    .body("El nombre del flag ('nombreFlag') es requerido y no puede estar vacío.");
        }

        boolean resultado = featureService.evaluarFlag(contexto);
        RespuestaEvaluacion respuesta = new RespuestaEvaluacion(resultado);
        
        return ResponseEntity.ok(respuesta);
    }
}
