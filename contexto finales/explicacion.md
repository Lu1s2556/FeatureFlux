# FeatureFlux v2: Arquitectura y Evolución

Este documento resume las decisiones técnicas y la evolución de FeatureFlux para resolver los desafíos de escalabilidad y las restricciones de hardware impuestas (laptop de 8GB de RAM), garantizando su viabilidad técnica como herramienta de nivel empresarial.

## 1. Arquitectura Híbrida: Desarrollo vs Producción
Para evitar que el entorno de desarrollo colapse por falta de RAM, hemos desacoplado la ejecución local de la contenerización total:

*   **Desarrollo Local:** La base de datos (PostgreSQL) corre en Docker, pero la aplicación Spring Boot se compila y ejecuta nativamente en el host usando el *Maven Wrapper* (`./mvnw spring-boot:run`). Esto evita la sobrecarga de la JVM dentro de un contenedor Docker en máquinas limitadas.
*   **Distribución CI/CD:** Se introdujo un `Dockerfile` multietapa optimizado. Este artefacto es estricto con la memoria (`-Xms128m -Xmx384m`) y se utiliza únicamente para despliegues automatizados en servidores de nube (ej. AWS ECS o Kubernetes).

## 2. Optimizaciones Críticas (Backend)
*   **HikariCP Tuning:** Se ha restringido agresivamente el pool de conexiones a la base de datos PostgreSQL (`maximum-pool-size=3`). Esto minimiza drásticamente el consumo de memoria residente, adaptándose a los 8GB disponibles en desarrollo.
*   **Telemetría No Bloqueante (Buffer en Memoria):** El backend ya no inserta métricas en la base de datos por cada evaluación. Las acumula en un `ConcurrentHashMap` en memoria y las vuelca periódicamente (`FeatureMetricsService`). Para presentaciones, este volcado ocurre cada 10 segundos, logrando reactividad; en producción, se ajustaría a 60+ segundos.

## 3. El Motor Multi-Entorno y Config-as-Code
*   **Separación DEV, QA, PROD:** Se introdujo la entidad `FlagEnvironmentState`. Un mismo Feature Flag mantiene estados independientes (ON/OFF y reglas) por entorno.
*   **Exportación / Importación (JSON):** Se implementó soporte completo para Config-as-Code. Ahora es posible exportar el estado del sistema en un JSON, versionarlo en un repositorio Git, e importarlo para aplicar las configuraciones de manera idempotente.

## 4. FeatureFlux SDK JS: Universal y Resiliente
Se ha construido un `featureflux-sdk.js` agnóstico que puede inyectarse en cualquier SPA (React, Vue) o web estática (como Flux-Mart).

*   **Evaluación Local (SHA-256):** El SDK descarga toda la configuración (*Bootstrap*) al iniciar y evalúa los contextos localmente en el navegador usando un algoritmo SHA-256 idéntico al de Java. Esto logra latencia cero por evaluación.
*   **Fail-safe (Fallback):** Si el backend no responde, el SDK activa un mecanismo de resiliencia leyendo una caché de `localStorage` o aplicando un árbol de configuraciones por defecto predecible.
*   **Realtividad (SSE):** El cliente mantiene un canal abierto mediante Server-Sent Events. Cuando el panel de control cambia un flag, el servidor emite el evento, y el SDK recarga sus reglas e invoca los *callbacks* en el frontend para actualizar la UI al instante.

## 5. Panel de Control y Auditoría
El Dashboard (`Flux control`) dejó de ser un simple CRUD:
*   **Registro de Auditoría:** Toda mutación de estado queda grabada (`AuditLog`), permitiendo responder a *¿Quién cambió esto y cuándo?*.
*   **Sandbox de Diagnóstico:** Permite introducir un contexto de usuario (ID, Rol, País) y evaluar un flag en seco. Muestra el detalle paso a paso de por qué un flag resultó activado o no.
