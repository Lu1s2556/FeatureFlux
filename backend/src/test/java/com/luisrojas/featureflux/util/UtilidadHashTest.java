package com.luisrojas.featureflux.util;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

/**
 * Pruebas unitarias para verificar la utilidad de hashing determinista.
 */
class UtilidadHashTest {

    @Test
    void testCalcularPorcentajeDeterminismo() {
        String flag = "nuevo_layout";
        String usuario = "usr_998877";

        int primerCalculo = UtilidadHash.calcularPorcentaje(flag, usuario);
        int segundoCalculo = UtilidadHash.calcularPorcentaje(flag, usuario);

        assertEquals(primerCalculo, segundoCalculo, "El cálculo del hash debe ser determinista para el mismo flag y usuario");
    }

    @Test
    void testCalcularPorcentajeRango() {
        String flag = "descuento_navidad";
        
        for (int i = 0; i < 1000; i++) {
            String usuario = "usuario_" + i;
            int porcentaje = UtilidadHash.calcularPorcentaje(flag, usuario);
            assertTrue(porcentaje >= 0 && porcentaje < 100, "El porcentaje calculado debe estar en el rango [0, 99]");
        }
    }

    @Test
    void testCalcularPorcentajeParametrosInvalidos() {
        assertThrows(IllegalArgumentException.class, () -> {
            UtilidadHash.calcularPorcentaje("", "usuario123");
        }, "Debe lanzar excepción si el flag está vacío");

        assertThrows(IllegalArgumentException.class, () -> {
            UtilidadHash.calcularPorcentaje("flag123", "   ");
        }, "Debe lanzar excepción si el usuarioId está en blanco");

        assertThrows(IllegalArgumentException.class, () -> {
            UtilidadHash.calcularPorcentaje(null, "usuario123");
        }, "Debe lanzar excepción si el flag es nulo");
    }
}
