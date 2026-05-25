package com.luisrojas.featureflux.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import com.luisrojas.featureflux.model.ContextoUsuario;
import com.luisrojas.featureflux.model.FeatureFlag;
import com.luisrojas.featureflux.model.RespuestaEvaluacion;
import com.luisrojas.featureflux.service.FeatureService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Controlador REST para la gestión administrativa y evaluación de Feature Flags.
 * Expone endpoints CRUD completos para el panel de administración (SPA)
 * y el endpoint de evaluación para aplicaciones cliente.
 */
@RestController
@RequestMapping("/api/flags")
@RequiredArgsConstructor
@Slf4j
@CrossOrigin(origins = "*")
public class FeatureController {

    private final FeatureService featureService;

    /**
     * Obtiene el listado completo de todas las banderas registradas.
     *
     * @return Lista de banderas en formato JSON.
     */
    @GetMapping
    public ResponseEntity<List<FeatureFlag>> obtenerTodas() {
        log.info("REST: Solicitud para obtener todas las banderas");
        return ResponseEntity.ok(featureService.obtenerTodas());
    }

    /**
     * Obtiene una bandera específica por su identificador numérico.
     *
     * @param id Identificador de la bandera.
     * @return La bandera encontrada o 404 si no existe.
     */
    @GetMapping("/{id}")
    public ResponseEntity<FeatureFlag> obtenerPorId(@PathVariable Long id) {
        log.info("REST: Solicitud para obtener bandera con ID: {}", id);
        return featureService.obtenerPorId(id)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    /**
     * Crea una nueva bandera en el sistema.
     *
     * @param flag Datos de la bandera a crear.
     * @return La bandera creada con código 201 o error 400 si la clave ya existe.
     */
    @PostMapping
    public ResponseEntity<?> crear(@RequestBody FeatureFlag flag) {
        log.info("REST: Solicitud para crear bandera: {}", flag.getClave());
        try {
            FeatureFlag nueva = featureService.crear(flag);
            return ResponseEntity.status(HttpStatus.CREATED).body(nueva);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        }
    }

    /**
     * Actualiza todos los campos de una bandera existente.
     *
     * @param id   Identificador de la bandera a actualizar.
     * @param flag Datos actualizados de la bandera.
     * @return La bandera actualizada o error 400 si no existe o la clave colisiona.
     */
    @PutMapping("/{id}")
    public ResponseEntity<?> actualizar(@PathVariable Long id, @RequestBody FeatureFlag flag) {
        log.info("REST: Solicitud para actualizar bandera con ID: {}", id);
        try {
            FeatureFlag actualizada = featureService.actualizar(id, flag);
            return ResponseEntity.ok(actualizada);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        }
    }

    /**
     * Elimina una bandera del sistema por su identificador.
     *
     * @param id Identificador de la bandera a eliminar.
     * @return Código 204 (sin contenido) tras la eliminación exitosa.
     */
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> eliminar(@PathVariable Long id) {
        log.info("REST: Solicitud para eliminar bandera con ID: {}", id);
        featureService.eliminar(id);
        return ResponseEntity.noContent().build();
    }

    /**
     * Evalúa un Feature Flag según el contexto de usuario provisto.
     *
     * @param contexto Contexto con la información del usuario y del flag.
     * @return Un objeto RespuestaEvaluacion indicando si la característica está activa.
     */
    @PostMapping("/evaluar")
    public ResponseEntity<?> evaluarFlag(@RequestBody ContextoUsuario contexto) {
        log.info("REST: Solicitud de evaluación para el flag: {}",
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
