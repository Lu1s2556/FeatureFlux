package com.luisrojas.featureflux;

import jakarta.annotation.PostConstruct;

import org.springframework.stereotype.Component;

import com.luisrojas.featureflux.model.FeatureFlag;
import com.luisrojas.featureflux.repository.FeatureRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.util.List;

@Component
@RequiredArgsConstructor
@Slf4j
public class DataLoader {

    private final FeatureRepository repository;

    @PostConstruct
    public void seed() {
        try {
            if (repository.count() == 0) {
                log.info("Semilla: insertando banderas de ejemplo");
                List<FeatureFlag> muestras = List.of(
                    new FeatureFlag(null, "prestamo-calculadora-v2", "Calculadora de préstamo v2", "Nueva lógica de cálculo", true, "porcentual", 20, null, null),
                    new FeatureFlag(null, "banner-verano", "Banner de verano", "Mostrar banner promocional", false, "global", null, null, null),
                    new FeatureFlag(null, "chat-soporte", "Chat de soporte", "Desplegar chat para 10% usuarios", true, "porcentual", 10, null, null)
                );
                repository.saveAll(muestras);
            }
        } catch (Exception e) {
            log.warn("No se pudo insertar semilla de datos: {}", e.getMessage());
        }
    }
}
