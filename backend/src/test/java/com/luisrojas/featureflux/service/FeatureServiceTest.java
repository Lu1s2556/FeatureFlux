package com.luisrojas.featureflux.service;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;

import com.luisrojas.featureflux.model.ContextoUsuario;
import com.luisrojas.featureflux.model.FeatureFlag;
import com.luisrojas.featureflux.repository.FeatureRepository;

/**
 * Pruebas para validar la lógica del motor de evaluación y el funcionamiento de la caché.
 */
@SpringBootTest
class FeatureServiceTest {

    @Autowired
    private FeatureService featureService;

    @Autowired
    private CacheManager cacheManager;

    @Autowired
    private FeatureRepository repository;

    @BeforeEach
    void limpiarBaseDatosYCache() {
        // Limpiar la base de datos
        repository.deleteAll();

        // Limpiar la caché "flags" antes de cada prueba
        Cache cache = cacheManager.getCache("flags");
        if (cache != null) {
            cache.clear();
        }
    }

    @Test
    void testEvaluarFlagInactivoGlobalmente() {
        FeatureFlag flag = new FeatureFlag(null, "mi_flag", "mi_flag", "Flag inactivo", false, "global", 100, null, null);
        repository.save(flag);

        ContextoUsuario contexto = new ContextoUsuario("mi_flag", "usr_1", "ES", "USER");
        boolean resultado = featureService.evaluarFlag(contexto);

        assertFalse(resultado, "Un flag inactivo globalmente debe retornar false");
    }

    @Test
    void testEvaluarFlagSegmentacionPaisExito() {
        FeatureFlag flag = new FeatureFlag(null, "flag_pais", "flag_pais", "Flag por pais", true, "global", 100, "ES,MX", null);
        repository.save(flag);

        // País permitido
        ContextoUsuario contextoExito = new ContextoUsuario("flag_pais", "usr_1", "MX", "USER");
        assertTrue(featureService.evaluarFlag(contextoExito), "Debe permitir acceso a usuarios de MX");

        // País no permitido
        ContextoUsuario contextoFallo = new ContextoUsuario("flag_pais", "usr_1", "US", "USER");
        assertFalse(featureService.evaluarFlag(contextoFallo), "Debe denegar acceso a usuarios de US");
    }

    @Test
    void testEvaluarFlagSegmentacionRolExito() {
        FeatureFlag flag = new FeatureFlag(null, "flag_rol", "flag_rol", "Flag por rol", true, "global", 100, null, "ADMIN,VIP");
        repository.save(flag);

        // Rol permitido
        ContextoUsuario contextoExito = new ContextoUsuario("flag_rol", "usr_1", "ES", "VIP");
        assertTrue(featureService.evaluarFlag(contextoExito), "Debe permitir acceso a usuarios VIP");

        // Rol no permitido
        ContextoUsuario contextoFallo = new ContextoUsuario("flag_rol", "usr_1", "ES", "USER");
        assertFalse(featureService.evaluarFlag(contextoFallo), "Debe denegar acceso a usuarios normales");
    }

    @Test
    void testEvaluarFlagRolloutPorcentual() {
        // Flag con 50% de rollout
        FeatureFlag flag = new FeatureFlag(null, "flag_rollout", "flag_rollout", "Rollout 50%", true, "porcentual", 50, null, null);
        repository.save(flag);

        // Hacemos pruebas con múltiples usuarios para asegurar que se comporte de forma determinista y coherente con el hash
        int accesosPermitidos = 0;
        int totalPruebas = 200;

        for (int i = 0; i < totalPruebas; i++) {
            ContextoUsuario contexto = new ContextoUsuario("flag_rollout", "usuario_" + i, "ES", "USER");
            if (featureService.evaluarFlag(contexto)) {
                accesosPermitidos++;
            }
        }

        // Con 200 usuarios y hashing uniforme, deberíamos tener una distribución cercana al 50%.
        // Validamos que haya un número razonable de aprobados (ej. entre el 30% y el 70%) para verificar distribución.
        assertTrue(accesosPermitidos > 60 && accesosPermitidos < 140, 
                "El rollout porcentual no parece distribuir uniformemente: " + accesosPermitidos + " de " + totalPruebas);
    }

    @Test
    void testCachéCaffeineEvitaLlamadasBD() {
        FeatureFlag flag = new FeatureFlag(null, "flag_cache", "flag_cache", "Flag cached", true, "global", 100, null, null);
        repository.save(flag);

        ContextoUsuario contexto = new ContextoUsuario("flag_cache", "usr_123", "ES", "USER");

        // Primera llamada: Debe ir a la base de datos (repositorio) y poblar la caché
        boolean r1 = featureService.evaluarFlag(contexto);
        assertTrue(r1);

        // Verificar que está guardado en la caché
        Cache cache = cacheManager.getCache("flags");
        assertNotNull(cache);
        Cache.ValueWrapper wrapper = cache.get("flag_cache");
        assertNotNull(wrapper);
        FeatureFlag flagEnCache = (FeatureFlag) wrapper.get();
        assertNotNull(flagEnCache);
        assertEquals("flag_cache", flagEnCache.getClave());

        // Eliminar el flag directamente de la base de datos
        repository.deleteAll();
        
        // Confirmar que ya no existe en la base de datos (usando findById que no está cacheado)
        assertTrue(repository.findById(flag.getId()).isEmpty(), "El flag debe estar eliminado de la base de datos");

        // Segunda llamada: Debe usar la caché, por lo tanto evaluarFlag debe seguir retornando true
        boolean r2 = featureService.evaluarFlag(contexto);
        assertTrue(r2, "Debería retornar true ya que la definición está en caché a pesar de haber sido borrada de la BD");
    }
}
