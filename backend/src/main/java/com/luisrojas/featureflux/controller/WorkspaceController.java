package com.luisrojas.featureflux.controller;

import java.util.*;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import com.luisrojas.featureflux.model.Workspace;
import com.luisrojas.featureflux.model.WorkspaceSnapshot;
import com.luisrojas.featureflux.service.CodeAnalysisService;
import com.luisrojas.featureflux.service.GitProviderService;
import com.luisrojas.featureflux.service.WorkspaceService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Controlador REST para la gestión de espacios de trabajo (Source Code Providers).
 * Expone endpoints para:
 * - Explorar el sistema de archivos local
 * - Crear/listar workspaces (locales y Git)
 * - Manejar snapshots (versionamiento)
 * - Listar ramas Git y cambiar de rama
 * - Escanear código en busca de feature flags
 * - Inyectar el SDK en archivos HTML
 */
@RestController
@RequestMapping("/api/workspace")
@RequiredArgsConstructor
@Slf4j
@CrossOrigin(origins = "*")
public class WorkspaceController {

    private final WorkspaceService workspaceService;
    private final GitProviderService gitProviderService;
    private final CodeAnalysisService codeAnalysisService;

    // ── Exploración de Sistema de Archivos ─────────────────────────

    /**
     * Obtiene las raíces del sistema de archivos (unidades en Windows, "/" en Unix).
     */
    @GetMapping("/fs/roots")
    public ResponseEntity<List<Map<String, Object>>> obtenerRaices() {
        return ResponseEntity.ok(workspaceService.obtenerRaices());
    }

