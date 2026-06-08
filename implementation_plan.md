# Plan de Implementación Detallado para FeatureFlux

Este documento describe el plan maestro detallado para evolucionar el proyecto **FeatureFlux** de una herramienta de desarrollo puramente local a una plataforma de Feature Flags robusta, altamente escalable, con versionamiento git, métricas en tiempo real y capacidad de integración universal mediante un SDK JS modular.

---

## 1. Arquitectura y Escalabilidad a Servidor
Para asegurar que el sistema pueda desplegarse en la nube (AWS, GCP, Heroku o Kubernetes) en el futuro, manteniendo la facilidad de ejecución local, se estructurarán las siguientes modificaciones arquitectónicas.

### 1.1. Configuración Basada en Entorno (Environment-driven Config)
*   **Problema actual:** Conexiones y URLs cableadas en `application.properties` y código.
*   **Solución:** Migrar a variables de entorno con valores por defecto locales (patrón *Spring Boot externalized configuration*).
*   **Acción:** Reconfigurar `backend/src/main/resources/application.properties` para soportar:
    ```properties
    spring.application.name=featureflux
    server.port=${PORT:9091}
    spring.datasource.url=${SPRING_DATASOURCE_URL:jdbc:postgresql://localhost:5432/featureflux}
    spring.datasource.username=${SPRING_DATASOURCE_USERNAME:postgres}
    spring.datasource.password=${SPRING_DATASOURCE_PASSWORD:postgres}
    spring.datasource.driver-class-name=org.postgresql.Driver
    spring.jpa.database-platform=org.hibernate.dialect.PostgreSQLDialect
    spring.jpa.hibernate.ddl-auto=update
    spring.jpa.show-sql=true
    ```

### 1.2. Contenedorización Multietapa (Multi-stage Docker)
*   **Objetivo:** Permitir compilar y empaquetar en la nube sin requerir Maven instalado localmente en el servidor de CI/CD.
*   **Nuevo archivo:** `backend/Dockerfile` utilizando una etapa de compilación (`maven:3.9-eclipse-temurin-21`) y una de ejecución reducida (`eclipse-temurin:21-jre-alpine`).

### 1.3. Seguridad y CORS Dinámico
*   **Objetivo:** Permitir que múltiples webs de producción accedan al API de evaluación de flags, pero protegiendo los endpoints administrativos (`/api/flags` para lectura/escritura).
*   **Solución:** 
    *   Configurar Spring Security para exigir un token de API o credenciales de administrador (Basic Auth / JWT) para endpoints administrativos.
    *   El endpoint de evaluación `/api/flags/evaluar` y el nuevo `/api/flags/sdk/config` deben ser públicos y soportar orígenes permitidos configurables por base de datos o variables de entorno.

---

## 2. Ajustes al Dashboard (Flux Control) para Producción
El dashboard actual simula ciertos datos y carece de controles corporativos. Lo transformaremos en una herramienta funcional y lista para producción.

### 2.1. Gestión Multientorno Real (Real Multi-environment)
*   **Problema actual:** La tabla comparativa en la vista de entornos simula valores deterministas estáticos.
*   **Solución:** 
    *   Evolucionar la base de datos para que las flags no tengan un único estado `activo`, sino que pertenezcan a entornos independientes o tengan estados mapeados por entorno.
    *   **Modelo de datos expandido:**
        ```java
        @Entity
        @Table(name = "flag_environment_state")
        public class FlagEnvironmentState {
            @Id 
            @GeneratedValue(strategy = GenerationType.IDENTITY)
            private Long id;

            @ManyToOne
            @JoinColumn(name = "flag_id", nullable = false)
            private FeatureFlag flag;

            @Column(nullable = false, length = 20)
            private String environment; // "DEV", "QA", "PROD"

            @Column(nullable = false)
            private boolean activo;

            @Column(nullable = false, length = 50)
            private String estrategia; // global, porcentual, usuarios

            @Column(name = "porcentaje_rollout")
            private Integer porcentajeRollout;

            @Column(name = "regla_pais", length = 250)
            private String reglaPais;

            @Column(name = "regla_rol", length = 250)
            private String reglaRol;
        }
        ```
    *   Actualizar el dashboard para permitir cambiar de entorno (DEV/QA/PROD) en la barra superior y guardar configuraciones específicas por entorno.

