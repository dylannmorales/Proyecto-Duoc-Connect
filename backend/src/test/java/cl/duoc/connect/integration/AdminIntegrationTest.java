package cl.duoc.connect.integration;

import cl.duoc.connect.infrastructure.persistence.entity.UsuarioEntity;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import java.util.Map;
import java.util.UUID;

import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Panel de administración: permisos, gestión de cuentas y moderación de cada tipo de contenido. */
class AdminIntegrationTest extends IntegrationTest {

    private UsuarioEntity admin;
    private UsuarioEntity ana;

    @BeforeEach
    void crearUsuarios() {
        admin = nuevoAdministrador();
        ana = nuevoEstudiante("Ana");
    }

    private String crearGrupo() throws Exception {
        return leer(postComo(ana, Map.of("nombre", "Grupo", "carreraId", carrera.getId(), "maxMiembros", 5,
                "privado", true), "/grupos").andExpect(status().isCreated()), "$.data.id");
    }

    private String crearPregunta() throws Exception {
        return leer(mvc.perform(multipart(API + "/foro/preguntas").param("titulo", "Pregunta")
                .param("contenido", "Contenido").param("carreraId", carrera.getId().toString())
                .param("tematicaGeneral", "true").header("Authorization", bearer(ana)))
                .andExpect(status().isCreated()), "$.data.id");
    }

    private String crearApunte() throws Exception {
        return leer(mvc.perform(multipart(API + "/apuntes").file(pdf("apunte.pdf")).param("titulo", "Apunte")
                .param("carreraId", carrera.getId().toString())
                .param("asignaturaId", asignatura.getId().toString()).header("Authorization", bearer(ana)))
                .andExpect(status().isCreated()), "$.data.id");
    }

    @Test
    @DisplayName("Un estudiante no puede consultar ni modificar nada del panel")
    void estudianteSinAcceso() throws Exception {
        for (String ruta : new String[]{"/admin/stats", "/admin/usuarios", "/admin/apuntes", "/admin/foro/preguntas",
                "/admin/foro/respuestas", "/admin/grupos", "/admin/mensajes", "/admin/fotos-perfil",
                "/admin/perfiles-proyecto"}) {
            getComo(ana, ruta)
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.error.code").value("FORBIDDEN"));
        }
        patchComo(ana, Map.of("rol", "ADMINISTRADOR"), "/admin/usuarios/{id}/rol", ana.getId())
                .andExpect(status().isForbidden());
        deleteComo(ana, "/admin/grupos/{id}", crearGrupo()).andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Las estadísticas cuentan el contenido creado")
    void estadisticas() throws Exception {
        crearGrupo();
        crearPregunta();
        crearApunte();
        getComo(admin, "/admin/stats")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalUsuarios", greaterThanOrEqualTo(2)))
                .andExpect(jsonPath("$.data.totalGrupos", greaterThanOrEqualTo(1)))
                .andExpect(jsonPath("$.data.totalPreguntas", greaterThanOrEqualTo(1)))
                .andExpect(jsonPath("$.data.totalApuntes", greaterThanOrEqualTo(1)));
    }

    @Test
    @DisplayName("Dar el rol de administrador da acceso al panel de inmediato")
    void cambiarRol() throws Exception {
        getComo(admin, "/admin/usuarios?size=100")
                .andExpect(jsonPath("$.data.content[*].email", hasItem(ana.getEmail())));
        patchComo(admin, Map.of("rol", "ADMINISTRADOR"), "/admin/usuarios/{id}/rol", ana.getId())
                .andExpect(status().isOk());
        getComo(ana, "/admin/stats").andExpect(status().isOk());
        patchComo(admin, Map.of("rol", "INVENTADO"), "/admin/usuarios/{id}/rol", ana.getId())
                .andExpect(status().isBadRequest());
        patchComo(admin, Map.of("rol", "ESTUDIANTE"), "/admin/usuarios/{id}/rol", admin.getId())
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("SELF_MODIFICATION"));
    }

    @Test
    @DisplayName("Desactivar una cuenta la deja sin acceso y reactivarla lo devuelve")
    void desactivarCuenta() throws Exception {
        patchComo(admin, Map.of("activo", false), "/admin/usuarios/{id}/estado", ana.getId())
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.activo").value(false));
        getComo(ana, "/usuarios/me").andExpect(status().isUnauthorized());
        patchComo(admin, Map.of("activo", true), "/admin/usuarios/{id}/estado", ana.getId());
        getComo(ana, "/usuarios/me").andExpect(status().isOk());
    }

