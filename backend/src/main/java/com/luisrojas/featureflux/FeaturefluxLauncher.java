package com.luisrojas.featureflux;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.URI;

/**
 * Lanzador para el entorno de desarrollo local.
 * Se encarga de levantar el contenedor de Docker para PostgreSQL
 * y posteriormente iniciar la aplicación de Spring Boot.
 */
public class FeaturefluxLauncher {

    private static final String ARCHIVO_DOCKER_COMPOSE = "docker-compose.yml";
    private static final String HOST_POSTGRES = "localhost";
    private static final int PUERTO_POSTGRES = 5432;
    private static final int INTENTOS_CONEXION = 15;
    private static final int TIEMPO_ESPERA_CONEXION_MS = 1000;
    private static String URL_FRONTEND = null;

    /** Nombre relativo de la carpeta hermana que contiene el proyecto de frontend. */
    private static final String DIRECTORIO_DASHBOARD_RELATIVO = "Flux control/dashboard";
    /** Clave de propiedad de sistema usada para inyectar la ubicación del frontend en Spring. */
    private static final String PROPIEDAD_RUTA_FRONTEND = "frontend.ruta.absoluta";

    public static void main(String[] args) {
        System.out.println("[INICIO] Iniciando el orquestador de desarrollo FeatureFlux...");
        try {
            File raizProyecto = buscarRaizProyecto();
            System.out.println("[INFO] Raíz del proyecto detectada en: " + raizProyecto.getAbsolutePath());

            levantarContenedores(raizProyecto);
            esperarDisponibilidadPostgres();

            resolverRutaFrontendExterno(raizProyecto);

            System.out.println("[INFO] Iniciando la aplicación Spring Boot...");
            FeaturefluxApplication.main(args);

            // Abrir únicamente el index.html empaquetado en este módulo (ignorar dashboards externos)
            File indexStatic = new File(raizProyecto, "backend/src/main/resources/static/Flux control/index.html");
            if (indexStatic.exists()) {
                URL_FRONTEND = indexStatic.toURI().toString();
            } else {
                throw new FileNotFoundException("No se encontró el archivo estático de frontend en: " + indexStatic.getAbsolutePath());
            }
            abrirNavegador(URL_FRONTEND);

        } catch (Exception e) {
            System.err.println("[ERROR] Ocurrió un fallo en el cargador automático: " + e.getMessage());
            e.printStackTrace();
            System.exit(1);
        }
    }

    /**
     * Busca de forma iterativa el directorio raíz del proyecto que contiene el archivo docker-compose.yml.
     */
    private static File buscarRaizProyecto() throws FileNotFoundException {
        File dirActual = new File(System.getProperty("user.dir"));
        for (int i = 0; i < 3; i++) {
            if (dirActual == null) {
                break;
            }
            File dockerCompose = new File(dirActual, ARCHIVO_DOCKER_COMPOSE);
            if (dockerCompose.exists()) {
                return dirActual;
            }
            dirActual = dirActual.getParentFile();
        }
        throw new FileNotFoundException("No se encontró el archivo " + ARCHIVO_DOCKER_COMPOSE + " en la ruta de trabajo actual.");
    }

