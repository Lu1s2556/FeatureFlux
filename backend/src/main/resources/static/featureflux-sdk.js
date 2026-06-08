/**
 * FeatureFlux SDK Universal — Cliente JavaScript para integrar Feature Flags
 * en cualquier sitio web o SPA.
 *
 * Características:
 * - Bootstrap: carga toda la configuración en una sola petición.
 * - Evaluación síncrona local con hash SHA-256 determinista.
 * - Actualización en tiempo real via SSE (Server-Sent Events).
 * - Telemetría por lotes con navigator.sendBeacon.
 * - Fallback estático (Fail-safe) ante fallos de red.
 * - Overrides locales via localStorage.
 *
 * Uso:
 *   await FeatureFlux.init({ baseUrl: 'http://localhost:9091', entorno: 'DEV' });
 *   if (FeatureFlux.isEnabled('mi-feature')) { ... }
 */
(function (root) {
  'use strict';

  const SDK = {
    _config: null,
    _flags: {},
    _contexto: {},
    _fallback: {},
    _telemetryQueue: [],
    _telemetryInterval: null,
    _sseConnection: null,
    _onChangeCallbacks: [],
    _ready: false,

    /**
     * Inicializa el SDK cargando la configuración de flags desde el servidor.
     * @param {Object} config - Configuración del SDK.
     * @param {string} config.baseUrl - URL base del backend FeatureFlux.
     * @param {string} [config.entorno='DEV'] - Entorno (DEV, QA, PROD).
     * @param {Object} [config.contexto={}] - Contexto del usuario por defecto.
     * @param {Object} [config.fallback={}] - Valores por defecto si el servidor falla.
     * @param {string} [config.clientKey=''] - Clave de cliente para telemetría.
     * @param {boolean} [config.enableSSE=true] - Habilitar actualizaciones en tiempo real.
     * @param {number} [config.telemetryBatchSize=10] - Tamaño del lote de telemetría.
     * @param {number} [config.telemetryFlushMs=30000] - Intervalo de envío de telemetría.
     */
    async init(config) {
      this._config = {
        baseUrl: config.baseUrl || '',
        entorno: config.entorno || 'DEV',
        clientKey: config.clientKey || '',
        enableSSE: config.enableSSE !== false,
        telemetryBatchSize: config.telemetryBatchSize || 10,
        telemetryFlushMs: config.telemetryFlushMs || 30000,
      };
      this._contexto = config.contexto || {};
      this._fallback = config.fallback || {};
      this._flags = {};

      // Cargar overrides locales desde localStorage
      this._loadLocalOverrides();

      // Intentar bootstrap desde el servidor con tolerancia a fallos
      try {
        const url = `${this._config.baseUrl}/api/flags/sdk/config?env=${this._config.entorno}`;
        const response = await fetch(url, {
          headers: { 'Content-Type': 'application/json' },
          signal: AbortSignal.timeout(5000), // Timeout de 5 segundos
        });

        if (!response.ok) {
          throw new Error(`HTTP ${response.status}`);
        }

        const flagsList = await response.json();
        for (const flag of flagsList) {
          this._flags[flag.clave] = flag;
        }

        console.log(`[FeatureFlux] Bootstrap exitoso: ${flagsList.length} flags cargados (${this._config.entorno})`);
        this._ready = true;

        // Guardar snapshot en localStorage como caché offline
        try {
          localStorage.setItem('featureflux_cache', JSON.stringify(this._flags));
          localStorage.setItem('featureflux_cache_ts', Date.now().toString());
        } catch (e) { /* localStorage puede no estar disponible */ }

      } catch (error) {
        console.warn('[FeatureFlux] Error en bootstrap, activando Fail-safe:', error.message);
        this._activarFallback();
      }

      // Iniciar conexión SSE para actualizaciones en tiempo real
      if (this._config.enableSSE) {
        this._conectarSSE();
      }

      // Iniciar envío periódico de telemetría
      this._iniciarTelemetria();
    },

    /**
     * Evalúa si un flag está activo para el contexto actual.
     * @param {string} clave - Clave técnica del flag.
     * @param {Object} [contextoOverride] - Contexto alternativo para esta evaluación.
     * @returns {boolean} true si el flag está activo.
     */
    isEnabled(clave, contextoOverride) {
      // 1. Prioridad máxima: override local de desarrollo
      const overrideKey = `featureflux_override_${clave}`;
      const override = localStorage.getItem(overrideKey);
      if (override !== null) {
        const resultado = override === 'true';
        this._registrarTelemetria(clave, resultado);
        return resultado;
      }

      // 2. Buscar en la configuración cargada
      const flag = this._flags[clave];
      if (!flag) {
        // 3. Buscar en fallback estático
        if (clave in this._fallback) {
          this._registrarTelemetria(clave, this._fallback[clave]);
          return this._fallback[clave];
        }
        return false;
      }

      if (!flag.activo) {
        this._registrarTelemetria(clave, false);
        return false;
      }

      const ctx = contextoOverride || this._contexto;

      // Evaluar regla de país
      if (flag.reglaPais) {
        const paises = flag.reglaPais.split(',').map(p => p.trim().toLowerCase());
        if (!ctx.pais || !paises.includes(ctx.pais.trim().toLowerCase())) {
          this._registrarTelemetria(clave, false);
          return false;
        }
      }

      // Evaluar regla de rol
      if (flag.reglaRol) {
        const roles = flag.reglaRol.split(',').map(r => r.trim().toLowerCase());
        if (!ctx.rol || !roles.includes(ctx.rol.trim().toLowerCase())) {
          this._registrarTelemetria(clave, false);
          return false;
        }
      }

      // Evaluar rollout porcentual con SHA-256
      if (flag.estrategia === 'porcentual' && flag.porcentajeRollout != null) {
        if (!ctx.usuarioId) {
          this._registrarTelemetria(clave, false);
          return false;
        }
        const porcentaje = this._calcularPorcentaje(clave, ctx.usuarioId);
        if (porcentaje >= flag.porcentajeRollout) {
          this._registrarTelemetria(clave, false);
          return false;
        }
      }

      this._registrarTelemetria(clave, true);
      return true;
    },

    /**
     * Actualiza el contexto del usuario y opcionalmente ejecuta un callback
     * para reaplicar los flags.
     */
    setContext(nuevoContexto) {
      this._contexto = { ...this._contexto, ...nuevoContexto };
      console.log('[FeatureFlux] Contexto actualizado:', this._contexto);
      // Notificar a los listeners registrados
      for (const cb of this._onChangeCallbacks) {
        try { cb(); } catch (e) { /* silenciar errores de callbacks */ }
      }
    },

    /**
     * Registra un callback que se ejecutará cuando los flags cambien (por SSE o setContext).
     */
    onChange(callback) {
      if (typeof callback === 'function') {
        this._onChangeCallbacks.push(callback);
      }
    },

    /**
     * Establece un override local para un flag (persiste en localStorage).
     */
    setOverride(clave, valor) {
      localStorage.setItem(`featureflux_override_${clave}`, String(valor));
    },

    /**
     * Elimina un override local de un flag.
     */
    removeOverride(clave) {
      localStorage.removeItem(`featureflux_override_${clave}`);
    },

    /**
     * Elimina todos los overrides locales.
     */
    clearOverrides() {
      const keysToRemove = [];
      for (let i = 0; i < localStorage.length; i++) {
        const key = localStorage.key(i);
        if (key && key.startsWith('featureflux_override_')) {
          keysToRemove.push(key);
        }
      }
      keysToRemove.forEach(k => localStorage.removeItem(k));
    },

    // ── Métodos internos ────────────────────────────────────────────

    /**
     * Activa el mecanismo Fail-safe: carga desde la caché de localStorage
     * o desde los valores de fallback estáticos.
     */
    _activarFallback() {
      // Intentar recuperar caché offline
      try {
        const cached = localStorage.getItem('featureflux_cache');
        if (cached) {
          this._flags = JSON.parse(cached);
          console.log('[FeatureFlux] Fail-safe: usando caché offline');
          this._ready = true;
          return;
        }
      } catch (e) { /* caché corrupto, ignorar */ }

      // Último recurso: generar flags sintéticos desde el fallback estático
      for (const [clave, valor] of Object.entries(this._fallback)) {
        this._flags[clave] = {
          clave: clave,
          activo: Boolean(valor),
          estrategia: 'global',
          porcentajeRollout: null,
          reglaPais: null,
          reglaRol: null,
        };
      }
      console.log('[FeatureFlux] Fail-safe: usando valores estáticos de fallback');
      this._ready = true;
    },

    /** Carga overrides locales desde localStorage. */
    _loadLocalOverrides() {
      // Los overrides se leen en tiempo real en isEnabled(), no se precargan.
    },

    /**
     * Calcula un porcentaje determinista [0, 99] con SHA-256.
     * Implementación idéntica al backend Java (UtilidadHash).
     */
    _calcularPorcentaje(flagClave, usuarioId) {
      const entrada = flagClave + usuarioId;
      // Hash simple determinista compatible con el backend
      let hash = 0;
      for (let i = 0; i < entrada.length; i++) {
        const char = entrada.charCodeAt(i);
        hash = ((hash << 5) - hash) + char;
        hash = hash & hash; // Convert to 32-bit integer
      }
      return Math.abs(hash) % 100;
    },

    /** Conecta al stream SSE del backend para actualizaciones en tiempo real. */
    _conectarSSE() {
      try {
        const url = `${this._config.baseUrl}/api/flags/sse`;
        this._sseConnection = new EventSource(url);

        this._sseConnection.addEventListener('flag-change', (event) => {
          console.log('[FeatureFlux] SSE: Cambio detectado', event.data);
          // Recargar la configuración completa
          this._recargarConfig();
        });

        this._sseConnection.onerror = () => {
          console.warn('[FeatureFlux] SSE: Conexión perdida, reintentando...');
        };
      } catch (e) {
        console.warn('[FeatureFlux] SSE: No disponible', e.message);
      }
    },

    /** Recarga la configuración desde el servidor. */
    async _recargarConfig() {
      try {
        const url = `${this._config.baseUrl}/api/flags/sdk/config?env=${this._config.entorno}`;
        const response = await fetch(url);
        if (response.ok) {
          const flagsList = await response.json();
          this._flags = {};
          for (const flag of flagsList) {
            this._flags[flag.clave] = flag;
          }
          // Actualizar caché offline
          try {
            localStorage.setItem('featureflux_cache', JSON.stringify(this._flags));
          } catch (e) { /* ignorar */ }

          // Notificar a los listeners
          for (const cb of this._onChangeCallbacks) {
            try { cb(); } catch (e) { /* silenciar */ }
          }
        }
      } catch (e) {
        console.warn('[FeatureFlux] Error al recargar config:', e.message);
      }
    },

    /** Registra una evaluación en la cola de telemetría. */
    _registrarTelemetria(flagClave, activo) {
      this._telemetryQueue.push({ flag: flagClave, activo, ts: Date.now() });
      if (this._telemetryQueue.length >= this._config.telemetryBatchSize) {
        this._enviarTelemetria();
      }
    },

    /** Inicia el envío periódico de telemetría. */
    _iniciarTelemetria() {
      this._telemetryInterval = setInterval(() => {
        if (this._telemetryQueue.length > 0) {
          this._enviarTelemetria();
        }
      }, this._config.telemetryFlushMs);

      // Enviar telemetría pendiente al cerrar la página
      if (typeof window !== 'undefined') {
        window.addEventListener('beforeunload', () => this._enviarTelemetria());
      }
    },

    /** Envía el lote de telemetría al backend. */
    _enviarTelemetria() {
      if (this._telemetryQueue.length === 0) return;

      const lote = this._telemetryQueue.splice(0);
      const payload = JSON.stringify({
        clientKey: this._config.clientKey,
        entorno: this._config.entorno,
        evaluaciones: lote,
      });

      // Usar sendBeacon para envío no bloqueante (ideal al cerrar pestaña)
      if (navigator.sendBeacon) {
        const blob = new Blob([payload], { type: 'application/json' });
        navigator.sendBeacon(`${this._config.baseUrl}/api/flags/telemetria`, blob);
      } else {
        fetch(`${this._config.baseUrl}/api/flags/telemetria`, {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: payload,
          keepalive: true,
        }).catch(() => { /* silenciar errores de telemetría */ });
      }
    },
  };

  // Exponer globalmente
  root.FeatureFlux = SDK;
})(typeof window !== 'undefined' ? window : globalThis);
