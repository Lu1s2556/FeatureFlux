package com.luisrojas.featureflux.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.CacheControl;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.util.concurrent.TimeUnit;

/**
 * Configuración de recursos web estáticos para la aplicación.
 * <p>
 * Mapea las peticiones bajo {@code /dashboard/**} hacia el directorio externo
 * del proyecto de frontend ({@code Flux control/dashboard}), cuya ruta absoluta
 * se inyecta dinámicamente desde la propiedad de sistema {@code frontend.ruta.absoluta},
 * registrada por {@link com.luisrojas.featureflux.FeaturefluxLauncher}.
 * </p>
 */
@Configuration
public class WebMvcConfig implements WebMvcConfigurer {

    /** Duración de caché para recursos estáticos en entorno de desarrollo (minutos). */
    private static final int DURACION_CACHE_MINUTOS = 10;

    /**
     * URI absoluta del directorio de frontend externo.
     * Valor por defecto: {@code file:../frontend/} (compatibilidad hacia atrás).
     */
    @Value("${frontend.ruta.absoluta:file:../frontend/}")
    private String rutaFrontendExterna;

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        registry.addResourceHandler("/dashboard/**")
                .addResourceLocations(rutaFrontendExterna, "classpath:/static/Flux control/")
                .setCacheControl(CacheControl.maxAge(DURACION_CACHE_MINUTOS, TimeUnit.MINUTES));
    }
}