    /**
     * Explora el contenido de un directorio del sistema de archivos.
     * @param ruta Ruta absoluta del directorio a explorar.
     */
    @GetMapping("/fs/browse")
    public ResponseEntity<?> explorarDirectorio(@RequestParam String ruta) {
        try {
            return ResponseEntity.ok(workspaceService.explorarDirectorio(ruta));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    // ── CRUD Workspaces ────────────────────────────────────────────

    /**
     * Obtiene todos los workspaces registrados.
     */
    @GetMapping
    public ResponseEntity<List<Workspace>> listarWorkspaces() {
        return ResponseEntity.ok(workspaceService.obtenerTodos());
    }

    /**
     * Obtiene un workspace por su ID.
     */
    @GetMapping("/{id}")
    public ResponseEntity<?> obtenerWorkspace(@PathVariable Long id) {
        return workspaceService.obtenerPorId(id)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    /**
     * Crea un nuevo workspace LOCAL a partir de una carpeta del sistema.
     * Body esperado: { "nombre": "Mi Proyecto", "ruta": "C:/Users/.../mi-web" }
     */
    @PostMapping("/local")
    public ResponseEntity<?> crearWorkspaceLocal(@RequestBody Map<String, String> datos) {
        try {
            String nombre = datos.get("nombre");
            String ruta = datos.get("ruta");
            if (nombre == null || ruta == null) {
                return ResponseEntity.badRequest()
                        .body(Map.of("error", "Se requieren 'nombre' y 'ruta'"));
            }
            Workspace ws = workspaceService.crearWorkspaceLocal(nombre, ruta);
            return ResponseEntity.status(HttpStatus.CREATED).body(ws);
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    /**
     * Crea un nuevo workspace GIT clonando un repositorio.
     * Body esperado: { "nombre": "Mi Repo", "repoUrl": "https://github.com/..." }
     * Para offline: { "nombre": "Demo Repo", "repoUrl": "file:///C:/repos/demo" }
     */
    @PostMapping("/git")
    public ResponseEntity<?> crearWorkspaceGit(@RequestBody Map<String, String> datos) {
        try {
            String nombre = datos.get("nombre");
            String repoUrl = datos.get("repoUrl");
            if (nombre == null || repoUrl == null) {
                return ResponseEntity.badRequest()
                        .body(Map.of("error", "Se requieren 'nombre' y 'repoUrl'"));
            }
            Workspace ws = gitProviderService.crearWorkspaceGit(nombre, repoUrl);
            return ResponseEntity.status(HttpStatus.CREATED).body(ws);
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    /**
     * Elimina un workspace.
     */
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> eliminarWorkspace(@PathVariable Long id) {
        workspaceService.eliminarWorkspace(id);
        return ResponseEntity.noContent().build();
    }

    // ── Snapshots (Versionamiento) ─────────────────────────────────

    /**
     * Obtiene todos los snapshots de un workspace.
     */
    @GetMapping("/{id}/snapshots")
    public ResponseEntity<List<WorkspaceSnapshot>> listarSnapshots(@PathVariable Long id) {
        return ResponseEntity.ok(workspaceService.obtenerSnapshots(id));
    }

    /**
     * Crea un nuevo snapshot (versión nombrada) de un workspace local.
     * Body esperado: { "nombre": "v1.0-estable", "descripcion": "Versión estable pre-flags" }
     */
    @PostMapping("/{id}/snapshots")
    public ResponseEntity<?> crearSnapshot(@PathVariable Long id, @RequestBody Map<String, String> datos) {
        try {
            String nombre = datos.get("nombre");
            String descripcion = datos.get("descripcion");
            if (nombre == null || nombre.isBlank()) {
                return ResponseEntity.badRequest()
                        .body(Map.of("error", "Se requiere 'nombre' para el snapshot"));
            }
            WorkspaceSnapshot snapshot = workspaceService.crearSnapshot(id, nombre, descripcion);
            return ResponseEntity.status(HttpStatus.CREATED).body(snapshot);
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    // ── Git (Ramas) ────────────────────────────────────────────────

    /**
     * Lista las ramas disponibles de un workspace GIT.
     */
    @GetMapping("/{id}/branches")
    public ResponseEntity<?> listarRamas(@PathVariable Long id) {
        try {
            return ResponseEntity.ok(gitProviderService.listarRamas(id));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    /**
     * Cambia la rama activa de un workspace GIT.
     * Body esperado: { "rama": "feature-nueva" }
     */
    @PostMapping("/{id}/checkout")
    public ResponseEntity<?> cambiarRama(@PathVariable Long id, @RequestBody Map<String, String> datos) {
        try {
            String rama = datos.get("rama");
            if (rama == null || rama.isBlank()) {
                return ResponseEntity.badRequest()
                        .body(Map.of("error", "Se requiere 'rama'"));
            }
            gitProviderService.cambiarRama(id, rama);
            return ResponseEntity.ok(Map.of("mensaje", "Rama cambiada a: " + rama));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    /**
     * Lista archivos del workspace GIT en la rama activa.
     */
    @GetMapping("/{id}/files")
    public ResponseEntity<?> listarArchivosGit(@PathVariable Long id) {
        try {
            return ResponseEntity.ok(gitProviderService.listarArchivos(id));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    // ── Análisis de Código ─────────────────────────────────────────

    /**
     * Escanea el workspace en busca de invocaciones de Feature Flags (FeatureFlux.isEnabled).
     */
    @GetMapping("/{id}/scan")
    public ResponseEntity<?> escanearFlags(@PathVariable Long id) {
        try {
            return ResponseEntity.ok(codeAnalysisService.obtenerResumenFlags(id));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    /**
     * Lee el contenido de un archivo del workspace.
     */
    @GetMapping("/{id}/read")
    public ResponseEntity<?> leerArchivo(@PathVariable Long id, @RequestParam String ruta) {
        try {
            return ResponseEntity.ok(codeAnalysisService.leerArchivo(id, ruta));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    /**
     * Inyecta el SDK de FeatureFlux en un archivo HTML del workspace.
     * Body esperado: {
     *   "rutaRelativa": "index.html",
     *   "baseUrl": "http://localhost:9091",
     *   "entorno": "DEV"
     * }
     */
    @PostMapping("/{id}/inject")
    public ResponseEntity<?> inyectarSdk(@PathVariable Long id, @RequestBody Map<String, String> datos) {
        try {
            String rutaRelativa = datos.get("rutaRelativa");
            String baseUrl = datos.getOrDefault("baseUrl", "http://localhost:9091");
            String entorno = datos.getOrDefault("entorno", "DEV");

            if (rutaRelativa == null || rutaRelativa.isBlank()) {
                return ResponseEntity.badRequest()
                        .body(Map.of("error", "Se requiere 'rutaRelativa' del archivo HTML"));
            }

            Map<String, Object> resultado = codeAnalysisService.inyectarSdk(id, rutaRelativa, baseUrl, entorno);
            return ResponseEntity.ok(resultado);
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }
}
