package com.luisrojas.featureflux.service;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

import org.eclipse.jgit.api.Git;
import org.eclipse.jgit.api.ListBranchCommand;
import org.eclipse.jgit.api.errors.GitAPIException;
import org.eclipse.jgit.lib.Ref;
import org.eclipse.jgit.transport.UsernamePasswordCredentialsProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.luisrojas.featureflux.model.Workspace;
import com.luisrojas.featureflux.repository.WorkspaceRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Servicio para interactuar con repositorios Git (remotos o locales).
 * Utiliza Eclipse JGit (implementación 100% Java de Git) para:
 * - Clonar repositorios desde URL (http/https/file)
 * - Listar ramas disponibles
 * - Cambiar de rama (checkout)
 * - Leer archivos del repositorio clonado
 *
 * Soporta el protocolo file:// para demos offline:
 *   file:///C:/Users/dev/mi-repo-prueba
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class GitProviderService {

    private final WorkspaceRepository workspaceRepository;

    /** Directorio base para almacenar clones temporales de repositorios. */
    private static final String CLONES_DIR = System.getProperty("java.io.tmpdir") + "/featureflux-clones";

    /**
     * Crea un workspace GIT clonando el repositorio indicado.
     * Soporta URLs remotas (https://github.com/...) y locales (file:///C:/...).
     *
     * @param nombre    Nombre amigable del workspace.
     * @param repoUrl   URL del repositorio Git.
     * @return El workspace creado.
     */
    @Transactional
    public Workspace crearWorkspaceGit(String nombre, String repoUrl) {
        // Crear directorio de clones si no existe
        File clonesBase = new File(CLONES_DIR);
        if (!clonesBase.exists()) {
            clonesBase.mkdirs();
        }

        // Generar un nombre de carpeta único para el clon
        String carpetaClon = nombre.replaceAll("[^a-zA-Z0-9_-]", "_") + "_" + System.currentTimeMillis();
        File directorioDestino = new File(clonesBase, carpetaClon);

        try {
            log.info("Clonando repositorio: {} -> {}", repoUrl, directorioDestino.getAbsolutePath());

            Git git = Git.cloneRepository()
                    .setURI(repoUrl)
                    .setDirectory(directorioDestino)
                    .setCloneAllBranches(true)
                    .call();

            // Obtener la rama activa por defecto
            String ramaActiva = git.getRepository().getBranch();
            git.close();

            Workspace ws = new Workspace();
            ws.setNombre(nombre);
            ws.setTipo("GIT");
            ws.setRutaOrigen(repoUrl);
            ws.setRutaClonLocal(directorioDestino.getAbsolutePath());
            ws.setRamaActiva(ramaActiva);
            ws.setUltimaSincronizacion(LocalDateTime.now());

            log.info("Workspace GIT creado: '{}', rama activa: '{}'", nombre, ramaActiva);
            return workspaceRepository.save(ws);

        } catch (GitAPIException | IOException e) {
            // Limpiar el directorio si el clon falla
            if (directorioDestino.exists()) {
                eliminarDirectorioRecursivo(directorioDestino);
            }
            log.error("Error al clonar repositorio: {}", e.getMessage());
            throw new RuntimeException("Error al clonar repositorio: " + e.getMessage(), e);
        }
    }

    /**
     * Lista las ramas disponibles de un workspace GIT.
     * Retorna tanto ramas locales como remotas (filtradas a nombre limpio).
     *
     * @param workspaceId ID del workspace.
     * @return Lista de nombres de ramas.
     */
    public List<Map<String, Object>> listarRamas(Long workspaceId) {
        Workspace ws = obtenerWorkspaceGit(workspaceId);
        File dir = new File(ws.getRutaClonLocal());

        try {
            Git git = Git.open(dir);
            List<Ref> ramas = git.branchList()
                    .setListMode(ListBranchCommand.ListMode.ALL)
                    .call();

            List<Map<String, Object>> resultado = new ArrayList<>();
            Set<String> nombresVistos = new HashSet<>();

            for (Ref ref : ramas) {
                String nombreCompleto = ref.getName();
                String nombreCorto = extraerNombreRama(nombreCompleto);

                if (nombreCorto != null && nombresVistos.add(nombreCorto)) {
                    Map<String, Object> ramaInfo = new LinkedHashMap<>();
                    ramaInfo.put("nombre", nombreCorto);
                    ramaInfo.put("refCompleta", nombreCompleto);
                    ramaInfo.put("esActiva", nombreCorto.equals(ws.getRamaActiva()));
                    ramaInfo.put("esRemota", nombreCompleto.startsWith("refs/remotes/"));
                    resultado.add(ramaInfo);
                }
            }

            git.close();
            return resultado;

        } catch (IOException | GitAPIException e) {
            log.error("Error al listar ramas: {}", e.getMessage());
            throw new RuntimeException("Error al listar ramas: " + e.getMessage(), e);
        }
    }

    /**
     * Cambia la rama activa del workspace GIT (checkout).
     *
     * @param workspaceId ID del workspace.
     * @param nombreRama  Nombre de la rama a activar.
     */
    @Transactional
    public void cambiarRama(Long workspaceId, String nombreRama) {
        Workspace ws = obtenerWorkspaceGit(workspaceId);
        File dir = new File(ws.getRutaClonLocal());

        try {
            Git git = Git.open(dir);

            // Verificar si la rama es local o remota
            List<Ref> ramasLocales = git.branchList().call();
            boolean esLocal = ramasLocales.stream()
                    .anyMatch(r -> r.getName().equals("refs/heads/" + nombreRama));

            if (esLocal) {
                git.checkout()
                        .setName(nombreRama)
                        .call();
            } else {
                // Crear rama local desde la remota
                git.checkout()
                        .setCreateBranch(true)
                        .setName(nombreRama)
                        .setStartPoint("origin/" + nombreRama)
                        .call();
            }

            ws.setRamaActiva(nombreRama);
            ws.setUltimaSincronizacion(LocalDateTime.now());
            workspaceRepository.save(ws);

            git.close();
            log.info("Workspace '{}' cambió a rama: '{}'", ws.getNombre(), nombreRama);

        } catch (IOException | GitAPIException e) {
            log.error("Error al cambiar de rama: {}", e.getMessage());
            throw new RuntimeException("Error al cambiar de rama: " + e.getMessage(), e);
        }
    }

    /**
     * Lista los archivos del workspace GIT en la rama activa actual.
     * Solo retorna archivos web relevantes.
     */
    public List<Map<String, Object>> listarArchivos(Long workspaceId) {
        Workspace ws = obtenerWorkspaceGit(workspaceId);
        File dir = new File(ws.getRutaClonLocal());

        if (!dir.exists()) {
            return Collections.emptyList();
        }

        try {
            return listarArchivosRecursivo(dir.toPath(), dir.toPath(), 5);
        } catch (IOException e) {
            log.error("Error al listar archivos del workspace GIT: {}", e.getMessage());
            return Collections.emptyList();
        }
    }

    // ── Métodos Internos ───────────────────────────────────────────

    private Workspace obtenerWorkspaceGit(Long workspaceId) {
        Workspace ws = workspaceRepository.findById(workspaceId)
                .orElseThrow(() -> new IllegalArgumentException("Workspace no encontrado: " + workspaceId));
        if (!"GIT".equals(ws.getTipo())) {
            throw new IllegalArgumentException("El workspace no es de tipo GIT");
        }
        return ws;
    }

    /**
     * Extrae el nombre limpio de una referencia Git.
     * "refs/heads/main" -> "main"
     * "refs/remotes/origin/feature-x" -> "feature-x"
     */
    private String extraerNombreRama(String refName) {
        if (refName.startsWith("refs/heads/")) {
            return refName.substring("refs/heads/".length());
        } else if (refName.startsWith("refs/remotes/origin/")) {
            String nombre = refName.substring("refs/remotes/origin/".length());
            if ("HEAD".equals(nombre)) return null;  // Ignorar HEAD remoto
            return nombre;
        }
        return null;
    }

    private List<Map<String, Object>> listarArchivosRecursivo(Path base, Path actual, int maxDepth) throws IOException {
        if (maxDepth <= 0) return Collections.emptyList();

        List<Map<String, Object>> resultado = new ArrayList<>();
        File[] archivos = actual.toFile().listFiles();
        if (archivos == null) return resultado;

        for (File f : archivos) {
            if (f.getName().startsWith(".") || f.getName().equals("node_modules")) continue;

            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("nombre", f.getName());
            entry.put("rutaRelativa", base.relativize(f.toPath()).toString().replace('\\', '/'));
            entry.put("esDirectorio", f.isDirectory());

            if (f.isDirectory()) {
                List<Map<String, Object>> hijos = listarArchivosRecursivo(base, f.toPath(), maxDepth - 1);
                entry.put("hijos", hijos);
            } else {
                entry.put("tamaño", f.length());
            }
            resultado.add(entry);
        }

        return resultado;
    }

    private void eliminarDirectorioRecursivo(File dir) {
        File[] archivos = dir.listFiles();
        if (archivos != null) {
            for (File f : archivos) {
                if (f.isDirectory()) {
                    eliminarDirectorioRecursivo(f);
                } else {
                    f.delete();
                }
            }
        }
        dir.delete();
    }
}
