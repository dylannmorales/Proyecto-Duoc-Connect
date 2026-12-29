package cl.duoc.connect.integration;

import cl.duoc.connect.infrastructure.persistence.entity.UsuarioEntity;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.web.servlet.ResultActions;

import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Registro, inicio de sesión, renovación del token, recuperación de contraseña y rutas protegidas. */
class AuthIntegrationTest extends IntegrationTest {

    private String formToken() throws Exception {
        return leer(getComo(null, "/auth/form-token"), "$.data.token");
    }

    private ResultActions login(String email, String password) throws Exception {
        return postComo(null, Map.of("email", email, "password", password, "securityToken", formToken()),
                "/auth/login");
    }

    private Map<String, Object> registro(String email) throws Exception {
        Map<String, Object> body = new HashMap<>();
        body.put("nombre", "  Nueva Estudiante ");
        body.put("email", email);
        body.put("password", PASSWORD);
        body.put("carreraId", carrera.getId());
        body.put("sedeId", sede.getId());
        body.put("semestre", 3);
        body.put("securityToken", formToken());
        return body;
    }

    @Test
    @DisplayName("Registrarse entrega un token que sirve de inmediato para usar la API")
    void registroYUsoDelToken() throws Exception {
        String email = "nueva." + sufijo() + "@duocuc.cl";

        ResultActions respuesta = postComo(null, registro(email), "/auth/register")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.user.nombre").value("Nueva Estudiante"))
                .andExpect(jsonPath("$.data.user.rol").value("ESTUDIANTE"));

        String accessToken = leer(respuesta, "$.data.accessToken");
        mvc.perform(get(API + "/usuarios/me").header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.email").value(email))
                .andExpect(jsonPath("$.data.carreraId").value(carrera.getId().toString()));
        assertThat(usuarios.findByEmailIgnoreCase(email).orElseThrow().getPasswordHash())
                .isNotEqualTo(PASSWORD).startsWith("$2");
    }

    @Test
    @DisplayName("El registro rechaza correos no institucionales, contraseñas cortas y semestres fuera de rango")
    void registroInvalido() throws Exception {
        Map<String, Object> body = registro("alguien@gmail.com");
        body.put("password", "corta");
        body.put("semestre", 9);

        postComo(null, body, "/auth/register")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.error.details[*].field", hasItem("email")))
                .andExpect(jsonPath("$.error.details[*].field", hasItem("password")))
                .andExpect(jsonPath("$.error.details[*].field", hasItem("semestre")));
    }

    @Test
    @DisplayName("No se puede registrar dos veces el mismo correo, aunque cambien las mayúsculas")
    void correoDuplicado() throws Exception {
        UsuarioEntity existente = nuevoEstudiante("Repetida");
        String mismoCorreo = existente.getEmail().substring(0, 1).toUpperCase() + existente.getEmail().substring(1);

        postComo(null, registro(mismoCorreo), "/auth/register")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("EMAIL_EXISTS"));
    }

    @Test
    @DisplayName("Iniciar sesión funciona con la clave correcta y responde 401 con una incorrecta")
    void inicioDeSesion() throws Exception {
        UsuarioEntity ana = nuevoEstudiante("Ana");

        login(ana.getEmail(), PASSWORD)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.user.id").value(ana.getId().toString()));
        login(ana.getEmail(), "otra-clave-123")
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.message").value("Credenciales inválidas"));
        login("no.existe." + sufijo() + "@duocuc.cl", PASSWORD).andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("El token del formulario se puede usar una sola vez")
    void tokenDeFormularioDeUnSoloUso() throws Exception {
        UsuarioEntity ana = nuevoEstudiante("Ana");
        Map<String, String> body = Map.of("email", ana.getEmail(), "password", PASSWORD, "securityToken", formToken());

        postComo(null, body, "/auth/login").andExpect(status().isOk());
        postComo(null, body, "/auth/login")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_SECURITY_TOKEN"));
    }

    @Test
    @DisplayName("El refresh token renueva la sesión, pero no sirve para llamar a la API ni al revés")
    void refreshToken() throws Exception {
        UsuarioEntity ana = nuevoEstudiante("Ana");
        ResultActions sesion = login(ana.getEmail(), PASSWORD);
        String refresh = leer(sesion, "$.data.refreshToken");
        String access = leer(sesion, "$.data.accessToken");

        postComo(null, Map.of("refreshToken", refresh), "/auth/refresh")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.accessToken").isNotEmpty());
        postComo(null, Map.of("refreshToken", access), "/auth/refresh")
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("INVALID_TOKEN"));
        mvc.perform(get(API + "/usuarios/me").header("Authorization", "Bearer " + refresh))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Recuperar la contraseña: el enlace del correo cambia la clave y no se puede reutilizar")
    void recuperarContrasena() throws Exception {
        UsuarioEntity ana = nuevoEstudiante("Ana");
        postComo(null, Map.of("email", ana.getEmail()), "/auth/forgot-password").andExpect(status().isOk());

        ArgumentCaptor<String> enlace = ArgumentCaptor.forClass(String.class);
        verify(emailPort).sendPasswordResetEmail(eq(ana.getEmail()), enlace.capture());
        String token = enlace.getValue().substring(enlace.getValue().indexOf("token=") + 6);
        Map<String, String> cambio = Map.of("token", token, "newPassword", "Nueva-clave-9");

        postComo(null, cambio, "/auth/reset-password").andExpect(status().isOk());
        login(ana.getEmail(), PASSWORD).andExpect(status().isUnauthorized());
        login(ana.getEmail(), "Nueva-clave-9").andExpect(status().isOk());
        postComo(null, cambio, "/auth/reset-password")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("RESET_TOKEN_INVALID"));
    }

    @Test
    @DisplayName("Pedir recuperación con un correo desconocido responde igual y no envía nada")
    void recuperarNoRevelaCuentas() throws Exception {
        postComo(null, Map.of("email", "nadie." + sufijo() + "@duocuc.cl"), "/auth/forgot-password")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.message").isNotEmpty());
        verify(emailPort, never()).sendPasswordResetEmail(any(), any());
    }

    @Test
    @DisplayName("Sin sesión, las rutas privadas responden 401 y las públicas siguen disponibles")
    void rutasProtegidas() throws Exception {
        for (String ruta : new String[]{"/usuarios/me", "/grupos", "/apuntes", "/foro/preguntas",
                "/companeros/recomendaciones", "/notificaciones", "/invitaciones", "/admin/stats"}) {
            getComo(null, ruta)
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));
        }
        getComo(null, "/status").andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("UP"));
    }

    @Test
    @DisplayName("Una cuenta desactivada pierde el acceso aunque su token siga vigente")
    void cuentaDesactivada() throws Exception {
        UsuarioEntity ana = nuevoEstudiante("Ana");
        getComo(ana, "/usuarios/me").andExpect(status().isOk());

        ana.setActivo(false);
        usuarios.save(ana);

        getComo(ana, "/usuarios/me").andExpect(status().isUnauthorized());
        login(ana.getEmail(), PASSWORD)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("USER_INACTIVE"));
    }
}
