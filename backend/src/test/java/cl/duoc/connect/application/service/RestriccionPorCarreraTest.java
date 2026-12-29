package cl.duoc.connect.application.service;

import cl.duoc.connect.application.dto.request.CrearPreguntaRequest;
import cl.duoc.connect.application.dto.request.CreateGrupoRequest;
import cl.duoc.connect.application.dto.request.InvitarCompaneroRequest;
import cl.duoc.connect.application.dto.request.UnirseGrupoRequest;
import cl.duoc.connect.application.dto.request.UpdateCarreraRequest;
import cl.duoc.connect.application.dto.request.UpdateGrupoRequest;
import cl.duoc.connect.application.dto.request.UpdatePerfilProyectoRequest;
import cl.duoc.connect.application.dto.request.UpdateProfileRequest;
import cl.duoc.connect.application.dto.response.AdminUsuarioResponse;
import cl.duoc.connect.application.dto.response.GrupoInvitableResponse;
import cl.duoc.connect.application.dto.response.InvitacionResponse;
import cl.duoc.connect.application.mapper.ApunteMapper;
import cl.duoc.connect.application.mapper.GrupoMapper;
import cl.duoc.connect.application.mapper.UsuarioMapper;
import cl.duoc.connect.application.port.out.EmailPort;
import cl.duoc.connect.application.port.out.FileStoragePort;
import cl.duoc.connect.domain.enums.EstadoInvitacion;
import cl.duoc.connect.domain.enums.RolGrupo;
import cl.duoc.connect.domain.enums.RolUsuario;
import cl.duoc.connect.domain.enums.VisibilidadPerfil;
import cl.duoc.connect.domain.exception.BusinessException;
import cl.duoc.connect.domain.exception.EntityNotFoundException;
import cl.duoc.connect.domain.service.MatchingService;
import cl.duoc.connect.infrastructure.persistence.entity.ApunteEntity;
import cl.duoc.connect.infrastructure.persistence.entity.AsignaturaEntity;
import cl.duoc.connect.infrastructure.persistence.entity.CarreraEntity;
import cl.duoc.connect.infrastructure.persistence.entity.GrupoEstudioEntity;
import cl.duoc.connect.infrastructure.persistence.entity.GrupoMiembroEntity;
import cl.duoc.connect.infrastructure.persistence.entity.InvitacionDirectaEntity;
import cl.duoc.connect.infrastructure.persistence.entity.PerfilProyectoEntity;
import cl.duoc.connect.infrastructure.persistence.entity.PreguntaEntity;
import cl.duoc.connect.infrastructure.persistence.entity.RespuestaEntity;
import cl.duoc.connect.infrastructure.persistence.entity.UsuarioEntity;
import cl.duoc.connect.infrastructure.persistence.repository.ApunteJpaRepository;
import cl.duoc.connect.infrastructure.persistence.repository.AsignaturaJpaRepository;
import cl.duoc.connect.infrastructure.persistence.repository.CarreraJpaRepository;
import cl.duoc.connect.infrastructure.persistence.repository.DisponibilidadJpaRepository;
import cl.duoc.connect.infrastructure.persistence.repository.GrupoEstudioJpaRepository;
import cl.duoc.connect.infrastructure.persistence.repository.GrupoMiembroJpaRepository;
import cl.duoc.connect.infrastructure.persistence.repository.HabilidadJpaRepository;
import cl.duoc.connect.infrastructure.persistence.repository.InvitacionDirectaJpaRepository;
import cl.duoc.connect.infrastructure.persistence.repository.MensajeGrupoJpaRepository;
import cl.duoc.connect.infrastructure.persistence.repository.PerfilProyectoJpaRepository;
import cl.duoc.connect.infrastructure.persistence.repository.PreguntaJpaRepository;
import cl.duoc.connect.infrastructure.persistence.repository.RespuestaJpaRepository;
import cl.duoc.connect.infrastructure.persistence.repository.SedeJpaRepository;
import cl.duoc.connect.infrastructure.persistence.repository.UsuarioAsignaturaJpaRepository;
import cl.duoc.connect.infrastructure.persistence.repository.UsuarioHabilidadJpaRepository;
import cl.duoc.connect.infrastructure.persistence.repository.UsuarioJpaRepository;
import cl.duoc.connect.infrastructure.persistence.repository.ValoracionApunteJpaRepository;
import cl.duoc.connect.support.TestData;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.data.domain.Page;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Observación de la comisión: el estudiante no cambia de carrera por su cuenta y solo ve personas y
 * contenido de la suya. El administrador no tiene la restricción y puede corregir una carrera.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class RestriccionPorCarreraTest {

    @Mock private UsuarioJpaRepository usuarioRepository;
    @Mock private CarreraJpaRepository carreraRepository;
    @Mock private SedeJpaRepository sedeRepository;
    @Mock private AsignaturaJpaRepository asignaturaRepository;
    @Mock private ApunteJpaRepository apunteRepository;
    @Mock private ValoracionApunteJpaRepository valoracionRepository;
    @Mock private PreguntaJpaRepository preguntaRepository;
    @Mock private RespuestaJpaRepository respuestaRepository;
    @Mock private GrupoEstudioJpaRepository grupoRepository;
    @Mock private GrupoMiembroJpaRepository miembroRepository;
    @Mock private MensajeGrupoJpaRepository mensajeRepository;
    @Mock private InvitacionDirectaJpaRepository invitacionRepository;
    @Mock private PerfilProyectoJpaRepository perfilRepository;
    @Mock private UsuarioAsignaturaJpaRepository usuarioAsignaturaRepository;
    @Mock private UsuarioHabilidadJpaRepository usuarioHabilidadRepository;
    @Mock private DisponibilidadJpaRepository disponibilidadRepository;
    @Mock private HabilidadJpaRepository habilidadRepository;
    @Mock private SimpMessagingTemplate messagingTemplate;
    @Mock private NotificacionService notificacionService;
    @Mock private EmailPort emailPort;
    @Mock private FileStoragePort fileStoragePort;

    private CarreraEntity informatica;
    private CarreraEntity robotica;
    private AsignaturaEntity asignaturaRobotica;
    private UsuarioEntity estudiante;
    private UsuarioEntity ajeno;
    private UsuarioEntity admin;

    @BeforeEach
    void setUp() {
        informatica = carrera("Ingeniería en Informática");
        robotica = carrera("Ingeniería en Automatización y Robótica");
        asignaturaRobotica = TestData.asignatura("Robótica", robotica);
        when(asignaturaRepository.findByIdWithCarrera(asignaturaRobotica.getId())).thenReturn(Optional.of(asignaturaRobotica));
        when(asignaturaRepository.findById(asignaturaRobotica.getId())).thenReturn(Optional.of(asignaturaRobotica));

        estudiante = usuario("Camila Informatica", informatica, RolUsuario.ESTUDIANTE);
        ajeno = usuario("Rodrigo Robotica", robotica, RolUsuario.ESTUDIANTE);
        admin = usuario("Admin Plataforma", informatica, RolUsuario.ADMINISTRADOR);
        when(usuarioRepository.save(any())).thenAnswer(i -> i.getArgument(0));
        TestData.loginComo(estudiante);
    }

    @AfterEach
    void limpiarSesion() {
        SecurityContextHolder.clearContext();
    }

    private CarreraEntity carrera(String nombre) {
        CarreraEntity carrera = TestData.carrera(nombre);
        when(carreraRepository.findById(carrera.getId())).thenReturn(Optional.of(carrera));
        when(carreraRepository.existsById(carrera.getId())).thenReturn(true);
        return carrera;
    }

    private UsuarioEntity usuario(String nombre, CarreraEntity carrera, RolUsuario rol) {
        UsuarioEntity usuario = TestData.usuario(nombre, carrera);
        usuario.setRol(rol);
        when(usuarioRepository.findById(usuario.getId())).thenReturn(Optional.of(usuario));
        when(usuarioRepository.findByIdWithRelations(usuario.getId())).thenReturn(Optional.of(usuario));
        when(usuarioRepository.findByEmailIgnoreCase(usuario.getEmail())).thenReturn(Optional.of(usuario));
        when(sedeRepository.findById(usuario.getSede().getId())).thenReturn(Optional.of(usuario.getSede()));
        return usuario;
    }

    private static void restringido(ThrowingCallable accion) {
        assertThatThrownBy(accion).isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo("CARRERA_RESTRINGIDA");
    }

    @Nested
    @DisplayName("Perfil de usuario")
    class Perfil {

        private UsuarioService service;

        @BeforeEach
        void crear() {
            service = new UsuarioService(usuarioRepository, carreraRepository, sedeRepository, new UsuarioMapper(), fileStoragePort);
        }

        private UpdateProfileRequest datos(UsuarioEntity usuario, UUID carreraId) {
            UpdateProfileRequest request = new UpdateProfileRequest();
            request.setNombre(usuario.getNombre());
            request.setSedeId(usuario.getSede().getId());
            request.setSemestre((short) 6);
            request.setCarreraId(carreraId);
            return request;
        }

        @Test
        @DisplayName("El estudiante no puede cambiar su carrera y no se guarda nada")
        void estudianteNoCambia() {
            assertThatThrownBy(() -> service.actualizarPerfil(datos(estudiante, robotica.getId())))
                    .isInstanceOf(BusinessException.class).extracting("code").isEqualTo("CARRERA_BLOQUEADA");

            assertThat(estudiante.getCarrera()).isSameAs(informatica);
            verify(usuarioRepository, never()).save(any());
        }

        @Test
        @DisplayName("Puede guardar el resto de sus datos sin enviar la carrera o enviando la misma")
        void guardaElResto() {
            assertThat(service.actualizarPerfil(datos(estudiante, null)).getCarreraId()).isEqualTo(informatica.getId());
            assertThat(service.actualizarPerfil(datos(estudiante, informatica.getId())).getSemestre()).isEqualTo((short) 6);
        }

        @Test
        @DisplayName("El administrador sí puede cambiar la suya")
        void adminCambia() {
            TestData.loginComo(admin);
            assertThat(service.actualizarPerfil(datos(admin, robotica.getId())).getCarreraId()).isEqualTo(robotica.getId());
        }

        @Test
        @DisplayName("El perfil de un estudiante de otra carrera responde como inexistente, salvo al administrador")
        void perfilAjeno() {
            assertThatThrownBy(() -> service.obtenerPerfilPublico(ajeno.getId())).isInstanceOf(EntityNotFoundException.class);

            TestData.loginComo(admin);
            assertThat(service.obtenerPerfilPublico(ajeno.getId()).getNombre()).isEqualTo(ajeno.getNombre());
        }
    }

    @Nested
    @DisplayName("Administrador corrige la carrera")
    class CorregirCarrera {

        private AdminService service;

        @BeforeEach
        void crear() {
            service = new AdminService(usuarioRepository, apunteRepository, preguntaRepository, respuestaRepository,
                    grupoRepository, miembroRepository, mensajeRepository, perfilRepository, carreraRepository,
                    usuarioAsignaturaRepository, fileStoragePort);
            TestData.loginComo(admin);
        }

        private UpdateCarreraRequest a(UUID carreraId) {
            UpdateCarreraRequest request = new UpdateCarreraRequest();
            request.setCarreraId(carreraId);
            return request;
        }

        @Test
        @DisplayName("Cambia la carrera y quita del perfil las asignaturas de la anterior")
        void cambia() {
            AdminUsuarioResponse response = service.actualizarCarrera(estudiante.getId(), a(robotica.getId()));

            assertThat(response.getCarreraId()).isEqualTo(robotica.getId());
            assertThat(estudiante.getCarrera()).isSameAs(robotica);
            verify(usuarioAsignaturaRepository).deleteByUsuario_Id(estudiante.getId());
        }

        @Test
        @DisplayName("Elegir la misma carrera no borra las asignaturas del perfil")
        void mismaCarrera() {
            service.actualizarCarrera(estudiante.getId(), a(informatica.getId()));
            verifyNoInteractions(usuarioAsignaturaRepository);
        }

        @Test
        @DisplayName("Rechaza una carrera que no existe")
        void inexistente() {
            assertThatThrownBy(() -> service.actualizarCarrera(estudiante.getId(), a(UUID.randomUUID())))
                    .extracting("code").isEqualTo("CARRERA_NOT_FOUND");
            verifyNoInteractions(usuarioAsignaturaRepository);
        }
    }

    @Nested
    @DisplayName("Apuntes")
    class Apuntes {

        private ApunteService service;
        private ApunteEntity apunteAjeno;

        @BeforeEach
        void crear() {
            service = new ApunteService(apunteRepository, carreraRepository, asignaturaRepository, usuarioRepository,
                    valoracionRepository, fileStoragePort, new ApunteMapper(), emailPort, notificacionService);
            apunteAjeno = apunte(ajeno, asignaturaRobotica);
            when(apunteRepository.buscarApuntes(any(), any(), any())).thenReturn(Page.empty());
        }

        private ApunteEntity apunte(UsuarioEntity autor, AsignaturaEntity asignatura) {
            ApunteEntity apunte = new ApunteEntity();
            apunte.setId(UUID.randomUUID());
            apunte.setTitulo("Apunte");
            apunte.setUsuario(autor);
            apunte.setAsignatura(asignatura);
            when(apunteRepository.findByIdWithDetails(apunte.getId())).thenReturn(Optional.of(apunte));
            return apunte;
        }

        @Test
        @DisplayName("La búsqueda del estudiante siempre queda en su carrera")
        void buscar() {
            service.buscarApuntes(null, null, null, 0, 12);
            verify(apunteRepository).buscarApuntes(eq(informatica.getId()), any(), any());

            restringido(() -> service.buscarApuntes(robotica.getId(), null, null, 0, 12));
        }

        @Test
        @DisplayName("El administrador puede ver todas las carreras o filtrar por cualquiera")
        void buscarAdmin() {
            TestData.loginComo(admin);
            service.buscarApuntes(null, null, null, 0, 12);
            verify(apunteRepository).buscarApuntes(eq(null), any(), any());
            service.buscarApuntes(robotica.getId(), null, null, 0, 12);
            verify(apunteRepository).buscarApuntes(eq(robotica.getId()), any(), any());
        }

        @Test
        @DisplayName("Con el vínculo de un apunte de otra carrera no se puede ver, descargar, valorar ni compartir")
        void apunteAjeno() {
            UUID id = apunteAjeno.getId();
            restringido(() -> service.obtenerApunte(id));
            restringido(() -> service.descargarApunte(id));
            restringido(() -> service.valorarApunte(id, (short) 5));
            restringido(() -> service.compartirPorCorreo(id, List.of("a@duocuc.cl"), null));
            verify(apunteRepository, never()).incrementarDescargas(any());
            verify(valoracionRepository, never()).saveAndFlush(any());
            verifyNoInteractions(fileStoragePort, emailPort);
        }

        @Test
        @DisplayName("El autor conserva su apunte si le corrigieron la carrera")
        void autorConserva() {
            ApunteEntity propio = apunte(estudiante, asignaturaRobotica);
            assertThat(service.obtenerApunte(propio.getId()).getId()).isEqualTo(propio.getId());
        }

        @Test
        @DisplayName("No se suben apuntes a otra carrera")
        void subir() {
            MockMultipartFile pdf = new MockMultipartFile("file", "a.pdf", "application/pdf", new byte[]{1});
            restringido(() -> service.subirApunte("Título", null, robotica.getId(), asignaturaRobotica.getId(), pdf));
            verifyNoInteractions(fileStoragePort);
        }

        @Test
        @DisplayName("Al compartir por correo se omite a quien es de otra carrera")
        void compartir() {
            ApunteEntity propio = apunte(estudiante, TestData.asignatura("Bases de Datos", informatica));
            UsuarioEntity companera = usuario("Paula Informatica", informatica, RolUsuario.ESTUDIANTE);

            List<InvitacionResponse> r = service.compartirPorCorreo(
                    propio.getId(), List.of(ajeno.getEmail(), companera.getEmail()), null);

            assertThat(r).extracting(InvitacionResponse::estado).containsExactly("OTRA_CARRERA", "ENVIADA");
            verify(emailPort, never()).sendNoteShareEmail(eq(ajeno.getEmail()), any(), any(), any(), any(), any());
            verify(notificacionService, never()).notificarApunteCompartido(eq(ajeno), any(), any(), any());
        }
    }

    @Nested
    @DisplayName("Foro")
    class Foro {

        private ForoService service;
        private PreguntaEntity preguntaAjena;

        @BeforeEach
        void crear() {
            service = new ForoService(preguntaRepository, respuestaRepository, carreraRepository, asignaturaRepository,
                    usuarioRepository, notificacionService, fileStoragePort);
            preguntaAjena = new PreguntaEntity();
            preguntaAjena.setId(UUID.randomUUID());
            preguntaAjena.setUsuario(ajeno);
            preguntaAjena.setCarrera(robotica);
            when(preguntaRepository.findByIdWithDetails(preguntaAjena.getId())).thenReturn(Optional.of(preguntaAjena));
            when(preguntaRepository.buscar(any(), any(), any(), any(), any())).thenReturn(Page.empty());
        }

        @Test
        @DisplayName("El listado queda en la carrera del estudiante y el administrador ve todo")
        void buscar() {
            service.buscarPreguntas(null, null, null, null, null, 0, 10);
            verify(preguntaRepository).buscar(eq(informatica.getId()), any(), any(), any(), any());
            restringido(() -> service.buscarPreguntas(robotica.getId(), null, null, null, null, 0, 10));

            TestData.loginComo(admin);
            service.buscarPreguntas(null, null, null, null, null, 0, 10);
            verify(preguntaRepository).buscar(eq(null), any(), any(), any(), any());
        }

        @Test
        @DisplayName("No se puede ver, responder ni votar una pregunta de otra carrera")
        void preguntaAjena() {
            RespuestaEntity respuesta = new RespuestaEntity();
            respuesta.setId(UUID.randomUUID());
            respuesta.setPregunta(preguntaAjena);
            respuesta.setUsuario(ajeno);
            when(respuestaRepository.findByIdWithDetails(respuesta.getId())).thenReturn(Optional.of(respuesta));

            restringido(() -> service.obtenerPregunta(preguntaAjena.getId()));
            restringido(() -> service.responder(preguntaAjena.getId(), "Hola"));
            restringido(() -> service.votarPregunta(preguntaAjena.getId()));
            restringido(() -> service.votarRespuesta(respuesta.getId()));
            verify(respuestaRepository, never()).save(any());
            verify(preguntaRepository, never()).insertarVoto(any(), any());
            verify(respuestaRepository, never()).insertarVoto(any(), any());
        }

        @Test
        @DisplayName("No se publican preguntas en otra carrera, tampoco de temática general")
        void publicar() {
            CrearPreguntaRequest request = new CrearPreguntaRequest();
            request.setTitulo("Pregunta");
            request.setContenido("Contenido de la pregunta");
            request.setCarreraId(robotica.getId());
            request.setTematicaGeneral(true);

            restringido(() -> service.crearPregunta(request, null));
            verify(preguntaRepository, never()).save(any());
        }
    }

    @Nested
    @DisplayName("Grupos e invitaciones")
    class Grupos {

        private GrupoService service;
        private InvitacionDirectaService invitaciones;
        private GrupoEstudioEntity grupoAjeno;
        private GrupoEstudioEntity grupoPropio;

        @BeforeEach
        void crear() {
            service = new GrupoService(grupoRepository, miembroRepository, mensajeRepository, carreraRepository,
                    asignaturaRepository, usuarioRepository, new GrupoMapper(), messagingTemplate, notificacionService, emailPort);
            CompaneroService companeros = new CompaneroService(perfilRepository, usuarioAsignaturaRepository,
                    usuarioHabilidadRepository, disponibilidadRepository, asignaturaRepository, habilidadRepository,
                    usuarioRepository, new MatchingService());
            invitaciones = new InvitacionDirectaService(invitacionRepository, grupoRepository, miembroRepository,
                    usuarioRepository, companeros, notificacionService);
            grupoAjeno = grupo(ajeno, robotica, "ROB234");
            grupoPropio = grupo(estudiante, informatica, "INF234");
            when(grupoRepository.buscarGrupos(any(), any(), any(Boolean.class), any())).thenReturn(Page.empty());
        }

        private GrupoEstudioEntity grupo(UsuarioEntity creador, CarreraEntity carrera, String codigo) {
            GrupoEstudioEntity grupo = new GrupoEstudioEntity();
            grupo.setId(UUID.randomUUID());
            grupo.setNombre("Grupo " + codigo);
            grupo.setCreador(creador);
            grupo.setCarrera(carrera);
            grupo.setMaxMiembros((short) 10);
            grupo.setPrivado(false);
            grupo.setCodigoInvitacion(codigo);
            when(grupoRepository.findById(grupo.getId())).thenReturn(Optional.of(grupo));
            when(grupoRepository.findByIdWithDetails(grupo.getId())).thenReturn(Optional.of(grupo));
            when(grupoRepository.findByCodigoInvitacionIgnoreCase(codigo)).thenReturn(Optional.of(grupo));
            membresia(grupo, creador, RolGrupo.ADMIN_GRUPO);
            return grupo;
        }

        private void membresia(GrupoEstudioEntity grupo, UsuarioEntity usuario, RolGrupo rol) {
            GrupoMiembroEntity miembro = new GrupoMiembroEntity();
            miembro.setGrupo(grupo);
            miembro.setUsuario(usuario);
            miembro.setRol(rol);
            when(miembroRepository.existsByGrupoIdAndUsuarioId(grupo.getId(), usuario.getId())).thenReturn(true);
            when(miembroRepository.findByGrupoIdAndUsuarioId(grupo.getId(), usuario.getId())).thenReturn(Optional.of(miembro));
        }

        private UpdateGrupoRequest edicion(UUID carreraId) {
            UpdateGrupoRequest request = new UpdateGrupoRequest();
            request.setNombre("Grupo editado");
            request.setCarreraId(carreraId);
            request.setMaxMiembros((short) 10);
            request.setPrivado(false);
            return request;
        }

        @Test
        @DisplayName("El listado muestra los grupos de su carrera y los propios; el administrador ve todos")
        void buscar() {
            service.buscarGrupos(null, null, 0, 12);
            verify(grupoRepository).buscarGrupos(eq(estudiante.getId()), eq(informatica.getId()), eq(true), any());
            restringido(() -> service.buscarGrupos(robotica.getId(), null, 0, 12));

            TestData.loginComo(admin);
            service.buscarGrupos(null, null, 0, 12);
            verify(grupoRepository).buscarGrupos(eq(admin.getId()), eq(null), eq(false), any());
        }

        @Test
        @DisplayName("No se puede ver ni entrar a un grupo de otra carrera, ni siquiera con el código")
        void grupoAjeno() {
            restringido(() -> service.obtenerGrupo(grupoAjeno.getId()));
            restringido(() -> service.buscarPorCodigo("ROB234"));
            restringido(() -> service.unirsePorCodigo("ROB234"));
            restringido(() -> service.unirseGrupo(grupoAjeno.getId(), new UnirseGrupoRequest()));
            verify(miembroRepository, never()).save(any());
        }

        @Test
        @DisplayName("Quien ya es integrante conserva su grupo si le corrigieron la carrera")
        void integranteConserva() {
            membresia(grupoAjeno, estudiante, RolGrupo.MIEMBRO);
            assertThat(service.obtenerGrupo(grupoAjeno.getId()).isEsMiembro()).isTrue();
        }

        @Test
        @DisplayName("No se crean grupos en otra carrera ni se pasa uno existente a otra")
        void crearYEditar() {
            CreateGrupoRequest nuevo = new CreateGrupoRequest();
            nuevo.setNombre("Grupo");
            nuevo.setCarreraId(robotica.getId());
            nuevo.setPrivado(false);
            restringido(() -> service.crearGrupo(nuevo));
            restringido(() -> service.editarGrupo(grupoPropio.getId(), edicion(robotica.getId())));
            verify(grupoRepository, never()).save(any());

            assertThat(service.editarGrupo(grupoPropio.getId(), edicion(informatica.getId())).getNombre())
                    .isEqualTo("Grupo editado");
        }

        @Test
        @DisplayName("Al invitar por correo se omite a quien es de otra carrera")
        void invitarPorCorreo() {
            assertThat(service.invitarPorCorreo(grupoPropio.getId(), List.of(ajeno.getEmail())))
                    .extracting(InvitacionResponse::estado).containsExactly("OTRA_CARRERA");
            verifyNoInteractions(emailPort, notificacionService);
        }

        @Test
        @DisplayName("No se invita a un compañero a un grupo que es de otra carrera")
        void invitacionDirecta() {
            UsuarioEntity companera = usuario("Paula Informatica", informatica, RolUsuario.ESTUDIANTE);
            PerfilProyectoEntity perfil = new PerfilProyectoEntity();
            perfil.setUsuario(companera);
            perfil.setBuscandoCompanero(true);
            when(perfilRepository.findByUsuarioIdWithUsuario(companera.getId())).thenReturn(Optional.of(perfil));
            membresia(grupoAjeno, estudiante, RolGrupo.MIEMBRO);
            GrupoMiembroEntity miembro = new GrupoMiembroEntity();
            miembro.setGrupo(grupoAjeno);
            when(miembroRepository.findByUsuarioIdWithGrupo(estudiante.getId())).thenReturn(List.of(miembro));

            assertThat(invitaciones.gruposInvitables(companera.getId())).singleElement()
                    .satisfies(g -> assertThat(g.isDisponible()).isFalse())
                    .extracting(GrupoInvitableResponse::getMotivo).isEqualTo("El grupo es de otra carrera");
            InvitarCompaneroRequest request = new InvitarCompaneroRequest();
            request.setGrupoId(grupoAjeno.getId());
            restringido(() -> invitaciones.invitar(companera.getId(), request));
            verify(invitacionRepository, never()).save(any());
        }

        @Test
        @DisplayName("Una invitación antigua a un grupo de otra carrera no se puede aceptar")
        void aceptarInvitacionAntigua() {
            InvitacionDirectaEntity invitacion = new InvitacionDirectaEntity();
            invitacion.setId(UUID.randomUUID());
            invitacion.setGrupo(grupoAjeno);
            invitacion.setInvitador(ajeno);
            invitacion.setInvitado(estudiante);
            invitacion.setEstado(EstadoInvitacion.PENDIENTE);
            when(invitacionRepository.findByIdWithDetails(invitacion.getId())).thenReturn(Optional.of(invitacion));

            restringido(() -> invitaciones.aceptar(invitacion.getId()));
            assertThat(invitacion.getEstado()).isEqualTo(EstadoInvitacion.PENDIENTE);
            verify(miembroRepository, never()).save(any());
        }
    }

    @Nested
    @DisplayName("Compañeros")
    class Companeros {

        private CompaneroService service;

        @BeforeEach
        void crear() {
            service = new CompaneroService(perfilRepository, usuarioAsignaturaRepository, usuarioHabilidadRepository,
                    disponibilidadRepository, asignaturaRepository, habilidadRepository, usuarioRepository, new MatchingService());
            PerfilProyectoEntity perfil = new PerfilProyectoEntity();
            perfil.setUsuario(ajeno);
            perfil.setBuscandoCompanero(true);
            perfil.setVisibilidad(VisibilidadPerfil.PUBLICO);
            when(perfilRepository.findCandidatos(any())).thenReturn(List.of(perfil));
            when(perfilRepository.findByUsuarioIdWithUsuario(ajeno.getId())).thenReturn(Optional.of(perfil));
        }

        @Test
        @DisplayName("El estudiante no encuentra a personas de otra carrera; el administrador sí")
        void buscar() {
            assertThat(service.buscarCompaneros(null, null, 10)).isEmpty();
            assertThatThrownBy(() -> service.obtenerPerfilDeCompanero(ajeno.getId())).isInstanceOf(EntityNotFoundException.class);

            TestData.loginComo(admin);
            assertThat(service.buscarCompaneros(null, null, 10)).hasSize(1);
        }

        @Test
        @DisplayName("En su perfil solo puede marcar asignaturas de su carrera")
        void asignaturas() {
            UpdatePerfilProyectoRequest request = new UpdatePerfilProyectoRequest();
            request.setAsignaturaIds(List.of(asignaturaRobotica.getId()));
            restringido(() -> service.actualizarMiPerfil(request));
            verify(usuarioAsignaturaRepository, never()).save(any());
        }
    }
}
