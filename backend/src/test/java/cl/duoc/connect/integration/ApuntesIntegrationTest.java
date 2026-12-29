package cl.duoc.connect.integration;

import cl.duoc.connect.infrastructure.persistence.entity.AsignaturaEntity;
import cl.duoc.connect.infrastructure.persistence.entity.UsuarioEntity;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.ResultActions;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Banco de apuntes: subir, buscar, descargar, valorar y compartir. */
class ApuntesIntegrationTest extends IntegrationTest {

    private UsuarioEntity autora;
    private UsuarioEntity lector;

    @BeforeEach
    void crearUsuarios() {
        autora = nuevoEstudiante("Autora");
        lector = nuevoEstudiante("Lector");
    }

    private ResultActions subir(MockMultipartFile archivo, String titulo, AsignaturaEntity deAsignatura)
            throws Exception {
        return mvc.perform(multipart(API + "/apuntes").file(archivo)
                .param("titulo", titulo)
                .param("descripcion", " Resumen de la unidad ")
                .param("carreraId", carrera.getId().toString())
                .param("asignaturaId", deAsignatura.getId().toString())
                .header("Authorization", bearer(autora)));
    }

    private String subirApunte(String titulo) throws Exception {
        return leer(subir(pdf("apunte.pdf"), titulo, asignatura).andExpect(status().isCreated()), "$.data.id");
    }

    @Test
    @DisplayName("El PDF subido se descarga igual, con su nombre, y suma al contador")
    void subirYDescargar() throws Exception {
        String id = leer(subir(pdf("Álgebra lineal.pdf"), " Álgebra ", asignatura)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.titulo").value("Álgebra"))
                .andExpect(jsonPath("$.data.descripcion").value("Resumen de la unidad"))
                .andExpect(jsonPath("$.data.usuarioNombre").value("Autora")), "$.data.id");

        getComo(lector, "/apuntes/{id}/descargar", id)
                .andExpect(status().isOk())
                .andExpect(content().contentType("application/pdf"))
                .andExpect(header().string("Content-Disposition", containsString("attachment")))
                .andExpect(content().bytes("%PDF-1.4 contenido".getBytes(StandardCharsets.UTF_8)));
        getComo(lector, "/apuntes/{id}", id).andExpect(jsonPath("$.data.descargas").value(1));
    }

    @Test
    @DisplayName("Un archivo que no es PDF se rechaza aunque su nombre termine en .pdf")
    void archivoFalso() throws Exception {
        subir(new MockMultipartFile("file", "virus.pdf", "application/pdf", "MZ...".getBytes()), "Falso", asignatura)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.message").value("El archivo no es un PDF válido"));
        subir(new MockMultipartFile("file", "vacio.pdf", "application/pdf", new byte[0]), "Vacío", asignatura)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("FILE_EMPTY"));
    }

    @Test
    @DisplayName("Subir exige título y una asignatura de la carrera elegida")
    void datosInvalidos() throws Exception {
        subir(pdf("a.pdf"), "  ", asignatura)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.message").value("El título es obligatorio"));
        subir(pdf("a.pdf"), "Cruzado", nuevaAsignatura(nuevaCarrera()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("ASIGNATURA_INVALID"));
        mvc.perform(multipart(API + "/apuntes").param("titulo", "Sin archivo")
                        .param("carreraId", carrera.getId().toString())
                        .param("asignaturaId", asignatura.getId().toString())
                        .header("Authorization", bearer(autora)))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("La búsqueda filtra por texto y asignatura, y muestra mi valoración")
    void buscar() throws Exception {
        String clave = "clave" + sufijo();
        String id = subirApunte("Derivadas " + clave);
        subirApunte("Otro tema");
        putComo(lector, Map.of("puntuacion", 4), "/apuntes/{id}/valoracion", id).andExpect(status().isOk());

        getComo(lector, "/apuntes?q={q}", clave.toUpperCase())
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].id").value(id))
                .andExpect(jsonPath("$.data.content[0].miValoracion").value(4));
        getComo(lector, "/apuntes?carreraId={c}&asignaturaId={a}", carrera.getId(), asignatura.getId())
                .andExpect(jsonPath("$.data.totalElements").value(2));
        getComo(lector, "/apuntes?q={q}", "nada" + sufijo())
                .andExpect(jsonPath("$.data.totalElements").value(0));
    }

    @Test
    @DisplayName("El promedio se recalcula con cada valoración y una persona cuenta una sola vez")
    void valorar() throws Exception {
        String id = subirApunte("Para valorar");
        putComo(lector, Map.of("puntuacion", 2), "/apuntes/{id}/valoracion", id);
        putComo(lector, Map.of("puntuacion", 5), "/apuntes/{id}/valoracion", id);
        putComo(nuevoEstudiante("Eva"), Map.of("puntuacion", 4), "/apuntes/{id}/valoracion", id)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.promedioValoracion").value(4.5))
                .andExpect(jsonPath("$.data.totalValoraciones").value(2));

        putComo(autora, Map.of("puntuacion", 5), "/apuntes/{id}/valoracion", id)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("RATING_OWN_NOTE"));
        putComo(lector, Map.of("puntuacion", 6), "/apuntes/{id}/valoracion", id)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.details[0].message").value("La puntuación máxima es 5"));
    }

    @Test
    @DisplayName("Compartir envía el correo, notifica a quien tiene cuenta y rechaza correos externos")
    void compartir() throws Exception {
        String id = subirApunte("Para compartir");

        postComo(autora, Map.of("emails", List.of(lector.getEmail(), "externo@gmail.com"), "mensaje", " Te sirve "),
                "/apuntes/{id}/compartir", id)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(2));

        verify(emailPort).sendNoteShareEmail(eq(lector.getEmail()), eq("Para compartir"),
                eq(asignatura.getNombre()), eq("Autora"), contains("/apuntes/" + id), eq("Te sirve"));
        verify(emailPort, times(1)).sendNoteShareEmail(any(), any(), any(), any(), any(), any());
        getComo(lector, "/notificaciones")
                .andExpect(jsonPath("$.data.content[0].tipo").value("APUNTE_COMPARTIDO"))
                .andExpect(jsonPath("$.data.content[0].enlace").value("/apuntes/" + id));
        postComo(autora, Map.of("emails", List.of()), "/apuntes/{id}/compartir", id)
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("Un apunte inexistente responde 404")
    void inexistente() throws Exception {
        getComo(lector, "/apuntes/{id}", UUID.randomUUID()).andExpect(status().isNotFound());
        getComo(lector, "/apuntes/{id}/descargar", UUID.randomUUID()).andExpect(status().isNotFound());
    }
}