    @Test
    @DisplayName("Moderar un apunte: revisar sin sumar descargas, editar y eliminar")
    void moderarApunte() throws Exception {
        String id = crearApunte();
        getComo(admin, "/admin/apuntes?size=100").andExpect(jsonPath("$.data.content[*].id", hasItem(id)));
        getComo(admin, "/admin/apuntes/{id}/descargar", id)
                .andExpect(status().isOk()).andExpect(content().contentType("application/pdf"));
        getComo(ana, "/apuntes/{id}", id).andExpect(jsonPath("$.data.descargas").value(0));

        patchComo(admin, Map.of("titulo", " Título corregido "), "/admin/apuntes/{id}", id)
                .andExpect(status().isOk());
        getComo(admin, "/admin/apuntes/{id}", id).andExpect(jsonPath("$.data.titulo").value("Título corregido"));
        deleteComo(admin, "/admin/apuntes/{id}", id).andExpect(status().isNoContent());
        getComo(ana, "/apuntes/{id}", id).andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("Moderar el foro: editar pregunta y respuesta, y eliminar ambas")
    void moderarForo() throws Exception {
        String pregunta = crearPregunta();
        String respuesta = leer(postComo(ana, Map.of("contenido", "Respuesta"),
                "/foro/preguntas/{id}/respuestas", pregunta), "$.data.id");

        patchComo(admin, Map.of("titulo", "Editada", "contenido", "Nuevo"), "/admin/foro/preguntas/{id}", pregunta)
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.totalRespuestas").value(1));
        getComo(admin, "/admin/foro/preguntas/{id}", pregunta)
                .andExpect(jsonPath("$.data.titulo").value("Editada"))
                .andExpect(jsonPath("$.data.asignaturaNombre").value("Temática general"));
        getComo(admin, "/admin/foro/preguntas?size=100")
                .andExpect(jsonPath("$.data.content[*].id", hasItem(pregunta)));
        patchComo(admin, Map.of("contenido", "Moderada"), "/admin/foro/respuestas/{id}", respuesta)
                .andExpect(jsonPath("$.data.contenido").value("Moderada"));
        getComo(admin, "/admin/foro/respuestas?size=100")
                .andExpect(jsonPath("$.data.content[*].id", hasItem(respuesta)));

        deleteComo(admin, "/admin/foro/respuestas/{id}", respuesta).andExpect(status().isNoContent());
        deleteComo(admin, "/admin/foro/preguntas/{id}", pregunta).andExpect(status().isNoContent());
        getComo(ana, "/foro/preguntas/{id}", pregunta).andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("Moderar grupos y chat: ver los privados, editar y borrar mensajes")
    void moderarGrupo() throws Exception {
        String grupo = crearGrupo();
        String mensaje = leer(postComo(ana, Map.of("contenido", "Hola"), "/grupos/{id}/mensajes", grupo), "$.data.id");

        getComo(admin, "/admin/grupos?size=100").andExpect(jsonPath("$.data.content[*].id", hasItem(grupo)));
        patchComo(admin, Map.of("nombre", "Renombrado"), "/admin/grupos/{id}", grupo).andExpect(status().isOk());
        getComo(admin, "/admin/grupos/{id}", grupo)
                .andExpect(jsonPath("$.data.nombre").value("Renombrado"))
                .andExpect(jsonPath("$.data.totalMiembros").value(1));

        getComo(admin, "/admin/mensajes?size=100").andExpect(jsonPath("$.data.content[*].id", hasItem(mensaje)));
        patchComo(admin, Map.of("contenido", "[moderado]"), "/admin/mensajes/{id}", mensaje);
        getComo(admin, "/admin/mensajes/{id}", mensaje).andExpect(jsonPath("$.data.contenido").value("[moderado]"));
        deleteComo(admin, "/admin/mensajes/{id}", mensaje).andExpect(status().isNoContent());
        getComo(ana, "/grupos/{id}/mensajes", grupo).andExpect(jsonPath("$.data.totalElements").value(0));
    }

    @Test
    @DisplayName("Eliminar un grupo borra también a sus integrantes y mensajes")
    void eliminarGrupo() throws Exception {
        String grupo = crearGrupo();
        String mensaje = leer(postComo(ana, Map.of("contenido", "Hola"), "/grupos/{id}/mensajes", grupo), "$.data.id");

        deleteComo(admin, "/admin/grupos/{id}", grupo).andExpect(status().isNoContent());
        getComo(admin, "/admin/grupos/{id}", grupo).andExpect(status().isNotFound());
        getComo(admin, "/admin/mensajes/{id}", mensaje).andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("Moderar perfiles: editar y eliminar el perfil de compañero y la foto")
    void moderarPerfiles() throws Exception {
        putComo(ana, Map.of("bio", "Texto inapropiado", "buscandoCompanero", true, "visibilidad", "SOLO_CARRERA"),
                "/companeros/perfil").andExpect(status().isOk());
        getComo(admin, "/admin/perfiles-proyecto?size=100")
                .andExpect(jsonPath("$.data.content[*].usuarioId", hasItem(ana.getId().toString())));
        patchComo(admin, Map.of("bio", " ", "buscandoCompanero", false), "/admin/perfiles-proyecto/{id}", ana.getId())
                .andExpect(status().isOk());
        getComo(ana, "/companeros/perfil")
                .andExpect(jsonPath("$.data.bio").isEmpty())
                .andExpect(jsonPath("$.data.buscandoCompanero").value(false));
        deleteComo(admin, "/admin/perfiles-proyecto/{id}", ana.getId()).andExpect(status().isNoContent());

        mvc.perform(multipart(API + "/usuarios/me/foto")
                .file(new MockMultipartFile("file", "foto.jpg", "image/jpeg", new byte[]{1}))
                .header("Authorization", bearer(ana))).andExpect(status().isOk());
        getComo(admin, "/admin/fotos-perfil?size=100")
                .andExpect(jsonPath("$.data.content[*].usuarioId", hasItem(ana.getId().toString())));
        deleteComo(admin, "/admin/fotos-perfil/{id}", ana.getId()).andExpect(status().isNoContent());
        getComo(admin, "/admin/fotos-perfil?size=100")
                .andExpect(jsonPath("$.data.content[*].usuarioId", not(hasItem(ana.getId().toString()))));
        deleteComo(admin, "/admin/fotos-perfil/{id}", ana.getId()).andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("Moderar contenido inexistente responde 404")
    void inexistente() throws Exception {
        UUID id = UUID.randomUUID();
        for (String ruta : new String[]{"/admin/apuntes/{id}", "/admin/foro/preguntas/{id}", "/admin/grupos/{id}",
                "/admin/mensajes/{id}"}) {
            getComo(admin, ruta, id).andExpect(status().isNotFound());
            deleteComo(admin, ruta, id).andExpect(status().isNotFound());
        }
    }
}