### 2.2. Registro de Auditoría (Audit Logs)
*   **Objetivo:** Mantener registro de *quién*, *cuándo* y *qué* cambió en cada flag (crucial en producción para depurar caídas del sistema).
*   **Acción:** 
    *   Crear la entidad `AuditLog` en el backend.
    *   Implementar un Listener JPA (`@PostPersist`, `@PostUpdate`, `@PostRemove`) para registrar automáticamente las mutaciones.
    *   Añadir una nueva pestaña **Auditoría** en el sidebar del Dashboard para visualizar este historial.

### 2.3. Sandbox de Diagnóstico y Pruebas
*   **Objetivo:** Permitir que los desarrolladores simulen usuarios reales en el dashboard para diagnosticar por qué un flag se evalúa a `true` o `false`.
*   **Acción:** Crear una sección interactiva en el panel donde se introduce el ID de un flag, el ID de usuario ficticio, el país y el rol, y ver paso a paso las reglas evaluadas (ej. "Cumple país MX -> Pasa al filtro de rol -> Falla por Rol BETA_TESTER").

---

## 3. Manejo de Versiones para Feature Flags (Local y Git)
Un desafío constante es mantener la consistencia entre el código base en Git y el estado de la base de datos de Feature Flags.

### 3.1. Sincronización Local / Git mediante Config-as-Code
*   **Flujo Propuesto:**
    *   Permitir la exportación automática del estado de las flags a un archivo JSON o YAML (ej: `featureflux-config.json`) en el directorio raíz del proyecto.
    *   En el backend, añadir una opción de "Importar desde Archivo" y "Exportar a Archivo".
    *   El archivo JSON se versiona en Git junto con los commits del código.
    *   **Integración en CI/CD / Startup:** Al levantar la app en desarrollo o producción, Spring Boot puede sincronizar la base de datos con el archivo `featureflux-config.json` si detecta cambios o si está configurado en modo `import-on-startup`.

### 3.2. Git Branching e Inyecciones de Override
*   **Objetivo:** Evitar que un desarrollador afecte la base de datos local compartida o ensucie el ambiente de desarrollo de otros al probar una funcionalidad específica.
*   **Solución:** 
    *   Habilitar un sistema de **Local Override** en el SDK del navegador usando `localStorage`. 
    *   Si existe la clave `featureflux_override_mi-nueva-feature = true` en `localStorage`, el SDK la usará directamente sin consultar al servidor.
    *   Diseñar una interfaz oculta de desarrollo (DevTools widget) en las aplicaciones cliente para activar y desactivar estos overrides rápidamente.

---

## 4. Gestión de Estadísticas y Telemetría
Para medir el impacto de las flags, el sistema debe recolectar la cantidad de solicitudes y activaciones de forma eficiente sin saturar la base de datos.

### 4.1. Recolección Eficiente de Telemetría (Buffer en Memoria)
*   **Estrategia:** En lugar de guardar un registro de base de datos por cada evaluación (lo cual arruinaría el rendimiento), el backend mantendrá un contador concurrente en memoria (`ConcurrentHashMap` o caché Caffeine).
*   **Agregación Temporal:** Cada 1 minuto (programado vía `@Scheduled` en Spring Boot), se volcarán estas agregaciones a la tabla `FlagMetrics` en base de datos.
*   **Esquema de Tabla:**
    ```sql
    CREATE TABLE flag_metrics (
        id BIGSERIAL PRIMARY KEY,
        flag_clave VARCHAR(100) NOT NULL,
        entorno VARCHAR(10) NOT NULL,
        fecha_hora TIMESTAMP NOT NULL,
        evaluaciones BIGINT NOT NULL,
        activaciones BIGINT NOT NULL
    );
    ```

### 4.2. Visualización en Tiempo Real en el Dashboard
*   **Acción:** 
    *   Crear endpoints en `FeatureController` para obtener datos agregados por flag en las últimas 24h, 7 días o 30 días.
    *   En la pestaña **Métricas de Uso** del Dashboard, reemplazar la tabla simulada actual por gráficos reales e interactivos (usando una librería ligera y estilizada como Chart.js o gráficos SVG dinámicos en Vanilla JS).

