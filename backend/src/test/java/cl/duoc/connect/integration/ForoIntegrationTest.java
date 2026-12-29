package cl.duoc.connect.integration;

import cl.duoc.connect.infrastructure.persistence.entity.UsuarioEntity;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;

import java.util.Map;
import java.util.UUID;

import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Foro: preguntar, responder, votar, aceptar una solución y filtrar. */
class ForoIntegrationTest extends IntegrationTest {

    private UsuarioEntity ana;
    private UsuarioEntity leo;

    @BeforeEach
    void crearUsuarios() {
        ana = nuevoEstudiante("Ana");
        leo = nuevoEstudiante("Leo");
    }

    private MockMultipartHttpServletRequestBuilder formulario(String titulo) {
        MockMultipartHttpServletRequestBuilder form = multipart(API + "/foro/preguntas");
        form.param("titulo", titulo).param("contenido", "¿Alguien me explica?")
                .param("carreraId", carrera.getId().toString())
                .header("Authorization", bearer(ana));
        return form;
    }

    private String preguntar(String titulo) throws Exception {
        return leer(mvc.perform(formulario(titulo).param("asignaturaId", asignatura.getId().toString()))
                .andExpect(status().isCreated()), "$.data.id");
    }

    private String responder(UsuarioEntity usuario, String pregunta, String texto) throws Exception {
        return leer(postComo(usuario, Map.of("contenido", texto), "/foro/preguntas/{id}/respuestas", pregunta)
                .andExpect(status().isCreated()), "$.data.id");
    }

    @Test
    @DisplayName("Se puede publicar una pregunta de temática general con imagen")
    void preguntaConImagen() throws Exception {
        String imagenUrl = leer(mvc.perform(((MockMultipartHttpServletRequestBuilder) formulario("Con imagen")
                        .param("tematicaGeneral", "true"))
                        .file(new MockMultipartFile("imagen", "captura.png", "image/png", new byte[]{1, 2})))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.tematicaGeneral").value(true))
                .andExpect(jsonPath("$.data.imagenUrl", startsWith("/uploads/foro/"))), "$.data.imagenUrl");
        mvc.perform(get(imagenUrl)).andExpect(status().isOk());
    }

