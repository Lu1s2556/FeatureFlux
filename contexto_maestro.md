# Contexto Maestro: FeatureFlux

## 1. Definición del Proyecto
Sistema de gestión de Feature Flags diseñado para control dinámico de funcionalidades en aplicaciones cliente, optimizado para entornos locales, portafolio profesional y capacidad de funcionamiento offline.

## 2. Restricciones del Sistema
*   **Idioma:** Código, comentarios, logs, excepciones y documentación 100% en Español.
*   **Paradigma:** Clean Code, SOLID, DRY, KISS, patrones de diseño aplicados.
*   **Recursos:** Optimización estricta de memoria (entorno de desarrollo con 8GB RAM).
*   **Persistencia:** Consultas eficientes a PostgreSQL mediante indexación estratégica.
*   **Rendimiento:** Caché en memoria (Caffeine) para mitigar latencia y accesos a DB.

## 3. Arquitectura Tecnológica
*   **Backend:** Java 21 (Amazon Corretto) + Spring Boot 3.x (Spring Web, Spring Data JPA, Caffeine Cache).
*   **Base de Datos:** PostgreSQL corriendo sobre contenedor Docker.
*   **Lógica de Rollout:** Algoritmo determinista basado en Hashing SHA-256 (`SHA256(flag_name + user_id) % 100`).
*   **Frontend/Panel:** Arquitectura SPA (Single Page Application) con HTML5, JavaScript Vanilla y Tailwind CSS, soportada por Service Workers para persistencia offline.

---

## 4. Secuencia de Implementación (Flujo de Trabajo)

### Fase 1: Persistencia e Infraestructura Base
*   [ ] Levantar contenedor Docker para PostgreSQL y configurar `application.yml` en Spring Boot 3.x.
*   [ ] Crear entidad JPA `FeatureFlag.java` con campos: `id`, `nombre`, `descripcion`, `activo` (booleano).
*   [ ] Configurar el repositorio JPA con métodos de búsqueda optimizados por indexación.

### Fase 2: Motor de Evaluación y Caché
*   [ ] Integrar librería Caffeine y configurar anotación `@Cacheable` sobre el servicio de evaluación.
*   [ ] Desarrollar componente de Hashing (`UtilidadHash.java`) para el cálculo de porcentaje de rollout.
*   [ ] Expandir entidad para admitir reglas avanzadas: `reglaPais` y `reglaRol`.
*   [ ] Construir `FeatureService.java` con método principal `evaluarFlag(ContextoUsuario contexto)`.
*   [ ] Exponer endpoints REST en `FeatureController.java` (`POST /api/flags/evaluar`).

### Fase 3: Panel Administrativo SPA & Modo Offline
*   [ ] Maquetar interfaz SPA con Tailwind CSS para el CRUD e interruptores visuales (Toggles).
*   [ ] Consumir API REST desde JS nativo (`fetch`).
*   [ ] Implementar Service Worker (`sw.js`) con estrategia Cache-First para recursos estáticos y fallback local de datos.

### Fase 4: Aplicación Cliente Demo (Tienda Ficticia)
*   [ ] Crear una interfaz web minimalista que simule una tienda virtual.
*   [ ] Conectar la tienda al motor de FeatureFlux mediante peticiones asíncronas.
*   [ ] Configurar 3 variaciones visuales/funcionales basadas en flags: cambio de layout, banners promocionales y despliegue porcentual del chat de soporte.

---

## 5. Requerimiento Inmediato
Generar el código fuente o la lógica arquitectónica correspondiente al paso actual del flujo, priorizando algoritmos optimizados de CPU/RAM y tipado estricto.