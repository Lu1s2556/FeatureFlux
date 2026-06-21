# 🚀 FeatureFlux

![Java](https://img.shields.io/badge/Java-21-orange?style=for-the-badge&logo=openjdk&logoColor=white)
![Spring Boot](https://img.shields.io/badge/Spring_Boot-3.3.1-6DB33F?style=for-the-badge&logo=spring-boot&logoColor=white)
![PostgreSQL](https://img.shields.io/badge/PostgreSQL-16-316192?style=for-the-badge&logo=postgresql&logoColor=white)
![JavaScript](https://img.shields.io/badge/JavaScript-Vanilla-F7DF1E?style=for-the-badge&logo=javascript&logoColor=black)

**FeatureFlux** es una plataforma moderna y ultrarrápida para la gestión de **Feature Flags** (Banderas de Características). Diseñada para ofrecer evaluaciones de latencia cero, sincronización en tiempo real mediante Server-Sent Events (SSE) y segmentación dinámica de usuarios.

Con un enfoque pragmático ("Ponytail Ultra"), FeatureFlux evita la sobreingeniería: los entornos se crean dinámicamente y la integración es tan sencilla como instanciar el SDK con la versión actual de tu app o rama de Git.

---

##  Características Principales

*    **Latencia Cero en Evaluación:** El SDK descarga la configuración inicial de tu entorno en una sola petición HTTP y evalúa todos los flags de forma local e instantánea.
*    **Sincronización en Tiempo Real (SSE):** Cambia el estado de un flag en el dashboard y todos tus clientes web/móviles conectados se actualizarán instantáneamente sin recargar la página.
*    **Segmentación Avanzada:**
    *   **Global:** Activa/Desactiva para todos.
    *   **Porcentual (Canary Releases):** Despliega gradualmente a un 10%, 50%, etc.
    *   **Segmentación Geográfica y por Rol:** Limita funciones solo a usuarios de `MX`, `CO` o solo a roles `ADMIN`.
*    **Entornos Dinámicos:** Olvídate de crear entornos manualmente. El entorno (ej. `v1.2.0`, `feature/login`) se crea mágicamente en cuanto lo inyectas en el SDK o lo buscas en el panel.
*    **Auditoría y Métricas:** Seguimiento de quién activó qué y cuántas veces se evaluó una bandera.

---

##  Stack Tecnológico

*   **Backend:** Java 21, Spring Boot 3.3.1, Spring Data JPA.
*   **Base de Datos:** PostgreSQL (Principal) / H2 (Memoria para Pruebas).
*   **Caché:** Caffeine Cache para optimización de consultas.
*   **Integración Git:** JGit para análisis de repositorios locales y versionado.
*   **Frontend (Admin UI):** Vanilla JavaScript, HTML5, CSS3. Cero dependencias pesadas.

---

## Primeros Pasos

### 1. Levantar la Base de Datos

FeatureFlux utiliza PostgreSQL. Puedes levantar la base de datos fácilmente con Docker:

```bash
docker-compose up -d
```

### 2. Iniciar el Backend (Spring Boot)

Asegúrate de tener Java 21 instalado. Ve al directorio `backend` y ejecuta:

```bash
cd backend
./mvnw spring-boot:run
```
*(El servidor se levantará por defecto en el puerto `9091`)*

### 3. Acceder al Dashboard (Flux Control)

Simplemente abre el archivo estático en tu navegador o levántalo con un servidor web simple (como Live Server):

```bash
# Servido por el mismo backend en:
http://localhost:9091/Flux%20control/index.html
```

---

##  Uso del SDK (JavaScript)

Integrar FeatureFlux en tu aplicación frontend es ridículamente fácil.

```javascript
// 1. Inyecta tu versión, rama de Git o entorno
const entornoActual = 'v1.5.0'; 

// 2. Inicializa el SDK
await FeatureFlux.init({ 
    baseUrl: 'http://localhost:9091/api/flags',
    entorno: entornoActual 
});

// 3. Evalúa instantáneamente
const nuevoCheckout = FeatureFlux.isActive('nuevo-checkout');

if (nuevoCheckout) {
    // Renderizar nuevo componente
} else {
    // Renderizar componente antiguo
}

// 4. (Opcional) Escuchar cambios en tiempo real
FeatureFlux.on('flag-change', () => {
    console.log("¡Los flags se actualizaron desde el servidor!");
    // Re-renderizar UI
});
```

---

##  Arquitectura y Funcionamiento

1. **Bootstrap Initialization:** El SDK hace un `GET` a `/api/flags/sdk/config?env=V1.5.0` al cargar la app.
2. **Local Evaluation:** Las llamadas a `FeatureFlux.isActive()` o `FeatureFlux.evaluate()` ocurren en memoria (0ms latencia). El SDK aplica las reglas de país, rol o hash de porcentaje localmente.
3. **SSE Connection:** Se establece una conexión silenciosa a `/api/flags/sse`. Si un administrador cambia un flag en el Dashboard, el servidor empuja la actualización al SDK, quien actualiza su memoria y dispara el evento `flag-change`.

---

## Licencia

Este proyecto está distribuido bajo la licencia GNU.

---
*Desarrollado con ❤️ y pragmatismo.*