    /**
     * Levanta los contenedores necesarios usando docker compose.
     */
    private static void levantarContenedores(File raizProyecto) throws IOException, InterruptedException {
        System.out.println("[INFO] Ejecutando Docker Compose...");
        boolean exito = ejecutarComandoDocker(raizProyecto, esWindows()
                ? new String[]{"cmd.exe", "/c", "docker compose up -d"}
                : new String[]{"docker", "compose", "up", "-d"}, "[DOCKER]");

        if (!exito) {
            System.out.println("[ADVERTENCIA] Falló el primer intento de levantar contenedores. Intentando limpiar conflictos de nombre...");
            removerContenedorConflictivo();

            System.out.println("[INFO] Reintentando Docker Compose...");
            exito = ejecutarComandoDocker(raizProyecto, esWindows()
                    ? new String[]{"cmd.exe", "/c", "docker compose up -d"}
                    : new String[]{"docker", "compose", "up", "-d"}, "[DOCKER-REINTENTO]");
        }

        if (!exito) {
            System.out.println("[ADVERTENCIA] Falló 'docker compose'. Intentando con comando alternativo 'docker-compose'...");
            exito = ejecutarComandoDocker(raizProyecto, esWindows()
                    ? new String[]{"cmd.exe", "/c", "docker-compose up -d"}
                    : new String[]{"docker-compose", "up", "-d"}, "[DOCKER-ALT]");

            if (!exito) {
                System.out.println("[ADVERTENCIA] Falló 'docker-compose'. Reintentando tras limpieza...");
                removerContenedorConflictivo();
                exito = ejecutarComandoDocker(raizProyecto, esWindows()
                        ? new String[]{"cmd.exe", "/c", "docker-compose up -d"}
                        : new String[]{"docker-compose", "up", "-d"}, "[DOCKER-ALT-REINTENTO]");
            }
        }

        if (!exito) {
            throw new RuntimeException("No se pudo levantar la base de datos local con Docker. Verifique que Docker Desktop esté en ejecución y no existan conflictos de puertos.");
        }
        System.out.println("[INFO] Docker Compose ejecutado correctamente.");
    }

    /**
     * Remueve de manera forzada el contenedor conflictivo 'featureflux-db' si ya existe y causa problemas.
     */
    private static void removerContenedorConflictivo() {
        try {
            System.out.println("[INFO] Eliminando contenedor conflictivo 'featureflux-db'...");
            String[] comandoLimpieza = esWindows()
                    ? new String[]{"cmd.exe", "/c", "docker rm -f featureflux-db"}
                    : new String[]{"docker", "rm", "-f", "featureflux-db"};

            ProcessBuilder pb = new ProcessBuilder(comandoLimpieza);
            pb.redirectErrorStream(true);
            Process p = pb.start();
            try (var lector = new java.io.BufferedReader(new java.io.InputStreamReader(p.getInputStream()))) {
                String linea;
                while ((linea = lector.readLine()) != null) {
                    System.out.println("[LIMPIEZA] " + linea);
                }
            }
            p.waitFor();
        } catch (Exception e) {
            System.out.println("[ADVERTENCIA] No se pudo realizar la limpieza del contenedor: " + e.getMessage());
        }
    }

    /**
     * Ejecuta un comando de sistema y escribe su salida en consola. Retorna verdadero si tiene éxito.
     */
    private static boolean ejecutarComandoDocker(File directorioTrabajo, String[] comando, String prefijoLogs) {
        try {
            ProcessBuilder builder = new ProcessBuilder(comando);
            builder.directory(directorioTrabajo);
            builder.redirectErrorStream(true);
            Process proceso = builder.start();

            try (var lector = new java.io.BufferedReader(new java.io.InputStreamReader(proceso.getInputStream()))) {
                String linea;
                while ((linea = lector.readLine()) != null) {
                    System.out.println(prefijoLogs + " " + linea);
                }
            }
            return proceso.waitFor() == 0;
        } catch (Exception e) {
            System.out.println("[ADVERTENCIA] Error al ejecutar comando: " + e.getMessage());
            return false;
        }
    }

