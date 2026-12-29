package cl.duoc.connect.integration;

import cl.duoc.connect.infrastructure.persistence.entity.UsuarioEntity;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Grupos de estudio de punta a punta: crear, buscar, unirse, editar, invitar, chatear y salir. */
class GruposIntegrationTest extends IntegrationTest {

    private UsuarioEntity ana;
    private UsuarioEntity leo;
    private UsuarioEntity eva;

    @BeforeEach
    void crearUsuarios() {
        ana = nuevoEstudiante("Ana");
        leo = nuevoEstudiante("Leo");
        eva = nuevoEstudiante("Eva");
    }

    private Map<String, Object> datosGrupo(String nombre, boolean privado, int cupo) {
        Map<String, Object> body = new HashMap<>();
        body.put("nombre", nombre);
        body.put("descripcion", "Repaso para la prueba");
        body.put("carreraId", carrera.getId());
        body.put("asignaturaId", asignatura.getId());
        body.put("maxMiembros", cupo);
        body.put("privado", privado);
        return body;
    }

    private ResultActions crear(UsuarioEntity creador, String nombre, boolean privado, int cupo) throws Exception {
        return postComo(creador, datosGrupo(nombre, privado, cupo), "/grupos").andExpect(status().isCreated());
    }

    private String crearGrupo(UsuarioEntity creador, boolean privado, int cupo) throws Exception {
        return leer(crear(creador, "Grupo " + sufijo(), privado, cupo), "$.data.id");
    }

    @Test
    @DisplayName("Quien crea el grupo queda como administrador y único integrante")
    void crearDejaAlCreadorComoAdministrador() throws Exception {
        crear(ana, "  Repaso SQL ", false, 5)
                .andExpect(jsonPath("$.data.nombre").value("Repaso SQL"))
                .andExpect(jsonPath("$.data.miembrosActuales").value(1))
                .andExpect(jsonPath("$.data.rolEnGrupo").value("ADMIN_GRUPO"))
                .andExpect(jsonPath("$.data.codigoInvitacion").isNotEmpty());
    }

    @Test
    @DisplayName("No se crea un grupo sin nombre, con cupo fuera de rango o con una asignatura de otra carrera")
    void crearInvalido() throws Exception {
        postComo(ana, datosGrupo(" ", false, 51), "/grupos")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.details[*].field", containsInAnyOrder("nombre", "maxMiembros")));

        Map<String, Object> otraCarrera = datosGrupo("Mezcla", false, 5);
        otraCarrera.put("asignaturaId", nuevaAsignatura(nuevaCarrera()).getId());
        postComo(ana, otraCarrera, "/grupos")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("ASIGNATURA_INVALID"));

