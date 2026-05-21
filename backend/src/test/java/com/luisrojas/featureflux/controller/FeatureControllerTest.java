package com.luisrojas.featureflux.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.luisrojas.featureflux.model.ContextoUsuario;
import com.luisrojas.featureflux.service.FeatureService;

/**
 * Pruebas unitarias para verificar la respuesta HTTP y validaciones del controlador REST.
 */
@WebMvcTest(FeatureController.class)
class FeatureControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private FeatureService featureService;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void testEvaluarFlagRetornaActivo() throws Exception {
        ContextoUsuario contexto = new ContextoUsuario("mi_flag", "usr_1", "ES", "USER");
        when(featureService.evaluarFlag(any(ContextoUsuario.class))).thenReturn(true);

        mockMvc.perform(post("/api/flags/evaluar")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(contexto)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activo").value(true));
    }

    @Test
    void testEvaluarFlagInvalidoRetornaBadRequest() throws Exception {
        ContextoUsuario contexto = new ContextoUsuario("", "usr_1", "ES", "USER");

        mockMvc.perform(post("/api/flags/evaluar")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(contexto)))
                .andExpect(status().isBadRequest())
                .andExpect(content().string("El nombre del flag ('nombreFlag') es requerido y no puede estar vacío."));
    }
}
