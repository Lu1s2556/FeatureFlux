package com.luisrojas.featureflux;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cache.annotation.EnableCaching;

@SpringBootApplication
@EnableCaching
public class FeaturefluxApplication {

	public static void main(String[] args) {
		SpringApplication.run(FeaturefluxApplication.class, args);
	}

}
