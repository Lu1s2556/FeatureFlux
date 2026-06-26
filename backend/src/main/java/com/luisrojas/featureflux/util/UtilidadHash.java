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

    public static int calcularPorcentaje(String nombreFlag, String usuarioId) {
        if (nombreFlag == null || nombreFlag.isBlank()) {
            throw new IllegalArgumentException("El nombre del flag no puede estar vacío para el cálculo de hash");
        }
        if (usuarioId == null || usuarioId.isBlank()) {
            throw new IllegalArgumentException("El ID de usuario no puede estar vacío para el cálculo de hash");
        }

        // 👱‍♀️ ponytail: Hash determinista simple (DJB2-like) idéntico al SDK de JS. YAGNI SHA-256 y BigInteger.
        String entrada = nombreFlag + usuarioId;
        int hash = 0;
        for (int i = 0; i < entrada.length(); i++) {
            hash = ((hash << 5) - hash) + entrada.charAt(i);
        }
        return Math.abs(hash) % 100;
    }
}