---

## 5. SDK Universal de Feature Flags (Web SDK)
Para que FeatureFlux pueda integrarse en **cualquier** sitio web o SPA de forma sencilla, diseñaremos un script SDK cliente reutilizable.

### 5.1. Arquitectura de `featureflux-sdk.js`
*   **Características del SDK:**
    *   **Inicialización:** `FeatureFlux.init(config)` configurando URL base, clave de cliente (Client Key), entorno actual y contexto por defecto.
    *   **Evaluación Local (Bootstrap):** Al iniciar, el SDK realiza una única consulta HTTP `GET /api/flags/sdk/config?env=DEV` y obtiene la configuración de todos los flags activos del entorno. Esto evita peticiones REST por cada flag evaluado en el código, logrando latencia de **0 ms** en las evaluaciones subsecuentes.
    *   **Evaluación síncrona:** `FeatureFlux.isEnabled('clave-flag', contextoUsuarioOverride)` calcula el estado del flag aplicando la lógica de hash SHA-256 en JS localmente.
    *   **Sincronización en tiempo real (SSE / Server-Sent Events):** El SDK abre una conexión SSE con el backend. Cuando un administrador cambia un flag en el Dashboard, el backend notifica a todos los clientes conectados y el SDK actualiza su caché local al instante sin refrescar la página.
    *   **Encolamiento de Telemetría:** El SDK acumula las evaluaciones locales en memoria y envía reportes por lotes (ej. cada 10 evaluaciones o cada 30 segundos) al backend de telemetría usando `navigator.sendBeacon` o `fetch` asíncrono en segundo plano.

---

## 6. Integración y Pruebas en Flux-Mart
Flux-Mart es nuestra web de demostración. Reemplazaremos los flags estáticos por integraciones dinámicas usando el nuevo SDK.

### 6.1. Integración en `Flux-mart/index.html` y `app.js`
*   **Acción 1:** Importar el SDK universal:
    ```html
    <script src="../featureflux-sdk.js"></script>
    ```
*   **Acción 2:** Inicializar el SDK al cargar la página:
    ```javascript
    await FeatureFlux.init({
        baseUrl: 'http://localhost:9091',
        clientKey: 'sdk_fluxmart_key_123',
        entorno: 'DEV',
        contexto: {
            usuarioId: obtenerOgenerarUsuarioId(),
            pais: 'MX',
            rol: 'BETA_TESTER'
        }
    });
    ```
*   **Acción 3:** Reemplazar el objeto `FeatureFlags` estático de Flux-Mart con evaluaciones dinámicas:
    ```javascript
    const FeatureFlags = {
        showDiscountBanner: FeatureFlux.isEnabled('showDiscountBanner'),
        enableQuickBuy: FeatureFlux.isEnabled('enableQuickBuy'),
        useDarkTheme: FeatureFlux.isEnabled('useDarkTheme'),
        showNewProductBadge: FeatureFlux.isEnabled('showNewProductBadge'),
        enableGlassmorphism: FeatureFlux.isEnabled('enableGlassmorphism'),
        showFloatingSupport: FeatureFlux.isEnabled('showFloatingSupport'),
        inventoryStatus: FeatureFlux.isEnabled('inventoryStatus'),
        compactMode: FeatureFlux.isEnabled('compactMode')
    };
    ```

### 6.2. Widget de Simulación de Usuario en Flux-Mart
*   Para probar el sistema sin cambiar código, añadiremos un pequeño panel flotante colapsable a un costado de la página de **Flux-Mart** (visible solo en desarrollo).
*   Este panel tendrá campos para:
    *   Cambiar de Usuario ID (ej. cambiar para ver el rollout porcentual en acción).
    *   Cambiar de País (selector MX, ES, CO, etc.).
    *   Cambiar de Rol (ADMIN, GUEST, BETA_TESTER).
*   Al cambiar un valor, se actualizará el contexto del SDK (`FeatureFlux.setContext(...)`), se reevaluarán los flags y se volverá a ejecutar `aplicarFlags()` de forma reactiva instantánea.