        Map<String, Object> sinCarrera = datosGrupo("Fantasma", false, 5);
        sinCarrera.put("carreraId", UUID.randomUUID());
        postComo(ana, sinCarrera, "/grupos").andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("El buscador muestra los grupos públicos y solo los privados propios")
    void buscarRespetaPrivacidad() throws Exception {
        String clave = "clave" + sufijo();
        crear(ana, "Público " + clave, false, 5);
        crear(ana, "Privado " + clave, true, 5);

        getComo(leo, "/grupos?q={q}", clave.toUpperCase())
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].nombre").value("Público " + clave))
                .andExpect(jsonPath("$.data.content[0].esMiembro").value(false));
        getComo(ana, "/grupos?q={q}", clave).andExpect(jsonPath("$.data.totalElements").value(2));
        getComo(ana, "/grupos?carreraId={id}&size=1", carrera.getId())
                .andExpect(jsonPath("$.data.totalElements").value(2))
                .andExpect(jsonPath("$.data.content.length()").value(1))
                .andExpect(jsonPath("$.data.last").value(false));
    }

    @Test
    @DisplayName("Un grupo se llena al llegar a su cupo y nadie puede unirse dos veces")
    void unirseRespetaElCupo() throws Exception {
        String grupo = crearGrupo(ana, false, 2);

        postComo(leo, null, "/grupos/{id}/unirse", grupo)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.miembrosActuales").value(2))
                .andExpect(jsonPath("$.data.rolEnGrupo").value("MIEMBRO"));
        postComo(leo, null, "/grupos/{id}/unirse", grupo)
                .andExpect(status().isConflict()).andExpect(jsonPath("$.error.code").value("ALREADY_MEMBER"));
        postComo(eva, null, "/grupos/{id}/unirse", grupo)
                .andExpect(status().isConflict()).andExpect(jsonPath("$.error.code").value("GROUP_FULL"));
    }

    @Test
    @DisplayName("A un grupo privado solo se entra con su código")
    void grupoPrivadoExigeCodigo() throws Exception {
        ResultActions creado = crear(ana, "Privado " + sufijo(), true, 5);
        String grupo = leer(creado, "$.data.id");
        String codigo = leer(creado, "$.data.codigoInvitacion");

        getComo(leo, "/grupos/{id}", grupo).andExpect(status().isForbidden());
        postComo(leo, null, "/grupos/{id}/unirse", grupo)
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.error.code").value("INVALID_CODE"));
        getComo(leo, "/grupos/codigo/{codigo}", codigo.toLowerCase())
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.id").value(grupo));
        postComo(leo, Map.of("codigoInvitacion", " " + codigo.toLowerCase() + " "), "/grupos/unirse-por-codigo")
                .andExpect(status().isOk());
        getComo(leo, "/grupos/{id}", grupo)
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.esMiembro").value(true));
        getComo(leo, "/grupos/codigo/{codigo}", "NOEXISTE").andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("Solo el administrador del grupo puede editarlo")
    void editar() throws Exception {
        String grupo = crearGrupo(ana, false, 5);
        postComo(leo, null, "/grupos/{id}/unirse", grupo);
        Map<String, Object> cambios = datosGrupo("Nombre nuevo", true, 3);

        putComo(leo, cambios, "/grupos/{id}", grupo)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("GROUP_ADMIN_REQUIRED"));
        putComo(ana, cambios, "/grupos/{id}", grupo).andExpect(status().isOk());
        getComo(ana, "/grupos/{id}", grupo)
                .andExpect(jsonPath("$.data.nombre").value("Nombre nuevo"))
                .andExpect(jsonPath("$.data.privado").value(true))
                .andExpect(jsonPath("$.data.maxMiembros").value(3));
    }

    @Test
    @DisplayName("El chat y la lista de integrantes son solo para quienes están en el grupo")
    void chatSoloParaIntegrantes() throws Exception {
        String grupo = crearGrupo(ana, false, 5);
        postComo(leo, null, "/grupos/{id}/unirse", grupo);

        postComo(ana, Map.of("contenido", " ¡Hola! "), "/grupos/{id}/mensajes", grupo)
                .andExpect(status().isCreated());
        postComo(leo, Map.of("contenido", "Hola Ana"), "/grupos/{id}/mensajes", grupo);

        getComo(leo, "/grupos/{id}/mensajes", grupo)
                .andExpect(jsonPath("$.data.content[0].contenido").value("¡Hola!"))
                .andExpect(jsonPath("$.data.content[0].usuarioNombre").value("Ana"))
                .andExpect(jsonPath("$.data.content[1].contenido").value("Hola Ana"));
        getComo(leo, "/grupos/{id}/miembros", grupo)
                .andExpect(jsonPath("$.data[*].nombre", containsInAnyOrder("Ana", "Leo")));

        getComo(eva, "/grupos/{id}/mensajes", grupo).andExpect(status().isForbidden());
        getComo(eva, "/grupos/{id}/miembros", grupo).andExpect(status().isForbidden());
        postComo(eva, Map.of("contenido", "¿Puedo?"), "/grupos/{id}/mensajes", grupo)
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.error.code").value("NOT_MEMBER"));
        postComo(ana, Map.of("contenido", " "), "/grupos/{id}/mensajes", grupo).andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("Un mensaje notifica a los demás integrantes, no a quien lo escribió")
    void mensajeNotifica() throws Exception {
        String grupo = crearGrupo(ana, false, 5);
        postComo(leo, null, "/grupos/{id}/unirse", grupo);
        postComo(ana, Map.of("contenido", "Hola"), "/grupos/{id}/mensajes", grupo);

        getComo(leo, "/notificaciones")
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].tipo").value("MENSAJE_GRUPO"))
                .andExpect(jsonPath("$.data.content[0].enlace").value("/grupos/" + grupo));
        getComo(ana, "/notificaciones").andExpect(jsonPath("$.data.totalElements").value(0));
    }

    @Test
    @DisplayName("Invitar por correo informa el resultado de cada dirección y omite las repetidas")
    void invitarPorCorreo() throws Exception {
        String grupo = crearGrupo(ana, true, 5);
        String sinCuenta = "sin.cuenta." + sufijo() + "@duocuc.cl";

        postComo(ana, Map.of("emails", List.of(leo.getEmail(), leo.getEmail().toUpperCase(), sinCuenta,
                "x@gmail.com", ana.getEmail())), "/grupos/{id}/invitaciones", grupo)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(4));

        verify(emailPort, times(1)).sendGroupInvitationEmail(
                eq(leo.getEmail()), any(), eq("Ana"), contains("/grupos/unirse/"), any());
        verify(emailPort, times(1)).sendGroupInvitationEmail(eq(sinCuenta), any(), any(), any(), any());
        verify(emailPort, times(2)).sendGroupInvitationEmail(any(), any(), any(), any(), any());
        getComo(leo, "/notificaciones")
                .andExpect(jsonPath("$.data.content[0].tipo").value("INVITACION_GRUPO"));
        postComo(eva, Map.of("emails", List.of(leo.getEmail())), "/grupos/{id}/invitaciones", grupo)
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Si sale el administrador, el grupo sigue a cargo de otro integrante")
    void salirTraspasaLaAdministracion() throws Exception {
        String grupo = crearGrupo(ana, false, 5);
        postComo(leo, null, "/grupos/{id}/unirse", grupo);

        deleteComo(ana, "/grupos/{id}/salir", grupo)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.grupoEliminado").value(false))
                .andExpect(jsonPath("$.data.nuevoAdministrador").value("Leo"));
        getComo(leo, "/grupos/{id}", grupo)
                .andExpect(jsonPath("$.data.rolEnGrupo").value("ADMIN_GRUPO"))
                .andExpect(jsonPath("$.data.miembrosActuales").value(1));
        deleteComo(ana, "/grupos/{id}/salir", grupo).andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Si sale el último integrante, el grupo se elimina con su chat")
    void salirElUltimoEliminaElGrupo() throws Exception {
        String grupo = crearGrupo(ana, false, 5);
        postComo(ana, Map.of("contenido", "Nadie más por aquí"), "/grupos/{id}/mensajes", grupo);

        deleteComo(ana, "/grupos/{id}/salir", grupo)
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.grupoEliminado").value(true));
        getComo(ana, "/grupos/{id}", grupo).andExpect(status().isNotFound());
    }

    // ------------------------------------------------------------------ invitación directa desde el perfil

    private void buscarCompanero(UsuarioEntity usuario) throws Exception {
        putComo(usuario, Map.of("bio", "Busco equipo", "buscandoCompanero", true, "visibilidad", "SOLO_CARRERA"),
                "/companeros/perfil").andExpect(status().isOk());
    }

    @Test
    @DisplayName("Aceptar una invitación directa permite entrar a un grupo privado")
    void invitacionDirectaAceptada() throws Exception {
        buscarCompanero(leo);
        String grupo = crearGrupo(ana, true, 5);

        getComo(ana, "/companeros/{id}/grupos-invitables", leo.getId())
                .andExpect(jsonPath("$.data[0].grupoId").value(grupo))
                .andExpect(jsonPath("$.data[0].disponible").value(true));
        postComo(ana, Map.of("grupoId", grupo, "mensaje", "¿Te sumas?"), "/companeros/{id}/invitaciones", leo.getId())
                .andExpect(status().isOk());
        postComo(ana, Map.of("grupoId", grupo), "/companeros/{id}/invitaciones", leo.getId())
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("INVITACION_PENDIENTE"));

        String invitacion = leer(getComo(leo, "/invitaciones")
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].mensaje").value("¿Te sumas?"))
                .andExpect(jsonPath("$.data[0].invitadorNombre").value("Ana")), "$.data[0].id");
        postComo(eva, null, "/invitaciones/{id}/aceptar", invitacion).andExpect(status().isNotFound());
        postComo(leo, null, "/invitaciones/{id}/aceptar", invitacion)
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.estado").value("ACEPTADA"));

        getComo(leo, "/grupos/{id}", grupo).andExpect(jsonPath("$.data.esMiembro").value(true));
        getComo(ana, "/notificaciones")
                .andExpect(jsonPath("$.data.content[*].tipo", hasItem("RESPUESTA_INVITACION")));
        postComo(leo, null, "/invitaciones/{id}/rechazar", invitacion).andExpect(status().isConflict());
    }

    @Test
    @DisplayName("Rechazar una invitación directa no agrega a la persona al grupo")
    void invitacionDirectaRechazada() throws Exception {
        buscarCompanero(leo);
        String grupo = crearGrupo(ana, false, 5);
        postComo(ana, Map.of("grupoId", grupo), "/companeros/{id}/invitaciones", leo.getId());
        String invitacion = leer(getComo(leo, "/invitaciones"), "$.data[0].id");

        postComo(leo, null, "/invitaciones/{id}/rechazar", invitacion)
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.estado").value("RECHAZADA"));
        getComo(leo, "/invitaciones").andExpect(jsonPath("$.data.length()").value(0));
        getComo(ana, "/grupos/{id}/miembros", grupo).andExpect(jsonPath("$.data[*].nombre", not(hasItem("Leo"))));
    }
}
