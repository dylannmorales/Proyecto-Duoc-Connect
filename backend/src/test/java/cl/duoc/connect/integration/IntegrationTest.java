package cl.duoc.connect.integration;

import cl.duoc.connect.application.port.out.EmailPort;
import cl.duoc.connect.domain.enums.RolUsuario;
import cl.duoc.connect.infrastructure.persistence.entity.AsignaturaEntity;
import cl.duoc.connect.infrastructure.persistence.entity.CarreraEntity;
import cl.duoc.connect.infrastructure.persistence.entity.HabilidadEntity;
import cl.duoc.connect.infrastructure.persistence.entity.SedeEntity;
import cl.duoc.connect.infrastructure.persistence.entity.UsuarioEntity;
import cl.duoc.connect.infrastructure.persistence.repository.AsignaturaJpaRepository;
import cl.duoc.connect.infrastructure.persistence.repository.CarreraJpaRepository;
import cl.duoc.connect.infrastructure.persistence.repository.HabilidadJpaRepository;
import cl.duoc.connect.infrastructure.persistence.repository.SedeJpaRepository;
import cl.duoc.connect.infrastructure.persistence.repository.UsuarioJpaRepository;
import cl.duoc.connect.infrastructure.security.JwtTokenProvider;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/**
 * Base de las pruebas de integración: levanta la aplicación completa (controladores, seguridad JWT, servicios y
 * base de datos) y la llama por HTTP, igual que el frontend. Solo se simula el envío de correos.
 *
 * <p>Usa PostgreSQL con las migraciones reales y no H2, porque las entidades dependen de los tipos enumerados, los
 * votos con {@code ON CONFLICT} y el borrado en cascada de PostgreSQL. Ver {@link RequierePostgres}.</p>
 *
 * <p>Cada prueba crea su propia carrera y sus propios usuarios, así no depende de los datos de las demás.</p>
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles({"test", "postgres"})
@RequierePostgres
abstract class IntegrationTest {

    protected static final String API = "/api/v1";
    protected static final String PASSWORD = "Clave-segura-1";

    @Autowired protected MockMvc mvc;
    @Autowired protected ObjectMapper json;
    @Autowired protected JwtTokenProvider jwt;
    @Autowired protected PasswordEncoder passwordEncoder;
    @Autowired protected UsuarioJpaRepository usuarios;
    @Autowired protected CarreraJpaRepository carreras;
    @Autowired protected SedeJpaRepository sedes;
    @Autowired protected AsignaturaJpaRepository asignaturas;
    @Autowired protected HabilidadJpaRepository habilidades;
    @MockBean protected EmailPort emailPort;

    protected CarreraEntity carrera;
    protected SedeEntity sede;
    protected AsignaturaEntity asignatura;

    @BeforeEach
    void crearCatalogo() {
        carrera = nuevaCarrera();
        asignatura = nuevaAsignatura(carrera);
        sede = new SedeEntity();
        sede.setId(UUID.randomUUID());
        sede.setNombre("Sede " + sufijo());
        sede.setCiudad("Santiago");
        sede.setCreatedAt(Instant.now());
        sedes.save(sede);
    }

    // ------------------------------------------------------------------ datos

    protected static String sufijo() {
        return UUID.randomUUID().toString().substring(0, 8);
    }

    protected CarreraEntity nuevaCarrera() {
        CarreraEntity nueva = new CarreraEntity();
        nueva.setId(UUID.randomUUID());
        nueva.setCodigo("C" + sufijo());
        nueva.setNombre("Carrera " + sufijo());
        nueva.setCreatedAt(Instant.now());
        return carreras.save(nueva);
    }

    protected AsignaturaEntity nuevaAsignatura(CarreraEntity deCarrera) {
        AsignaturaEntity nueva = new AsignaturaEntity();
        nueva.setId(UUID.randomUUID());
        nueva.setCodigo("A" + sufijo());
        nueva.setNombre("Asignatura " + sufijo());
        nueva.setCarrera(deCarrera);
        nueva.setCreatedAt(Instant.now());
        return asignaturas.save(nueva);
    }

    protected HabilidadEntity nuevaHabilidad() {
        HabilidadEntity nueva = new HabilidadEntity();
        nueva.setId(UUID.randomUUID());
        nueva.setNombre("Habilidad " + sufijo());
        nueva.setCreatedAt(Instant.now());
        return habilidades.save(nueva);
    }

    protected UsuarioEntity nuevoEstudiante(String nombre) {
        return nuevoUsuario(nombre, RolUsuario.ESTUDIANTE);
    }

    protected UsuarioEntity nuevoAdministrador() {
        return nuevoUsuario("Admin", RolUsuario.ADMINISTRADOR);
    }

    private UsuarioEntity nuevoUsuario(String nombre, RolUsuario rol) {
        UsuarioEntity usuario = new UsuarioEntity();
        usuario.setNombre(nombre);
        usuario.setEmail(nombre.toLowerCase() + "." + sufijo() + "@duocuc.cl");
        usuario.setPasswordHash(passwordEncoder.encode(PASSWORD));
        usuario.setCarrera(carrera);
        usuario.setSede(sede);
        usuario.setSemestre((short) 5);
        usuario.setRol(rol);
        usuario.setActivo(true);
        return usuarios.save(usuario);
    }

    protected static MockMultipartFile pdf(String nombreArchivo) {
        return new MockMultipartFile("file", nombreArchivo, MediaType.APPLICATION_PDF_VALUE,
                "%PDF-1.4 contenido".getBytes(StandardCharsets.UTF_8));
    }

    // ------------------------------------------------------------------ peticiones

    protected String bearer(UsuarioEntity usuario) {
        return "Bearer " + jwt.generateAccessToken(usuario.getId(), usuario.getEmail());
    }

    /** Ejecuta la petición con la sesión del usuario ({@code null}: sin sesión) y el cuerpo en JSON, si hay. */
    protected ResultActions llamar(MockHttpServletRequestBuilder peticion, UsuarioEntity usuario, Object body)
            throws Exception {
        if (usuario != null) {
            peticion.header(HttpHeaders.AUTHORIZATION, bearer(usuario));
        }
        if (body != null) {
            peticion.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
        }
        return mvc.perform(peticion);
    }

    protected ResultActions getComo(UsuarioEntity usuario, String ruta, Object... vars) throws Exception {
        return llamar(get(API + ruta, vars), usuario, null);
    }

    protected ResultActions postComo(UsuarioEntity usuario, Object body, String ruta, Object... vars) throws Exception {
        return llamar(post(API + ruta, vars), usuario, body);
    }

    protected ResultActions putComo(UsuarioEntity usuario, Object body, String ruta, Object... vars) throws Exception {
        return llamar(put(API + ruta, vars), usuario, body);
    }

    protected ResultActions patchComo(UsuarioEntity usuario, Object body, String ruta, Object... vars)
            throws Exception {
        return llamar(patch(API + ruta, vars), usuario, body);
    }

    protected ResultActions deleteComo(UsuarioEntity usuario, String ruta, Object... vars) throws Exception {
        return llamar(delete(API + ruta, vars), usuario, null);
    }

    /** Lee un valor de la respuesta, por ejemplo {@code leer(respuesta, "$.data.id")}. */
    protected static <T> T leer(ResultActions respuesta, String jsonPath) throws Exception {
        return JsonPath.read(respuesta.andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8), jsonPath);
    }
}