---

## 7. Plan de Trabajo Paso a Paso

```mermaid
graph TD
    A[Paso 1: Configuración & Dockerización Scalable] --> B[Paso 2: Backend Multi-entorno & Auditoría]
    B --> C[Paso 3: Sistema de Telemetría Backend]
    C --> D[Paso 4: Creación del SDK Universal JS]
    D --> E[Paso 5: Mejoras en Dashboard Flux Control]
    E --> F[Paso 6: Integración & Simulador en Flux-Mart]
```

### Paso 1: Configuración Escalable, Docker y Base de Datos
1. Configurar variables de entorno y soporte de perfiles (`application-dev.properties`, `application-prod.properties`).
2. Diseñar el `Dockerfile` multietapa en el backend.
3. Modificar `docker-compose.yml` para soportar volumen de persistencia y opcionalmente un contenedor para la base de datos de producción replicada en local.

### Paso 2: Modelo de Base de Datos y Lógica Multientorno
1. Modificar entidades JPA (`FeatureFlag` y nueva `FlagEnvironmentState`) para modelar estados separados por entornos.
2. Adaptar `FeatureService.java` y `FeatureController.java` para que lean y guarden la información estructurada por entorno.
3. Desarrollar endpoints para exportación (`GET /api/flags/export`) e importación (`POST /api/flags/import`) de JSON, facilitando el control de versiones en Git.
4. Implementar listener de auditoría JPA para poblar la tabla `audit_log`.

### Paso 3: Motor de Telemetría (Backend)
1. Crear el esquema y repositorio de `FlagMetrics`.
2. Implementar un buffer de métricas concurrente en memoria (`FeatureMetricsService`) y una tarea programada (`@Scheduled`) para consolidar las métricas de uso cada minuto.
3. Diseñar endpoints para servir estadísticas de uso agregadas en periodos de tiempo.

### Paso 4: Creación del SDK Universal (`featureflux-sdk.js`)
1. Crear el archivo de script en `static/featureflux-sdk.js`.
2. Implementar cifrado/hashing SHA-256 en Vanilla JS para que el cálculo porcentual sea determinista e idéntico al del backend.
3. Diseñar la lógica de precarga rápida de flags por entorno (`/api/flags/sdk/config`).
4. Implementar soporte de actualización reactiva por SSE (Server-Sent Events) en el SDK y su contraparte en el backend (`/api/flags/sse`).
5. Añadir persistencia y overrides en `localStorage`.

### Paso 5: Rediseño Premium del Dashboard (Flux Control)
1. Conectar las vistas de **Entornos** y **Configuración** con las APIs reales creadas.
2. Diseñar una interfaz estilizada con gráficos reales para la sección de **Métricas de Uso**.
3. Implementar la interfaz de **Logs de Auditoría** y el **Sandbox de Diagnóstico**.
4. Mejorar la estética con transiciones fluidas, tipografía premium e indicadores interactivos.

### Paso 6: Conexión Real de Flux-Mart
1. Integrar el script SDK en la tienda Flux-Mart.
2. Inyectar el widget simulador de contexto en la esquina inferior de Flux-Mart.
3. Probar y documentar cómo los cambios de flags en el dashboard se reflejan en tiempo real en la tienda.

---

## 8. Plan de Verificación

### Pruebas Automatizadas
*   Crear pruebas unitarias en `FeatureServiceTest.java` validando las reglas de segmentación y rollout con diferentes combinaciones de entorno.
*   Probar el endpoint de importación/exportación JSON con casos de claves duplicadas y datos corruptos.

### Pruebas Manuales
1. Cambiar un flag en el Dashboard para el entorno `DEV` y confirmar que Flux-Mart reacciona al instante sin recargar (vía SSE).
2. Simular 1000 solicitudes de evaluación de flags y verificar que el buffer en memoria consolida correctamente las estadísticas en la base de datos sin degradar el tiempo de respuesta.
3. Cambiar de contexto (país/rol) en el widget de simulación de Flux-Mart y verificar que se activan/desactivan las funciones estéticas y lógicas de la tienda.
