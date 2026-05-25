# Plan de Ejecución por Fases: Prototipo Funcional FeatureFlux

## Fase 1: Acondicionamiento del Entorno (Restricciones de Hardware y Offline)
**Objetivo:** Garantizar la ejecución fluida respetando el límite de 8GB de RAM (manteniendo VS Code, Edge y Docker) y asegurar el funcionamiento estricto sin conexión a internet para la presentación.

* **Optimización de Docker (Exclusivo PostgreSQL):**
    * Modificar `docker-compose.yml` para limitar la memoria del contenedor de la base de datos a un máximo de 1.2GB.
    * Implementar directivas: `deploy.resources.limits.memory: 1024M` y `cpus: '0.5'`.
    * Asegurar que Docker se utilice *únicamente* para la base de datos para no saturar el sistema.
* **Ajuste del Backend (Spring Boot):**
    * Limitar la memoria asignada a la JVM para evitar picos de consumo.
    * Configurar argumentos de ejecución en el entorno: `-Xms256m -Xmx512m`.
* **Aislamiento Offline:**
    * Auditar el dashboard (`index.html`, `sw.js`) y descargar todas las dependencias externas (fuentes, Tailwind CSS, iconos).
    * Servir todos los recursos estáticos localmente directamente desde Spring Boot.

## Fase 2: Desarrollo de la Aplicación Cliente Demo
**Objetivo:** Crear un consumidor real para demostrar la evaluación dinámica de flags en tiempo real.

* **Estructura del Cliente:**
    * Crear directorio `demo-app` independiente.
    * Construir una UI minimalista (HTML5, Vanilla JS) simulando un entorno de usuario.
* **Integración con el Motor de Evaluación:**
    * Implementar script JS para realizar `POST` a `http://localhost:8080/api/flags/evaluar`.
    * Definir un payload simulado con el contexto del usuario (ej. `usuarioId`, `pais`, `rol`).
* **Implementación de Casos de Uso (Banderas):**
    * *Booleano:* Alternar la visibilidad de un elemento del DOM dependiendo de la respuesta del flag.
    * *Rol:* Habilitar una función bloqueada solo si el rol del contexto evaluado coincide.
    * *Rollout Porcentual:* Modificar el layout general demostrando la consistencia del algoritmo SHA-256 determinista.

## Fase 3: Telemetría y Métricas Reales
**Objetivo:** Reemplazar los datos simulados del dashboard por estadísticas genuinas generadas por las interacciones de la Demo.

* **Modelo de Datos y Persistencia:**
    * Crear entidad `EvaluacionLog` (clave del flag, timestamp, resultado, tiempo de procesamiento).
* **Lógica Asíncrona:**
    * Implementar inserción `@Async` en `FeatureService` durante la ruta `/evaluar` para evitar añadir latencia a la respuesta.
* **Endpoints y Actualización del Dashboard:**
    * Crear `GET /api/metrics/summary` para retornar agregaciones reales (evaluaciones en las últimas 24h, tasa de aciertos de Caffeine).
    * Actualizar `fetch()` en la pestaña "Métricas" del dashboard para consumir este nuevo endpoint de forma dinámica.

## Fase 4: Capa de Seguridad Básica
**Objetivo:** Demostrar la separación lógica y de acceso entre la administración de FeatureFlux y el consumo público.

* **Interceptor de API Key:**
    * Implementar `HandlerInterceptor` en Spring Boot.
    * Requerir un header `X-API-Key` para todas las rutas de gestión (`/api/flags` GET, POST, PUT, DELETE).
    * Mantener estrictamente público el endpoint de evaluación (`/api/flags/evaluar`).
* **Adaptación Frontend (Dashboard):**
    * Añadir sección de configuración en el dashboard para guardar el API Key en `localStorage`.
    * Modificar las peticiones del CRUD para incluir automáticamente el header de autorización.

## Fase 5: Preparación Final de la Defensa Académica
**Objetivo:** Consolidar el proyecto funcional y preparar el material de soporte bajo normas APA.

* **Guión de Demostración Práctica:**
    1.  Iniciar BD (Docker restringido), backend y servir dashboard + demo.
    2.  Mostrar el bajo consumo de recursos en el administrador de tareas.
    3.  Desconectar la red Wi-Fi para validar el funcionamiento offline del Service Worker.
    4.  Modificar un flag en el Dashboard y visualizar el cambio en tiempo real en la Demo.
    5.  Revisar métricas para evidenciar el registro en base de datos.
* **Documentación Técnica (Formato APA):**
    * Justificación del uso de la evaluación en cascada y del hashing determinista.
    * Diagrama de arquitectura lógica (Caffeine, JPA, PostgreSQL).
    * Explicación formal de los límites de hardware implementados y su impacto en el rendimiento.