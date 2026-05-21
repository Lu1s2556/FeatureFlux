package com.luisrojas.featureflux.config;

import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.caffeine.CaffeineCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.concurrent.TimeUnit;

/**
 * Configuración para habilitar y personalizar la caché Caffeine en la aplicación.
 */
@Configuration
@EnableCaching
public class CacheConfig {

    /**
     * Define el administrador de caché Caffeine con políticas específicas para optimizar RAM.
     *
     * @return El CacheManager configurado.
     */
    @Bean
    public CacheManager cacheManager() {
        CaffeineCacheManager cacheManager = new CaffeineCacheManager("flags");
        cacheManager.setCaffeine(Caffeine.newBuilder()
                // Tiempo de vida de los datos: 5 minutos desde la escritura
                .expireAfterWrite(5, TimeUnit.MINUTES)
                // Límite de entradas en caché para mitigar consumo de RAM (Entorno 8GB RAM)
                .maximumSize(500)
                // Habilitar estadísticas para monitoreo
                .recordStats());
        return cacheManager;
    }
}
