package com.luisrojas.featureflux.service;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.eclipse.jgit.api.Git;
import org.eclipse.jgit.api.errors.GitAPIException;
import org.eclipse.jgit.lib.PersonIdent;
import org.eclipse.jgit.revwalk.RevCommit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.luisrojas.featureflux.model.Workspace;
import com.luisrojas.featureflux.model.WorkspaceSnapshot;
import com.luisrojas.featureflux.repository.WorkspaceRepository;
import com.luisrojas.featureflux.repository.WorkspaceSnapshotRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Servicio para gestionar espacios de trabajo (proyectos web).
 * Permite explorar el sistema de archivos local, crear/guardar workspaces
 * y manejar versionamiento (snapshots) internamente con JGit.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class WorkspaceService {

    private final WorkspaceRepository workspaceRepository;
    private final WorkspaceSnapshotRepository snapshotRepository;

    /** Nombre del directorio oculto donde se almacena el repositorio de versionamiento. */
    private static final String FLUX_GIT_DIR = ".flux-versions";

    /** Extensiones de archivos web que se rastrean para versionamiento. */
    private static final Set<String> WEB_EXTENSIONS = Set.of(
            ".html", ".htm", ".js", ".css", ".json", ".jsx", ".ts", ".tsx",
            ".vue", ".svelte", ".php", ".xml", ".svg", ".md"
    );

    // ── Exploración de Sistema de Archivos ─────────────────────────

    /**
     * Explora el contenido de un directorio del sistema de archivos.
     * Retorna la lista de archivos y subdirectorios en la ruta especificada.
     *
     * @param rutaAbsoluta Ruta absoluta del directorio a explorar.
     * @return Lista de mapas con información de cada entrada (nombre, ruta, esDirectorio, extension, tamaño).
     */
    public List<Map<String, Object>> explorarDirectorio(String rutaAbsoluta) {
        File dir = new File(rutaAbsoluta);
        if (!dir.exists() || !dir.isDirectory()) {
            throw new IllegalArgumentException("La ruta no existe o no es un directorio: " + rutaAbsoluta);
        }

        File[] children = dir.listFiles();
        if (children == null) {
            return Collections.emptyList();
        }

        return Arrays.stream(children)
                .filter(f -> !f.getName().startsWith("."))  // Ocultar archivos ocultos
                .filter(f -> !f.getName().equals("node_modules"))
                .filter(f -> !f.getName().equals("target"))
                .filter(f -> !f.getName().equals(FLUX_GIT_DIR))
                .sorted((a, b) -> {
                    if (a.isDirectory() != b.isDirectory()) {
                        return a.isDirectory() ? -1 : 1;  // Directorios primero
                    }
                    return a.getName().compareToIgnoreCase(b.getName());
                })
                .map(f -> {
                    Map<String, Object> entry = new LinkedHashMap<>();
                    entry.put("nombre", f.getName());
                    entry.put("ruta", f.getAbsolutePath().replace('\\', '/'));
                    entry.put("esDirectorio", f.isDirectory());
                    if (!f.isDirectory()) {
                        entry.put("tamaño", f.length());
                        String name = f.getName();
                        int dot = name.lastIndexOf('.');
                        entry.put("extension", dot > 0 ? name.substring(dot) : "");
                    } else {
                        // Contar hijos directos para mostrar indicador
                        File[] subFiles = f.listFiles();
                        entry.put("hijos", subFiles != null ? subFiles.length : 0);
                    }
                    return entry;
                })
                .collect(Collectors.toList());
    }

    /**
     * Obtiene las unidades/raíces disponibles del sistema de archivos.
     * En Windows retorna las unidades (C:\, D:\, etc.), en Unix retorna "/".
     */
    public List<Map<String, Object>> obtenerRaices() {
        File[] roots = File.listRoots();
        List<Map<String, Object>> resultado = new ArrayList<>();
        for (File root : roots) {
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("nombre", root.getAbsolutePath());
            entry.put("ruta", root.getAbsolutePath().replace('\\', '/'));
            entry.put("esDirectorio", true);
            resultado.add(entry);
        }
        return resultado;
    }

    // ── CRUD Workspaces ────────────────────────────────────────────

    /**
     * Obtiene todos los workspaces registrados.
     */
    public List<Workspace> obtenerTodos() {
        return workspaceRepository.findAll();
    }

    /**
     * Obtiene un workspace por su ID.
     */
    public Optional<Workspace> obtenerPorId(Long id) {
        return workspaceRepository.findById(id);
    }

    /**
     * Crea un nuevo workspace LOCAL. Inicializa un repositorio Git oculto
     * dentro de la carpeta para manejar el versionamiento.
     */
    @Transactional
    public Workspace crearWorkspaceLocal(String nombre, String rutaCarpeta) {
        File dir = new File(rutaCarpeta);
        if (!dir.exists() || !dir.isDirectory()) {
            throw new IllegalArgumentException("La carpeta no existe: " + rutaCarpeta);
        }

        Workspace ws = new Workspace();
        ws.setNombre(nombre);
        ws.setTipo("LOCAL");
        ws.setRutaOrigen(rutaCarpeta);
        ws = workspaceRepository.save(ws);

        // Inicializar repositorio Git oculto para versionamiento
        inicializarGitInterno(dir);
        log.info("Workspace LOCAL creado: '{}' en {}", nombre, rutaCarpeta);

        return ws;
    }

    /**
     * Elimina un workspace y sus snapshots.
     */
    @Transactional
    public void eliminarWorkspace(Long id) {
        snapshotRepository.findByWorkspaceIdOrderByFechaDesc(id)
                .forEach(s -> snapshotRepository.delete(s));
        workspaceRepository.deleteById(id);
    }

    // ── Versionamiento (Snapshots con Git) ─────────────────────────

    /**
     * Crea un snapshot (versión nombrada) del workspace local actual.
     * Internamente realiza un git add + commit en el repositorio oculto.
     *
     * @param workspaceId ID del workspace.
     * @param nombreVersion Nombre de la versión (ej. "v1.0-estable").
     * @param descripcion Descripción opcional del snapshot.
     * @return El snapshot creado con su commit hash.
     */
    @Transactional
    public WorkspaceSnapshot crearSnapshot(Long workspaceId, String nombreVersion, String descripcion) {
        Workspace ws = workspaceRepository.findById(workspaceId)
                .orElseThrow(() -> new IllegalArgumentException("Workspace no encontrado: " + workspaceId));

        if (!"LOCAL".equals(ws.getTipo())) {
            throw new IllegalArgumentException("Los snapshots solo se soportan para workspaces locales");
        }

        File dir = new File(ws.getRutaOrigen());
        File gitDir = new File(dir, FLUX_GIT_DIR);

        // Asegurarse de que el repo git existe
        if (!gitDir.exists()) {
            inicializarGitInterno(dir);
        }

        String commitHash;
        try {
            // Usar el directorio .flux-versions como GIT_DIR separado,
            // con work tree apuntando a la carpeta del proyecto
            Git git = Git.open(gitDir);

            // Agregar todos los archivos web relevantes
            agregarArchivosWeb(git, dir);

            // Crear el commit (snapshot)
            RevCommit commit = git.commit()
                    .setMessage(nombreVersion + (descripcion != null ? "\n\n" + descripcion : ""))
                    .setAuthor(new PersonIdent("FeatureFlux", "flux@local"))
                    .setAllowEmpty(true)
                    .call();

            commitHash = commit.getName();
            log.info("Snapshot creado: '{}' (commit: {})", nombreVersion, commitHash.substring(0, 8));

            git.close();
        } catch (IOException | GitAPIException e) {
            log.error("Error al crear snapshot: {}", e.getMessage());
            throw new RuntimeException("Error al crear snapshot: " + e.getMessage(), e);
        }

        WorkspaceSnapshot snapshot = new WorkspaceSnapshot();
        snapshot.setWorkspace(ws);
        snapshot.setNombre(nombreVersion);
        snapshot.setDescripcion(descripcion);
        snapshot.setCommitHash(commitHash);

        ws.setUltimaSincronizacion(LocalDateTime.now());
        workspaceRepository.save(ws);

        return snapshotRepository.save(snapshot);
    }

    /**
     * Obtiene todos los snapshots de un workspace.
     */
    public List<WorkspaceSnapshot> obtenerSnapshots(Long workspaceId) {
        return snapshotRepository.findByWorkspaceIdOrderByFechaDesc(workspaceId);
    }

    // ── Métodos Internos ───────────────────────────────────────────

    /**
     * Inicializa un repositorio Git bare/separado dentro de la carpeta del proyecto
     * para manejar versionamiento sin contaminar la estructura del usuario.
     */
    private void inicializarGitInterno(File directorio) {
        File gitDir = new File(directorio, FLUX_GIT_DIR);
        if (gitDir.exists()) {
            return; // Ya inicializado
        }

        try {
            Git git = Git.init()
                    .setDirectory(gitDir)
                    .call();

            // Crear un archivo .gitignore dentro del directorio de versiones
            Path gitignore = Paths.get(gitDir.getAbsolutePath(), ".gitignore");
            Files.writeString(gitignore, "# FeatureFlux version tracking\n");

            git.add().addFilepattern(".gitignore").call();
            git.commit()
                    .setMessage("Inicialización de versionamiento FeatureFlux")
                    .setAuthor(new PersonIdent("FeatureFlux", "flux@local"))
                    .call();

            git.close();
            log.info("Repositorio de versionamiento inicializado en: {}", gitDir.getAbsolutePath());
        } catch (GitAPIException | IOException e) {
            log.error("Error al inicializar repositorio Git interno: {}", e.getMessage());
            throw new RuntimeException("Error al inicializar versionamiento: " + e.getMessage(), e);
        }
    }

    /**
     * Agrega archivos web relevantes al índice del repositorio Git.
     * Copia los archivos del directorio padre al directorio .flux-versions para el commit.
     */
    private void agregarArchivosWeb(Git git, File dirProyecto) throws IOException, GitAPIException {
        File gitDir = git.getRepository().getWorkTree();
        Path basePath = dirProyecto.toPath();

        // Recorrer el proyecto buscando archivos web
        try (Stream<Path> stream = Files.walk(basePath, 5)) {  // Máximo 5 niveles de profundidad
            List<Path> archivosWeb = stream
                    .filter(Files::isRegularFile)
                    .filter(p -> {
                        String name = p.getFileName().toString().toLowerCase();
                        return WEB_EXTENSIONS.stream().anyMatch(name::endsWith);
                    })
                    .filter(p -> {
                        String pathStr = p.toString();
                        return !pathStr.contains("node_modules")
                                && !pathStr.contains(FLUX_GIT_DIR)
                                && !pathStr.contains(".git" + File.separator);
                    })
                    .collect(Collectors.toList());

            for (Path archivo : archivosWeb) {
                // Crear la ruta relativa desde el proyecto
                Path relativo = basePath.relativize(archivo);
                // Copiar al directorio de versiones manteniendo la estructura
                Path destino = gitDir.toPath().resolve(relativo);
                Files.createDirectories(destino.getParent());
                Files.copy(archivo, destino, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                // Agregar al índice Git
                git.add().addFilepattern(relativo.toString().replace('\\', '/')).call();
            }

            log.debug("Agregados {} archivos web al snapshot", archivosWeb.size());
        }
    }
}
