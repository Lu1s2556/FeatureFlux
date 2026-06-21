# Guía Rápida: FeatureFlux (Estilo Ponytail Ultra 🐎)

Esta guía explica cómo utilizar FeatureFlux ahora que está listo para **producción** de manera dinámica. Olvídate de configuraciones aburridas: los entornos, ramas de Git (branches) o versiones de la aplicación (App Versions) se gestionan dinámicamente y se crean al vuelo.

## 🚀 1. Administrador (Control UI)

La interfaz de control (`Flux control`) es donde configuras las banderas.

1. **Entorno Activo Dinámico:**
   * En la parte superior de la interfaz, verás un campo de texto llamado **"Entorno activo (Branch/App Ver)"**.
   * Escribe la versión de tu app (ej. `v1.2.0`), el nombre de un branch (ej. `feature/checkout`), o un entorno tradicional (ej. `PROD`).
   * Al escribir y cambiar de campo o presionar Enter, se cargarán las configuraciones **específicas para ese entorno**. Si el entorno es nuevo, aparecerán todas las banderas apagadas (vacías) por defecto.

2. **Crear o Editar una Bandera:**
   * Clic en **"+ Nueva Bandera"**. 
   * Asigna una clave (ej. `nuevo-checkout`) y un nombre.
   * **Estrategia:** 
     * **Global:** Aplica a todos por igual (On/Off).
     * **Porcentual:** Selecciona un porcentaje (ej. 50%) para hacer *canary releases*.
     * **Avanzada (País/Rol):** Escribe códigos de país (ej. `MX, CO, ES`) o roles.
   * Guarda. La bandera se creará pero estará apagada para tu entorno actual.

3. **Encender/Apagar para un Entorno/Versión:**
   * Escribe el nombre de tu entorno en el campo principal (ej. `v2.0`).
   * En la lista de banderas, acciona el **Switch** para encender (ON) la bandera.
   * *¡Magia!* FeatureFlux automáticamente creará el estado de esa bandera *solamente* para la versión `v2.0`. Si consultas la versión `v1.9`, seguirá apagada.

## 💻 2. Desarrollador (Aplicación Cliente / SDK)

En tu código (por ejemplo, en `Flux-mart` o cualquier otra web/app), al inicializar el SDK debes pasar el mismo entorno/versión que configuraste en la UI.

```javascript
// Obtén la versión de tu app, branch de git, o entorno de tus variables
const versionApp = process.env.APP_VERSION || 'v1.2.0'; 

// 1. Inicializa el SDK de FeatureFlux
await FeatureFlux.init({ 
    baseUrl: 'http://localhost:9091', // URL del Backend Spring
    entorno: versionApp               // El entorno dinámico creado arriba
});

// 2. Evalúa la bandera
const estaEncendido = FeatureFlux.isActive('nuevo-checkout');

if (estaEncendido) {
    // Mostrar la nueva funcionalidad (solo en v1.2.0 si así lo configuraste)
    mostrarNuevoCheckout();
} else {
    // Mostrar lo de siempre
    mostrarCheckoutAntiguo();
}
```

## 🌍 3. Segmentación Avanzada (Países o Porcentajes)

Si necesitas probar algo en Colombia y México, o solo para el 10% de tus usuarios:

1. En la UI, busca tu bandera y dale a **Editar**.
2. Asegúrate de estar en el entorno correcto (ej. `PROD`).
3. Cambia la estrategia:
   * **Para países:** Ingresa `CO, MX` en el campo "Regla País".
   * **Para porcentajes:** Selecciona estrategia "Porcentual" y pon `10` en porcentaje.
4. El Frontend evalúa esto *instantáneamente* enviando su contexto (como su ID de usuario o país) a través de la inicialización de evaluación del SDK.

---
*Hecho al estilo Ponytail: menos configuraciones, más acción.*
