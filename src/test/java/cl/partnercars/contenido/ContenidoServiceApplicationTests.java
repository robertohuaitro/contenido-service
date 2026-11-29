package cl.partnercars.contenido;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class ContenidoServiceApplicationTests {

    private static final String AUTHORIZATION = "Authorization";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void listarContenidoNoRequiereToken() throws Exception {
        mockMvc.perform(get("/asesores")).andExpect(status().isOk());
        mockMvc.perform(get("/testimonios")).andExpect(status().isOk());
        mockMvc.perform(get("/preguntas-frecuentes")).andExpect(status().isOk());
    }

    @Test
    void crearAsesorSinTokenResponde401() throws Exception {
        mockMvc.perform(post("/asesores")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpoAsesor("sin.token@partnercars.cl")))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void crearAsesorConRolUserResponde403() throws Exception {
        mockMvc.perform(post("/asesores")
                        .header(AUTHORIZATION, TokenPruebas.usuario())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpoAsesor("sin.permiso@partnercars.cl")))
                .andExpect(status().isForbidden());
    }

    @Test
    void crearAsesorConEmailDuplicadoResponde409() throws Exception {
        crearAsesor("duplicado@partnercars.cl");
        mockMvc.perform(post("/asesores")
                        .header(AUTHORIZATION, TokenPruebas.admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpoAsesor("DUPLICADO@partnercars.cl")))
                .andExpect(status().isConflict());
    }

    @Test
    void crudCompletoDeTestimonio() throws Exception {
        long idAsesor = crearAsesor("testimonios@partnercars.cl");
        String respuesta = mockMvc.perform(post("/testimonios")
                        .header(AUTHORIZATION, TokenPruebas.admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpoTestimonio(idAsesor, 5)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.asesor.id").value(idAsesor))
                .andExpect(jsonPath("$.fecha").value(LocalDate.now().toString()))
                .andReturn().getResponse().getContentAsString();
        long idTestimonio = objectMapper.readTree(respuesta).get("id").asLong();

        mockMvc.perform(get("/testimonios").param("asesorId", String.valueOf(idAsesor)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));

        mockMvc.perform(put("/testimonios/" + idTestimonio)
                        .header(AUTHORIZATION, TokenPruebas.admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpoTestimonio(idAsesor, 4)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.calificacion").value(4))
                .andExpect(jsonPath("$.fecha").value(LocalDate.now().toString()));

        mockMvc.perform(delete("/asesores/" + idAsesor).header(AUTHORIZATION, TokenPruebas.admin()))
                .andExpect(status().isConflict());

        mockMvc.perform(delete("/testimonios/" + idTestimonio).header(AUTHORIZATION, TokenPruebas.admin()))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/testimonios/" + idTestimonio))
                .andExpect(status().isNotFound());

        mockMvc.perform(delete("/asesores/" + idAsesor).header(AUTHORIZATION, TokenPruebas.admin()))
                .andExpect(status().isNoContent());
    }

    @Test
    void testimonioConCalificacionFueraDeRangoResponde400() throws Exception {
        long idAsesor = crearAsesor("calificacion@partnercars.cl");
        mockMvc.perform(post("/testimonios")
                        .header(AUTHORIZATION, TokenPruebas.admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpoTestimonio(idAsesor, 6)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detalles.calificacion").value("La calificación máxima es 5"));
    }

    @Test
    void testimonioConAsesorInexistenteResponde404() throws Exception {
        mockMvc.perform(post("/testimonios")
                        .header(AUTHORIZATION, TokenPruebas.admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpoTestimonio(9999, 5)))
                .andExpect(status().isNotFound());
    }

    @Test
    void preguntasFrecuentesSeListanPorOrden() throws Exception {
        crearPregunta("¿Reciben autos en parte de pago?", 20);
        crearPregunta("¿Puedo financiar mi auto?", 10);

        mockMvc.perform(get("/preguntas-frecuentes"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].orden").value(10))
                .andExpect(jsonPath("$[1].orden").value(20));
    }

    @Test
    void crudCompletoDePreguntaFrecuente() throws Exception {
        long id = crearPregunta("¿Tienen garantía?", 30);

        mockMvc.perform(put("/preguntas-frecuentes/" + id)
                        .header(AUTHORIZATION, TokenPruebas.admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"pregunta\":\"¿Los autos tienen garantía?\",\"respuesta\":\"Sí, de 3 meses.\",\"orden\":30}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pregunta").value("¿Los autos tienen garantía?"));

        mockMvc.perform(delete("/preguntas-frecuentes/" + id).header(AUTHORIZATION, TokenPruebas.admin()))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/preguntas-frecuentes/" + id))
                .andExpect(status().isNotFound());
    }

    private long crearAsesor(String email) throws Exception {
        String respuesta = mockMvc.perform(post("/asesores")
                        .header(AUTHORIZATION, TokenPruebas.admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpoAsesor(email)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(respuesta).get("id").asLong();
    }

    private long crearPregunta(String pregunta, int orden) throws Exception {
        String respuesta = mockMvc.perform(post("/preguntas-frecuentes")
                        .header(AUTHORIZATION, TokenPruebas.admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"pregunta\":\"" + pregunta + "\",\"respuesta\":\"Sí.\",\"orden\":" + orden + "}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(respuesta).get("id").asLong();
    }

    private String cuerpoAsesor(String email) {
        return "{\"nombre\":\"Camila Rojas\",\"cargo\":\"Asesora comercial\",\"email\":\"" + email
                + "\",\"telefono\":\"+56 9 1234 5678\"}";
    }

    private String cuerpoTestimonio(long idAsesor, int calificacion) {
        return "{\"asesorId\":" + idAsesor + ",\"nombreCliente\":\"Pedro Soto\",\"vehiculoComprado\":\"Toyota Corolla 2021\","
                + "\"calificacion\":" + calificacion + ",\"comentario\":\"Excelente atención\"}";
    }
}
