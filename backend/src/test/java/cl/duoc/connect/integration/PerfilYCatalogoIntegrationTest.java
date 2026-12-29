package cl.duoc.connect.integration;

import cl.duoc.connect.infrastructure.persistence.entity.HabilidadEntity;
import cl.duoc.connect.infrastructure.persistence.entity.UsuarioEntity;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Perfil propio, foto de perfil, perfil público y catálogos. */
class PerfilYCatalogoIntegrationTest extends IntegrationTest {

    @Test
    @DisplayName("Editar el perfil guarda los cambios")
    void editarPerfil() throws Exception {
        UsuarioEntity ana = nuevoEstudiante("Ana");

        putComo(ana, Map.of("nombre", " Ana María ", "carreraId", carrera.getId(), "sedeId", sede.getId(),
                "semestre", 6), "/usuarios/me").andExpect(status().isOk());

        getComo(ana, "/usuarios/me")
                .andExpect(jsonPath("$.data.nombre").value("Ana María"))
                .andExpect(jsonPath("$.data.semestre").value(6))
                .andExpect(jsonPath("$.data.sedeNombre").value(sede.getNombre()));
    }

    @Test
    @DisplayName("Editar el perfil con una sede inexistente responde 404 y no cambia nada")
    void editarPerfilSedeInexistente() throws Exception {
        UsuarioEntity ana = nuevoEstudiante("Ana");

        putComo(ana, Map.of("nombre", "Otro", "carreraId", carrera.getId(), "sedeId", UUID.randomUUID(),
                "semestre", 6), "/usuarios/me")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("SEDE_NOT_FOUND"));
        getComo(ana, "/usuarios/me").andExpect(jsonPath("$.data.nombre").value("Ana"));
    }

    @Test
    @DisplayName("La foto subida queda publicada y al cambiarla se borra la anterior")
    void fotoDePerfil() throws Exception {
        UsuarioEntity ana = nuevoEstudiante("Ana");
        byte[] imagen = {1, 2, 3, 4};

        String primera = subirFoto(ana, imagen);
        mvc.perform(get(primera)).andExpect(status().isOk()).andExpect(content().bytes(imagen));

        String segunda = subirFoto(ana, new byte[]{9, 9});
        mvc.perform(get(segunda)).andExpect(status().isOk());
        getComo(ana, "/usuarios/me").andExpect(jsonPath("$.data.fotoUrl").value(segunda));
        assertThat(primera).isNotEqualTo(segunda);
        assertThat(mvc.perform(get(primera)).andReturn().getResponse().getStatus())
                .isNotEqualTo(200);
    }

    private String subirFoto(UsuarioEntity usuario, byte[] imagen) throws Exception {
        return leer(mvc.perform(multipart(API + "/usuarios/me/foto")
                        .file(new MockMultipartFile("file", "foto.png", "image/png", imagen))
                        .header("Authorization", bearer(usuario)))
                .andExpect(status().isOk()), "$.data.fotoUrl");
    }

    @Test
    @DisplayName("La foto de perfil no acepta archivos que no sean imágenes")
    void fotoInvalida() throws Exception {
        mvc.perform(multipart(API + "/usuarios/me/foto").file(pdf("documento.pdf"))
                        .header("Authorization", bearer(nuevoEstudiante("Ana"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("FILE_INVALID_TYPE"));
    }

    @Test
    @DisplayName("El perfil público de una cuenta desactivada no se muestra")
    void perfilPublico() throws Exception {
        UsuarioEntity ana = nuevoEstudiante("Ana");
        UsuarioEntity leo = nuevoEstudiante("Leo");
        getComo(ana, "/usuarios/{id}", leo.getId())
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.nombre").value("Leo"));

        leo.setActivo(false);
        usuarios.save(leo);
        getComo(ana, "/usuarios/{id}", leo.getId()).andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("Los catálogos del formulario de registro se consultan sin sesión")
    void catalogos() throws Exception {
        HabilidadEntity habilidad = nuevaHabilidad();

        getComo(null, "/catalogos/carreras").andExpect(jsonPath("$.data[*].nombre", hasItem(carrera.getNombre())));
        getComo(null, "/catalogos/sedes").andExpect(jsonPath("$.data[*].nombre", hasItem(sede.getNombre())));
        getComo(null, "/catalogos/habilidades")
                .andExpect(jsonPath("$.data[*].nombre", hasItem(habilidad.getNombre())));
        getComo(null, "/catalogos/asignaturas?carreraId={id}", carrera.getId())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].nombre").value(asignatura.getNombre()));
        getComo(null, "/catalogos/asignaturas?carreraId={id}", UUID.randomUUID()).andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("Los parámetros mal escritos o ausentes responden 400 con un mensaje claro")
    void parametrosInvalidos() throws Exception {
        getComo(null, "/catalogos/asignaturas?carreraId=no-es-un-id")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.message").value("El valor de 'carreraId' no es válido"));
        getComo(null, "/catalogos/asignaturas")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.message").value("Falta el parámetro obligatorio 'carreraId'"));
    }
}
