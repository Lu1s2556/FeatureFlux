package com.luisrojas.featureflux.util;

import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/**
 * Utilidad para realizar cálculos de hashing de manera determinista.
 */
public final class UtilidadHash {

    private UtilidadHash() {
        // Constructor privado para evitar instanciación
    }

    /**
     * Calcula un porcentaje determinista en el rango [0, 99] basado en el hash SHA-256
     * de la concatenación del nombre del flag y el ID del usuario.
     *
     * @param nombreFlag Nombre del feature flag.
     * @param usuarioId  Identificador único del usuario.
     * @return Un entero entre 0 y 99 inclusive.
     * @throws IllegalArgumentException Si el nombreFlag o el usuarioId son nulos o vacíos.
     */
    public static int calcularPorcentaje(String nombreFlag, String usuarioId) {
        if (nombreFlag == null || nombreFlag.isBlank()) {
            throw new IllegalArgumentException("El nombre del flag no puede estar vacío para el cálculo de hash");
        }
        if (usuarioId == null || usuarioId.isBlank()) {
            throw new IllegalArgumentException("El ID de usuario no puede estar vacío para el cálculo de hash");
        }

        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            String entrada = nombreFlag + usuarioId;
            byte[] hashBytes = digest.digest(entrada.getBytes(StandardCharsets.UTF_8));
            
            // Convertir los bytes del hash a un entero positivo
            BigInteger valorHash = new BigInteger(1, hashBytes);
            
            // Obtener el módulo 100 de manera determinista
            return valorHash.mod(BigInteger.valueOf(100)).intValue();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("Error crítico: Algoritmo SHA-256 no disponible en el entorno de ejecución", e);
        }
    }
}
