package com.luisrojas.featureflux.service;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.springframework.stereotype.Service;

import com.luisrojas.featureflux.model.Workspace;
import com.luisrojas.featureflux.repository.WorkspaceRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Servicio de análisis estático de código para detectar usos de Feature Flags
 * e inyectar el SDK de FeatureFlux en archivos HTML.
 *
 * Funcionalidades principales:
 * 1. Escaneo: busca invocaciones de FeatureFlux.isEnabled('clave') en archivos JS/HTML.
 * 2. Inyección: inserta automáticamente el script del SDK y código de inicialización
 *    en archivos HTML seleccionados.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class CodeAnalysisService {

    private final WorkspaceRepository workspaceRepository;

    /** Patrón para detectar FeatureFlux.isEnabled('clave') o FeatureFlux.isEnabled("clave"). */
    private static final Pattern PATRON_FLAG = Pattern.compile(
            "FeatureFlux\\.isEnabled\\(['\"]([^'\"]+)['\"]\\)",
            Pattern.MULTILINE
    );

    /** Extensiones que se escanean para buscar usos de flags. */
    private static final Set<String> EXTENSIONES_ESCANEABLES = Set.of(
            ".html", ".htm", ".js", ".jsx", ".ts", ".tsx", ".vue", ".svelte"
    );

    /**
     * Escanea el workspace buscando todas las invocaciones de Feature Flags.
     * Retorna un mapa con cada archivo que contiene flags y las líneas donde aparecen.
     *
     * @param workspaceId ID del workspace a escanear.
     * @return Lista de resultados con archivos, líneas y claves de flags detectados.
     */
    public List<Map<String, Object>> escanearFlags(Long workspaceId) {
        Workspace ws = workspaceRepository.findById(workspaceId)
                .orElseThrow(() -> new IllegalArgumentException("Workspace no encontrado: " + workspaceId));

        String rutaBase = obtenerRutaEfectiva(ws);
        File dir = new File(rutaBase);
        if (!dir.exists()) {
            return Collections.emptyList();
        }

        List<Map<String, Object>> resultados = new ArrayList<>();

        try (Stream<Path> stream = Files.walk(dir.toPath(), 8)) {
            List<Path> archivos = stream
                    .filter(Files::isRegularFile)
                    .filter(p -> {
                        String name = p.getFileName().toString().toLowerCase();
                        return EXTENSIONES_ESCANEABLES.stream().anyMatch(name::endsWith);
                    })
                    .filter(p -> {
                        String path = p.toString();
                        return !path.contains("node_modules")
                                && !path.contains(".flux-versions")
                                && !path.contains(".git" + File.separator)
                                && !path.contains("featureflux-sdk");  // No escanear el propio SDK
                    })
                    .collect(Collectors.toList());

            for (Path archivo : archivos) {
                List<Map<String, Object>> coincidencias = escanearArchivo(archivo, dir.toPath());
                if (!coincidencias.isEmpty()) {
                    Map<String, Object> resultado = new LinkedHashMap<>();
                    resultado.put("archivo", dir.toPath().relativize(archivo).toString().replace('\\', '/'));
                    resultado.put("rutaAbsoluta", archivo.toString().replace('\\', '/'));
                    resultado.put("coincidencias", coincidencias);
                    resultado.put("totalFlags", coincidencias.size());
                    resultados.add(resultado);
                }
            }
        } catch (IOException e) {
            log.error("Error al escanear workspace: {}", e.getMessage());
            throw new RuntimeException("Error al escanear código: " + e.getMessage(), e);
        }

        log.info("Escaneo completado: {} archivos con flags detectados", resultados.size());
        return resultados;
    }

    /**
     * Obtiene un resumen de todas las claves de flags detectadas en el workspace.
     */
    public Map<String, Object> obtenerResumenFlags(Long workspaceId) {
        List<Map<String, Object>> resultados = escanearFlags(workspaceId);

        // Extraer todas las claves únicas
        Set<String> clavesUnicas = new LinkedHashSet<>();
        int totalOcurrencias = 0;

        for (Map<String, Object> archivo : resultados) {
            @SuppressWarnings("unchecked")
            List<Map<String, Object>> coincidencias = (List<Map<String, Object>>) archivo.get("coincidencias");
            for (Map<String, Object> c : coincidencias) {
                clavesUnicas.add((String) c.get("claveFlag"));
                totalOcurrencias++;
            }
        }

        Map<String, Object> resumen = new LinkedHashMap<>();
        resumen.put("archivosConFlags", resultados.size());
        resumen.put("flagsUnicos", clavesUnicas.size());
        resumen.put("totalOcurrencias", totalOcurrencias);
        resumen.put("claves", clavesUnicas);
        resumen.put("detalle", resultados);

        return resumen;
    }

    /**
     * Inyecta el SDK de FeatureFlux y el código de inicialización en un archivo HTML.
     * Inserta el script justo antes de </body> o al final del archivo.
     *
     * @param workspaceId  ID del workspace.
     * @param rutaRelativa Ruta relativa del archivo HTML dentro del workspace.
     * @param baseUrl      URL base del backend FeatureFlux (ej. "http://localhost:9091").
     * @param entorno      Entorno a configurar (DEV, QA, PROD).
     * @return Mapa con resultado de la inyección.
     */
    public Map<String, Object> inyectarSdk(Long workspaceId, String rutaRelativa, String baseUrl, String entorno) {
        Workspace ws = workspaceRepository.findById(workspaceId)
                .orElseThrow(() -> new IllegalArgumentException("Workspace no encontrado: " + workspaceId));

        String rutaBase = obtenerRutaEfectiva(ws);
        Path archivoPath = Path.of(rutaBase, rutaRelativa);

        if (!Files.exists(archivoPath)) {
            throw new IllegalArgumentException("Archivo no encontrado: " + rutaRelativa);
        }

        String nombreArchivo = archivoPath.getFileName().toString().toLowerCase();
        if (!nombreArchivo.endsWith(".html") && !nombreArchivo.endsWith(".htm")) {
            throw new IllegalArgumentException("Solo se puede inyectar en archivos HTML (.html/.htm)");
        }

        Map<String, Object> resultado = new LinkedHashMap<>();

        try {
            String contenido = Files.readString(archivoPath, StandardCharsets.UTF_8);

            // Verificar si el SDK ya está inyectado
            if (contenido.contains("featureflux-sdk.js") || contenido.contains("FeatureFlux.init")) {
                resultado.put("exito", false);
                resultado.put("mensaje", "El SDK de FeatureFlux ya está presente en este archivo.");
                resultado.put("yaInyectado", true);
                return resultado;
            }

            // Escanear el archivo para detectar flags que necesitan ser evaluados
            List<Map<String, Object>> flagsDetectados = escanearArchivo(archivoPath, Path.of(rutaBase));
            Set<String> clavesFlags = new LinkedHashSet<>();
            for (Map<String, Object> flag : flagsDetectados) {
                clavesFlags.add((String) flag.get("claveFlag"));
            }

            // Generar el snippet de inyección
            String snippet = generarSnippetInyeccion(baseUrl, entorno, clavesFlags);

            // Inyectar antes de </body> o </html>, o al final del archivo
            String contenidoModificado;
            if (contenido.contains("</body>")) {
                contenidoModificado = contenido.replace("</body>", snippet + "\n</body>");
            } else if (contenido.contains("</html>")) {
                contenidoModificado = contenido.replace("</html>", snippet + "\n</html>");
            } else {
                contenidoModificado = contenido + "\n" + snippet;
            }

            // Escribir el archivo modificado
            Files.writeString(archivoPath, contenidoModificado, StandardCharsets.UTF_8);

            resultado.put("exito", true);
            resultado.put("mensaje", "SDK inyectado exitosamente en " + rutaRelativa);
            resultado.put("flagsDetectados", clavesFlags);
            resultado.put("lineasInyectadas", snippet.split("\n").length);

            log.info("SDK inyectado en: {} ({} flags detectados)", rutaRelativa, clavesFlags.size());

        } catch (IOException e) {
            log.error("Error al inyectar SDK: {}", e.getMessage());
            resultado.put("exito", false);
            resultado.put("mensaje", "Error al escribir el archivo: " + e.getMessage());
        }

        return resultado;
    }

    /**
     * Lee el contenido de un archivo del workspace.
     */
    public Map<String, Object> leerArchivo(Long workspaceId, String rutaRelativa) {
        Workspace ws = workspaceRepository.findById(workspaceId)
                .orElseThrow(() -> new IllegalArgumentException("Workspace no encontrado: " + workspaceId));

        String rutaBase = obtenerRutaEfectiva(ws);
        Path archivoPath = Path.of(rutaBase, rutaRelativa);

        Map<String, Object> resultado = new LinkedHashMap<>();
        resultado.put("archivo", rutaRelativa);

        if (!Files.exists(archivoPath) || Files.isDirectory(archivoPath)) {
            resultado.put("error", "Archivo no encontrado");
            return resultado;
        }

        try {
            long tamaño = Files.size(archivoPath);
            if (tamaño > 500_000) {  // Limitar a 500KB
                resultado.put("error", "Archivo demasiado grande para visualizar");
                resultado.put("tamaño", tamaño);
                return resultado;
            }

            String contenido = Files.readString(archivoPath, StandardCharsets.UTF_8);
            resultado.put("contenido", contenido);
            resultado.put("tamaño", tamaño);
            resultado.put("lineas", contenido.split("\n").length);

        } catch (IOException e) {
            resultado.put("error", "Error al leer archivo: " + e.getMessage());
        }

        return resultado;
    }

    // ── Métodos Internos ───────────────────────────────────────────

    /**
     * Escanea un archivo individual buscando llamadas a FeatureFlux.isEnabled().
     */
    private List<Map<String, Object>> escanearArchivo(Path archivo, Path base) {
        List<Map<String, Object>> coincidencias = new ArrayList<>();

        try {
            List<String> lineas = Files.readAllLines(archivo, StandardCharsets.UTF_8);

            for (int i = 0; i < lineas.size(); i++) {
                Matcher matcher = PATRON_FLAG.matcher(lineas.get(i));
                while (matcher.find()) {
                    Map<String, Object> coincidencia = new LinkedHashMap<>();
                    coincidencia.put("linea", i + 1);  // 1-indexed
                    coincidencia.put("claveFlag", matcher.group(1));
                    coincidencia.put("contexto", lineas.get(i).trim());
                    coincidencias.add(coincidencia);
                }
            }
        } catch (IOException e) {
            log.warn("No se pudo leer el archivo para análisis: {}", archivo);
        }

        return coincidencias;
    }

    /**
     * Genera el snippet HTML/JS para inyectar en archivos HTML.
     * Incluye la carga del SDK y el código de inicialización.
     */
    private String generarSnippetInyeccion(String baseUrl, String entorno, Set<String> clavesFlags) {
        StringBuilder sb = new StringBuilder();
        sb.append("\n  <!-- ═══ FeatureFlux SDK (Inyectado automáticamente) ═══ -->\n");
        sb.append("  <script src=\"").append(baseUrl).append("/featureflux-sdk.js\"></script>\n");
        sb.append("  <script>\n");
        sb.append("    // Inicialización del SDK de FeatureFlux\n");
        sb.append("    (async function() {\n");
        sb.append("      await FeatureFlux.init({\n");
        sb.append("        baseUrl: '").append(baseUrl).append("',\n");
        sb.append("        entorno: '").append(entorno).append("',\n");
        sb.append("        contexto: {\n");
        sb.append("          usuarioId: 'user-' + Math.random().toString(36).substr(2, 9),\n");
        sb.append("          pais: 'MX',\n");
        sb.append("          rol: 'USUARIO'\n");
        sb.append("        },\n");
        sb.append("        fallback: {\n");

        // Agregar valores de fallback para cada flag detectado
        for (String clave : clavesFlags) {
            sb.append("          '").append(clave).append("': false,\n");
        }

        sb.append("        }\n");
        sb.append("      });\n");
        sb.append("      console.log('[FeatureFlux] SDK inicializado para ").append(entorno).append("');\n");

        // Agregar listener de cambios para reactividad
        sb.append("\n      // Listener para cambios en tiempo real (SSE)\n");
        sb.append("      FeatureFlux.onChange(function() {\n");
        sb.append("        console.log('[FeatureFlux] Flags actualizados via SSE');\n");
        sb.append("        // Recargar la página o reaplicar los flags\n");
        sb.append("        location.reload();\n");
        sb.append("      });\n");
        sb.append("    })();\n");
        sb.append("  </script>\n");
        sb.append("  <!-- ═══ Fin FeatureFlux SDK ═══ -->");

        return sb.toString();
    }

    /**
     * Obtiene la ruta efectiva del workspace (ruta del clon para GIT, ruta original para LOCAL).
     */
    private String obtenerRutaEfectiva(Workspace ws) {
        if ("GIT".equals(ws.getTipo()) && ws.getRutaClonLocal() != null) {
            return ws.getRutaClonLocal();
        }
        return ws.getRutaOrigen();
    }
}
