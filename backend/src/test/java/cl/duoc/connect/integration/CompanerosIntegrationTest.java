package cl.duoc.connect.integration;

import cl.duoc.connect.infrastructure.persistence.entity.HabilidadEntity;
import cl.duoc.connect.infrastructure.persistence.entity.UsuarioEntity;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Perfil de compañero, recomendaciones y búsqueda entre estudiantes de la misma carrera. */
class CompanerosIntegrationTest extends IntegrationTest {

    private UsuarioEntity ana;
    private UsuarioEntity leo;
    private HabilidadEntity habilidad;

    @BeforeEach
    void crearUsuarios() {
        ana = nuevoEstudiante("Ana");
        leo = nuevoEstudiante("Leo");
        habilidad = nuevaHabilidad();
    }

    private Map<String, Object> perfil(boolean buscando) {
        Map<String, Object> body = new HashMap<>();
        body.put("bio", "  Me gusta el backend ");
        body.put("buscandoCompanero", buscando);
        body.put("visibilidad", "SOLO_CARRERA");
        body.put("asignaturaIds", List.of(asignatura.getId(), asignatura.getId()));
        body.put("habilidades", List.of(Map.of("habilidadId", habilidad.getId(), "nivel", "AVANZADO")));
        body.put("disponibilidades", List.of(Map.of("diaSemana", 0, "horaInicio", "18:00", "horaFin", "20:00")));
        return body;
    }

    private void guardar(UsuarioEntity usuario, boolean buscando) throws Exception {
        putComo(usuario, perfil(buscando), "/companeros/perfil").andExpect(status().isOk());
    }

    @Test
    @DisplayName("El perfil se guarda completo y volver a guardarlo no duplica datos")
    void guardarPerfil() throws Exception {
        getComo(ana, "/companeros/perfil").andExpect(jsonPath("$.data.buscandoCompanero").value(false));
        guardar(ana, true);
        guardar(ana, true);

        getComo(ana, "/companeros/perfil")
                .andExpect(jsonPath("$.data.bio").value("Me gusta el backend"))
                .andExpect(jsonPath("$.data.asignaturas.length()").value(1))
                .andExpect(jsonPath("$.data.habilidades.length()").value(1))
                .andExpect(jsonPath("$.data.habilidades[0].nivel").value("AVANZADO"))
                .andExpect(jsonPath("$.data.disponibilidades.length()").value(1));
    }

    @Test
    @DisplayName("Un horario que termina antes de empezar se rechaza sin perder el perfil anterior")
    void horarioInvalido() throws Exception {
        guardar(ana, true);
        Map<String, Object> invalido = perfil(true);
        invalido.put("bio", "Cambio que no debe quedar");
        invalido.put("disponibilidades",
                List.of(Map.of("diaSemana", 0, "horaInicio", "20:00", "horaFin", "18:00")));

        putComo(ana, invalido, "/companeros/perfil")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("HORARIO_INVALIDO"));
        getComo(ana, "/companeros/perfil")
                .andExpect(jsonPath("$.data.bio").value("Me gusta el backend"))
                .andExpect(jsonPath("$.data.disponibilidades.length()").value(1));
    }

    @Test
    @DisplayName("Las recomendaciones ordenan por compatibilidad y omiten a quienes no buscan compañero")
    void recomendaciones() throws Exception {
        UsuarioEntity eva = nuevoEstudiante("Eva");
        UsuarioEntity noBusca = nuevoEstudiante("Oculto");
        guardar(ana, true);
        guardar(leo, true);
        guardar(noBusca, false);
        putComo(eva, Map.of("buscandoCompanero", true, "visibilidad", "SOLO_CARRERA"), "/companeros/perfil");

        getComo(ana, "/companeros/recomendaciones?limit=50")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].usuarioId").value(leo.getId().toString()))
                .andExpect(jsonPath("$.data[0].asignaturasEnComun").value(1))
                .andExpect(jsonPath("$.data[*].usuarioId", hasItem(eva.getId().toString())))
                .andExpect(jsonPath("$.data[*].usuarioId", not(hasItem(ana.getId().toString()))))
                .andExpect(jsonPath("$.data[*].usuarioId", not(hasItem(noBusca.getId().toString()))));
    }

    @Test
    @DisplayName("La búsqueda filtra por asignatura y habilidad")
    void buscar() throws Exception {
        guardar(leo, true);

        getComo(ana, "/companeros/buscar?asignaturaId={a}&habilidadId={h}", asignatura.getId(), habilidad.getId())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].habilidadesDestacadas[0].nombre").value(habilidad.getNombre()));
        getComo(ana, "/companeros/buscar?habilidadId={h}", nuevaHabilidad().getId())
                .andExpect(jsonPath("$.data.length()").value(0));
    }

    @Test
    @DisplayName("El perfil de un compañero muestra la compatibilidad y nunca su correo")
    void perfilDeCompanero() throws Exception {
        guardar(ana, true);
        guardar(leo, true);

        getComo(ana, "/companeros/{id}/perfil", leo.getId())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.nombre").value("Leo"))
                .andExpect(jsonPath("$.data.matchScore").isNumber())
                .andExpect(jsonPath("$.data.email").doesNotExist());

        guardar(leo, false);
        getComo(ana, "/companeros/{id}/perfil", leo.getId()).andExpect(status().isNotFound());
        getComo(ana, "/companeros/{id}/perfil", UUID.randomUUID()).andExpect(status().isNotFound());
    }
}