    @Test
    @DisplayName("Una pregunta necesita título y asignatura, salvo que sea de temática general")
    void preguntaInvalida() throws Exception {
        mvc.perform(formulario(" ").param("tematicaGeneral", "true"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.details[0].field").value("titulo"));
        mvc.perform(formulario("Sin asignatura"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"));
        mvc.perform(formulario("Cruzada")
                        .param("asignaturaId", nuevaAsignatura(nuevaCarrera()).getId().toString()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("ASIGNATURA_INVALID"));
    }

    @Test
    @DisplayName("Responder notifica a quien preguntó, pero no si se responde a sí mismo")
    void responderNotifica() throws Exception {
        String pregunta = preguntar("¿Qué es un índice?");
        responder(ana, pregunta, "Agrego más contexto");
        getComo(ana, "/notificaciones/no-leidas").andExpect(jsonPath("$.data.count").value(0));

        responder(leo, pregunta, " Acelera las búsquedas ");
        getComo(ana, "/notificaciones/no-leidas").andExpect(jsonPath("$.data.count").value(1));
        getComo(leo, "/foro/preguntas/{id}", pregunta)
                .andExpect(jsonPath("$.data.totalRespuestas").value(2))
                .andExpect(jsonPath("$.data.resuelta").value(false));
    }

    @Test
    @DisplayName("Votar suma un voto, votar otra vez lo quita y nadie vota lo propio")
    void votar() throws Exception {
        String pregunta = preguntar("Votable");
        String respuesta = responder(leo, pregunta, "También votable");

        postComo(leo, null, "/foro/preguntas/{id}/votos", pregunta)
                .andExpect(jsonPath("$.data.votos").value(1)).andExpect(jsonPath("$.data.votado").value(true));
        getComo(leo, "/foro/preguntas/{id}", pregunta).andExpect(jsonPath("$.data.votado").value(true));
        getComo(ana, "/foro/preguntas/{id}", pregunta).andExpect(jsonPath("$.data.votado").value(false));
        postComo(leo, null, "/foro/preguntas/{id}/votos", pregunta)
                .andExpect(jsonPath("$.data.votos").value(0)).andExpect(jsonPath("$.data.votado").value(false));
        postComo(ana, null, "/foro/preguntas/{id}/votos", pregunta)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VOTE_OWN_CONTENT"));

        postComo(ana, null, "/foro/respuestas/{id}/votos", respuesta)
                .andExpect(jsonPath("$.data.votos").value(1));
        postComo(ana, null, "/foro/respuestas/{id}/votos", respuesta)
                .andExpect(jsonPath("$.data.votos").value(0));
        postComo(leo, null, "/foro/respuestas/{id}/votos", respuesta).andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("Solo quien preguntó acepta una solución, y hay una sola aceptada a la vez")
    void aceptarRespuesta() throws Exception {
        String pregunta = preguntar("Con solución");
        String primera = responder(leo, pregunta, "Opción uno");
        String segunda = responder(leo, pregunta, "Opción dos");

        postComo(leo, null, "/foro/respuestas/{id}/aceptar", primera).andExpect(status().isForbidden());
        postComo(ana, null, "/foro/respuestas/{id}/aceptar", primera)
                .andExpect(jsonPath("$.data.aceptada").value(true));
        postComo(ana, null, "/foro/respuestas/{id}/aceptar", segunda)
                .andExpect(jsonPath("$.data.aceptada").value(true));

        getComo(ana, "/foro/preguntas/{id}", pregunta)
                .andExpect(jsonPath("$.data.resuelta").value(true))
                .andExpect(jsonPath("$.data.respuestas[?(@.aceptada == true)].id").value(segunda));
        postComo(ana, null, "/foro/respuestas/{id}/aceptar", segunda)
                .andExpect(jsonPath("$.data.aceptada").value(false));
        getComo(ana, "/foro/preguntas/{id}", pregunta).andExpect(jsonPath("$.data.resuelta").value(false));
    }

    @Test
    @DisplayName("El listado filtra por texto y estado, y ordena por votos")
    void filtrarYOrdenar() throws Exception {
        String clave = "clave" + sufijo();
        String votada = preguntar("Votada " + clave);
        String reciente = preguntar("Reciente " + clave);
        postComo(leo, null, "/foro/preguntas/{id}/votos", votada);
        postComo(ana, null, "/foro/respuestas/{id}/aceptar", responder(leo, reciente, "Listo"));

        getComo(leo, "/foro/preguntas?q={q}&orden=votos", clave.toUpperCase())
                .andExpect(jsonPath("$.data.totalElements").value(2))
                .andExpect(jsonPath("$.data.content[0].id").value(votada))
                .andExpect(jsonPath("$.data.content[0].votado").value(true));
        getComo(leo, "/foro/preguntas?q={q}&estado=RESUELTAS", clave)
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].id").value(reciente))
                .andExpect(jsonPath("$.data.content[0].resuelta").value(true));
        getComo(leo, "/foro/preguntas?q={q}&estado=abiertas", clave)
                .andExpect(jsonPath("$.data.content[0].id").value(votada));
        getComo(leo, "/foro/preguntas?q={q}&estado=inventado", clave)
                .andExpect(jsonPath("$.data.totalElements").value(2));
        getComo(leo, "/foro/preguntas?carreraId={c}&asignaturaId={a}", carrera.getId(), asignatura.getId())
                .andExpect(jsonPath("$.data.totalElements").value(2));
    }

    @Test
    @DisplayName("Las notificaciones se marcan como leídas de a una o todas, y solo las propias")
    void notificaciones() throws Exception {
        String pregunta = preguntar("Notificada");
        responder(leo, pregunta, "Uno");
        responder(leo, pregunta, "Dos");
        responder(leo, pregunta, "Tres");
        String id = leer(getComo(ana, "/notificaciones?size=2")
                .andExpect(jsonPath("$.data.totalPages").value(2)), "$.data.content[0].id");

        patchComo(leo, null, "/notificaciones/{id}/leida", id).andExpect(status().isNotFound());
        patchComo(ana, null, "/notificaciones/{id}/leida", id).andExpect(status().isOk());
        getComo(ana, "/notificaciones/no-leidas").andExpect(jsonPath("$.data.count").value(2));
        patchComo(ana, null, "/notificaciones/leer-todas").andExpect(status().isOk());
        getComo(ana, "/notificaciones/no-leidas").andExpect(jsonPath("$.data.count").value(0));
    }

    @Test
    @DisplayName("Una pregunta inexistente responde 404")
    void inexistente() throws Exception {
        getComo(ana, "/foro/preguntas/{id}", UUID.randomUUID()).andExpect(status().isNotFound());
        postComo(ana, null, "/foro/respuestas/{id}/votos", UUID.randomUUID()).andExpect(status().isNotFound());
    }
}