    /**
     * Verifica que el puerto de PostgreSQL esté listo para recibir conexiones.
     */
    private static void esperarDisponibilidadPostgres() {
        System.out.println("[INFO] Verificando conectividad con PostgreSQL en el puerto " + PUERTO_POSTGRES + "...");
        for (int intento = 1; intento <= INTENTOS_CONEXION; intento++) {
            try (Socket socket = new Socket()) {
                socket.connect(new InetSocketAddress(HOST_POSTGRES, PUERTO_POSTGRES), TIEMPO_ESPERA_CONEXION_MS);
                System.out.println("[INFO] ¡Base de datos PostgreSQL en puerto " + PUERTO_POSTGRES + " lista y aceptando conexiones!");
                return;
            } catch (IOException e) {
                System.out.println(String.format("[INFO] Puerto %d aún no responde (intento %d/%d). Esperando...",
                        PUERTO_POSTGRES, intento, INTENTOS_CONEXION));
                try {
                    Thread.sleep(TIEMPO_ESPERA_CONEXION_MS);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    throw new RuntimeException("La espera de conexión con la base de datos fue interrumpida.", ie);
                }
            }
        }
        System.out.println("[ADVERTENCIA] No se pudo verificar la conexión con PostgreSQL tras " + INTENTOS_CONEXION + " intentos. Procediendo con el inicio...");
    }

    /**
     * Resuelve de forma dinámica la ruta absoluta del directorio de frontend externo
     * (carpeta hermana de la raíz del proyecto) y la registra como propiedad de sistema
     * para que Spring Boot la consuma mediante {@code @Value}.
     *
     * @param raizProyecto directorio raíz de FeatureFlux donde reside docker-compose.yml
     * @throws FileNotFoundException si el directorio del dashboard externo no existe
     */
    private static void resolverRutaFrontendExterno(File raizProyecto) throws FileNotFoundException {
        // El dashboard vive como directorio hermano: .../Proyectos/Flux control/dashboard
        File directorioProyectos = raizProyecto.getParentFile();
        File dirDashboard = new File(directorioProyectos, DIRECTORIO_DASHBOARD_RELATIVO);
        if (!dirDashboard.exists() || !dirDashboard.isDirectory()) {
            System.out.println("[INFO] No se encontró dashboard externo en: " + dirDashboard.getAbsolutePath() + ". Se usará el frontend empaquetado en el módulo backend.");
            return; // No fatal: permitimos continuar con el frontend interno
        }

        // Convertir a URI con formato file:/ compatible con ResourceHandlerRegistry de Spring
        String uriDashboard = dirDashboard.toURI().toString();
        System.setProperty(PROPIEDAD_RUTA_FRONTEND, uriDashboard);
        System.out.println("[INFO] Ruta del dashboard externo registrada: " + uriDashboard);
    }

    /**
     * Retorna verdadero si el sistema operativo detectado es Windows.
     */
    private static boolean esWindows() {
        return System.getProperty("os.name").toLowerCase().contains("win");
    }

    /**
     * Abre de manera automática la dirección especificada en el navegador web por defecto del sistema.
     */
    private static void abrirNavegador(String url) {
        System.out.println("[INFO] Intentando abrir el navegador web por defecto en: " + url);
        try {
            if (java.awt.Desktop.isDesktopSupported() && java.awt.Desktop.getDesktop().isSupported(java.awt.Desktop.Action.BROWSE)) {
                java.awt.Desktop.getDesktop().browse(new URI(url));
                System.out.println("[INFO] El navegador web se abrió de manera exitosa mediante el API de Escritorio.");
                return;
            }
        } catch (Exception e) {
            System.out.println("[INFO] La apertura del navegador vía Escritorio falló. Intentando método alternativo...");
        }

        // Método de respaldo ejecutando comando nativo según el sistema operativo
        try {
            if (esWindows()) {
                new ProcessBuilder("cmd.exe", "/c", "start", url).start();
            } else if (System.getProperty("os.name").toLowerCase().contains("mac")) {
                new ProcessBuilder("open", url).start();
            } else {
                new ProcessBuilder("xdg-open", url).start();
            }
            System.out.println("[INFO] El navegador web se abrió de manera exitosa mediante comando de terminal local.");
        } catch (IOException e) {
            System.err.println("[ERROR] No se pudo abrir el navegador de forma automática: " + e.getMessage());
        }
    }
}
