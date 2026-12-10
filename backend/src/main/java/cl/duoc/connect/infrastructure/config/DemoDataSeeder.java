package cl.duoc.connect.infrastructure.config;

import cl.duoc.connect.domain.enums.NivelHabilidad;
import cl.duoc.connect.domain.enums.RolGrupo;
import cl.duoc.connect.domain.enums.RolUsuario;
import cl.duoc.connect.domain.enums.VisibilidadPerfil;
import cl.duoc.connect.infrastructure.persistence.entity.AsignaturaEntity;
import cl.duoc.connect.infrastructure.persistence.entity.CarreraEntity;
import cl.duoc.connect.infrastructure.persistence.entity.DisponibilidadEntity;
import cl.duoc.connect.infrastructure.persistence.entity.GrupoEstudioEntity;
import cl.duoc.connect.infrastructure.persistence.entity.GrupoMiembroEntity;
import cl.duoc.connect.infrastructure.persistence.entity.GrupoMiembroId;
import cl.duoc.connect.infrastructure.persistence.entity.HabilidadEntity;
import cl.duoc.connect.infrastructure.persistence.entity.MensajeGrupoEntity;
import cl.duoc.connect.infrastructure.persistence.entity.PerfilProyectoEntity;
import cl.duoc.connect.infrastructure.persistence.entity.PreguntaEntity;
import cl.duoc.connect.infrastructure.persistence.entity.RespuestaEntity;
import cl.duoc.connect.infrastructure.persistence.entity.SedeEntity;
import cl.duoc.connect.infrastructure.persistence.entity.UsuarioAsignaturaEntity;
import cl.duoc.connect.infrastructure.persistence.entity.UsuarioAsignaturaId;
import cl.duoc.connect.infrastructure.persistence.entity.UsuarioEntity;
import cl.duoc.connect.infrastructure.persistence.entity.UsuarioHabilidadEntity;
import cl.duoc.connect.infrastructure.persistence.entity.UsuarioHabilidadId;
import cl.duoc.connect.infrastructure.persistence.repository.AsignaturaJpaRepository;
import cl.duoc.connect.infrastructure.persistence.repository.CarreraJpaRepository;
import cl.duoc.connect.infrastructure.persistence.repository.DisponibilidadJpaRepository;
import cl.duoc.connect.infrastructure.persistence.repository.GrupoEstudioJpaRepository;
import cl.duoc.connect.infrastructure.persistence.repository.GrupoMiembroJpaRepository;
import cl.duoc.connect.infrastructure.persistence.repository.HabilidadJpaRepository;
import cl.duoc.connect.infrastructure.persistence.repository.MensajeGrupoJpaRepository;
import cl.duoc.connect.infrastructure.persistence.repository.PerfilProyectoJpaRepository;
import cl.duoc.connect.infrastructure.persistence.repository.PreguntaJpaRepository;
import cl.duoc.connect.infrastructure.persistence.repository.RespuestaJpaRepository;
import cl.duoc.connect.infrastructure.persistence.repository.SedeJpaRepository;
import cl.duoc.connect.infrastructure.persistence.repository.UsuarioAsignaturaJpaRepository;
import cl.duoc.connect.infrastructure.persistence.repository.UsuarioHabilidadJpaRepository;
import cl.duoc.connect.infrastructure.persistence.repository.UsuarioJpaRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Carga datos de demostración al arrancar: el administrador admin@duocuc.cl, 3 usuarios del equipo
 * (todos con contraseña 12345678), 6 grupos de estudio con chat,
 * 6 preguntas del foro con respuestas y votos, y perfiles de compañero.
 *
 * <p>Se activa con {@code DEMO_DATA_ENABLED=true} (viene así en el .env del repo) y se ejecuta
 * una sola vez: si ya existe el primer usuario de demostración, no hace nada. Así reiniciar el
 * contenedor nunca duplica datos.</p>
 */
@Slf4j
@Component
@Profile("!test")
@Order(10) // después de AdminBootstrap
@ConditionalOnProperty(prefix = "app.demo", name = "enabled", havingValue = "true")
@RequiredArgsConstructor
public class DemoDataSeeder implements ApplicationRunner {

    /** Contraseña de los tres usuarios de demostración. */
    static final String DEMO_PASSWORD = "12345678";

    private static final String[][] USUARIOS = {
            // email, nombre, semestre
            {"daniel@duocuc.cl", "Daniel Nieto", "7"},
            {"isaias@duocuc.cl", "Isaias Gatica", "7"},
            {"dylan@duocuc.cl", "Dylann Morales", "7"},
    };
    private static final int DANIEL = 0;
    private static final int ISAIAS = 1;
    private static final int DYLAN = 2;

    private final TransactionTemplate transactionTemplate;
    private final PasswordEncoder passwordEncoder;
    private final UsuarioJpaRepository usuarioRepository;
    private final CarreraJpaRepository carreraRepository;
    private final SedeJpaRepository sedeRepository;
    private final AsignaturaJpaRepository asignaturaRepository;
    private final HabilidadJpaRepository habilidadRepository;
    private final GrupoEstudioJpaRepository grupoRepository;
    private final GrupoMiembroJpaRepository miembroRepository;
    private final MensajeGrupoJpaRepository mensajeRepository;
    private final PreguntaJpaRepository preguntaRepository;
    private final RespuestaJpaRepository respuestaRepository;
    private final PerfilProyectoJpaRepository perfilRepository;
    private final UsuarioAsignaturaJpaRepository usuarioAsignaturaRepository;
    private final UsuarioHabilidadJpaRepository usuarioHabilidadRepository;
    private final DisponibilidadJpaRepository disponibilidadRepository;

    @Value("${app.admin.email:admin@duocuc.cl}")
    private String adminEmail;

    @Override
    public void run(ApplicationArguments args) {
        transactionTemplate.executeWithoutResult(status -> asegurarAdministrador());

        if (usuarioRepository.existsByEmailIgnoreCase(USUARIOS[0][0])) {
            log.info("Datos de demostración ya cargados; no se vuelven a crear");
            return;
        }
        transactionTemplate.executeWithoutResult(status -> cargar());
        log.info("Datos de demostración cargados: 3 usuarios (contraseña {}), 6 grupos y 6 preguntas del foro",
                DEMO_PASSWORD);
    }

    /**
     * En modo demostración el administrador siempre queda disponible con la contraseña de demo:
     * se crea si falta y, si ya existía (por ejemplo con otra contraseña), se activa, se le da el rol
     * ADMINISTRADOR y se le asigna la contraseña de demo. Se revisa en cada arranque.
     */
    private void asegurarAdministrador() {
        SedeEntity vespucio = sedePlazaVespucio();
        UsuarioEntity admin = usuarioRepository.findByEmailIgnoreCase(adminEmail).orElse(null);
        if (admin == null) {
            admin = new UsuarioEntity();
            admin.setEmail(adminEmail.trim().toLowerCase());
            admin.setNombre("Administrador");
            admin.setSemestre((short) 1);
            admin.setCarrera(carreraRepository.findAll().stream()
                    .filter(c -> "INF".equals(c.getCodigo()))
                    .findFirst()
                    .orElseGet(() -> carreraRepository.findAll().get(0)));
        } else if (admin.getRol() == RolUsuario.ADMINISTRADOR
                && Boolean.TRUE.equals(admin.getActivo())
                && admin.getSede().getId().equals(vespucio.getId())
                && passwordEncoder.matches(DEMO_PASSWORD, admin.getPasswordHash())) {
            return; // ya está como corresponde
        }
        admin.setSede(vespucio);
        admin.setRol(RolUsuario.ADMINISTRADOR);
        admin.setActivo(true);
        admin.setPasswordHash(passwordEncoder.encode(DEMO_PASSWORD));
        usuarioRepository.save(admin);
        log.info("Administrador de demostración listo: {} (contraseña {}, {})",
                admin.getEmail(), DEMO_PASSWORD, vespucio.getNombre());
    }

    /** Todos los usuarios de demostración pertenecen a la Sede Plaza Vespucio. */
    private SedeEntity sedePlazaVespucio() {
        List<SedeEntity> sedes = sedeRepository.findAll();
        return sedes.stream()
                .filter(s -> s.getNombre().contains("Plaza Vespucio"))
                .findFirst()
                .orElse(sedes.get(0));
    }

    private void cargar() {
        CarreraEntity informatica = carreraRepository.findAll().stream()
                .filter(c -> "INF".equals(c.getCodigo()))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("Falta la carrera INF en el catálogo"));
        SedeEntity sede = sedePlazaVespucio();
        Map<String, AsignaturaEntity> asignaturas = asignaturaRepository.findAll().stream()
                .filter(a -> a.getCarrera().getId().equals(informatica.getId()))
                .collect(Collectors.toMap(AsignaturaEntity::getCodigo, Function.identity(), (a, b) -> a));
        Map<String, HabilidadEntity> habilidades = habilidadRepository.findAll().stream()
                .collect(Collectors.toMap(HabilidadEntity::getNombre, Function.identity(), (a, b) -> a));

        List<UsuarioEntity> usuarios = crearUsuarios(informatica, sede);
        crearPerfiles(usuarios, asignaturas, habilidades);
        crearGrupos(usuarios, informatica, asignaturas);
        crearForo(usuarios, informatica, asignaturas);
    }

    // ------------------------------------------------------------------ usuarios

    private List<UsuarioEntity> crearUsuarios(CarreraEntity carrera, SedeEntity sede) {
        String hash = passwordEncoder.encode(DEMO_PASSWORD);
        List<UsuarioEntity> usuarios = new ArrayList<>();
        for (String[] datos : USUARIOS) {
            UsuarioEntity u = new UsuarioEntity();
            u.setEmail(datos[0]);
            u.setNombre(datos[1]);
            u.setSemestre(Short.parseShort(datos[2]));
            u.setPasswordHash(hash);
            u.setCarrera(carrera);
            u.setSede(sede);
            u.setRol(RolUsuario.ESTUDIANTE);
            u.setActivo(true);
            usuarios.add(usuarioRepository.save(u));
        }
        return usuarios;
    }

    private void crearPerfiles(List<UsuarioEntity> usuarios, Map<String, AsignaturaEntity> asignaturas,
                               Map<String, HabilidadEntity> habilidades) {
        perfil(usuarios.get(DANIEL), asignaturas, habilidades,
                "Desarrollador backend. Me gusta diseñar APIs y bases de datos; busco equipo para proyectos web.",
                List.of("BD201", "ISW401", "ARQ401", "CLD401"),
                Map.of("Java", NivelHabilidad.AVANZADO, "Spring Boot", NivelHabilidad.AVANZADO,
                        "PostgreSQL", NivelHabilidad.INTERMEDIO, "Docker", NivelHabilidad.INTERMEDIO,
                        "AWS", NivelHabilidad.BASICO),
                new int[][] {{0, 18, 21}, {2, 18, 21}, {5, 10, 13}});
        perfil(usuarios.get(ISAIAS), asignaturas, habilidades,
                "Desarrollador frontend. Diseño interfaces simples y accesibles con React y Tailwind.",
                List.of("WEB301", "ISW401", "MOV401"),
                Map.of("React", NivelHabilidad.AVANZADO, "TypeScript", NivelHabilidad.INTERMEDIO,
                        "Diseño UI/UX", NivelHabilidad.INTERMEDIO, "Figma", NivelHabilidad.INTERMEDIO,
                        "Git", NivelHabilidad.INTERMEDIO),
                new int[][] {{0, 19, 22}, {3, 18, 21}, {5, 11, 14}});
        perfil(usuarios.get(DYLAN), asignaturas, habilidades,
                "Scrum Master y QA. Organizo sprints, escribo casos de prueba y automatizo pruebas E2E.",
                List.of("ISW401", "BD201", "CIB401"),
                Map.of("Scrum", NivelHabilidad.AVANZADO, "Liderazgo", NivelHabilidad.INTERMEDIO,
                        "SQL", NivelHabilidad.INTERMEDIO, "Comunicación", NivelHabilidad.AVANZADO,
                        "Python", NivelHabilidad.BASICO),
                new int[][] {{0, 18, 20}, {2, 19, 22}, {4, 18, 21}});
    }

    private void perfil(UsuarioEntity usuario, Map<String, AsignaturaEntity> asignaturas,
                        Map<String, HabilidadEntity> habilidades, String bio, List<String> codigosAsignaturas,
                        Map<String, NivelHabilidad> niveles, int[][] horarios) {
        PerfilProyectoEntity perfil = new PerfilProyectoEntity();
        perfil.setUsuario(usuario);
        perfil.setBio(bio);
        perfil.setBuscandoCompanero(true);
        perfil.setVisibilidad(VisibilidadPerfil.PUBLICO);
        perfilRepository.save(perfil);

        for (String codigo : codigosAsignaturas) {
            AsignaturaEntity asignatura = asignaturas.get(codigo);
            if (asignatura == null) {
                continue;
            }
            UsuarioAsignaturaEntity ua = new UsuarioAsignaturaEntity();
            ua.setId(new UsuarioAsignaturaId(usuario.getId(), asignatura.getId()));
            ua.setUsuario(usuario);
            ua.setAsignatura(asignatura);
            usuarioAsignaturaRepository.save(ua);
        }
        niveles.forEach((nombre, nivel) -> {
            HabilidadEntity habilidad = habilidades.get(nombre);
            if (habilidad == null) {
                return;
            }
            UsuarioHabilidadEntity uh = new UsuarioHabilidadEntity();
            uh.setId(new UsuarioHabilidadId(usuario.getId(), habilidad.getId()));
            uh.setUsuario(usuario);
            uh.setHabilidad(habilidad);
            uh.setNivel(nivel);
            usuarioHabilidadRepository.save(uh);
        });
        for (int[] h : horarios) { // {día (0 = lunes), hora inicio, hora fin}
            DisponibilidadEntity d = new DisponibilidadEntity();
            d.setUsuario(usuario);
            d.setDiaSemana((short) h[0]);
            d.setHoraInicio(LocalTime.of(h[1], 0));
            d.setHoraFin(LocalTime.of(h[2], 0));
            disponibilidadRepository.save(d);
        }
    }

    // ------------------------------------------------------------------ grupos y chat

    private record Mensaje(int autor, String texto) {}

    private record Grupo(String nombre, String descripcion, String asignatura, int creador, boolean privado,
                         String codigo, List<Mensaje> mensajes) {}

    private void crearGrupos(List<UsuarioEntity> usuarios, CarreraEntity carrera,
                             Map<String, AsignaturaEntity> asignaturas) {
        List<Grupo> grupos = List.of(
                new Grupo("Backend con Spring Boot", "Repaso de APIs REST, JPA y seguridad con JWT para el proyecto.",
                        "ARQ401", DANIEL, false, "DEMOBK", List.of(
                        new Mensaje(DANIEL, "¡Hola! Armé este grupo para repasar Spring Boot antes de la entrega."),
                        new Mensaje(ISAIAS, "Buenísimo. ¿Partimos por los controladores o por la seguridad?"),
                        new Mensaje(DANIEL, "Por la seguridad: el filtro JWT y cómo se valida el token en cada petición."),
                        new Mensaje(DYLAN, "Me sumo. Yo puedo preparar casos de prueba para el login y el refresh."),
                        new Mensaje(ISAIAS, "Perfecto, así conecto el interceptor de Axios con lo que definan."),
                        new Mensaje(DANIEL, "Nos juntamos el lunes a las 19:00 en la biblioteca, ¿les parece?"))),
                new Grupo("Repaso Bases de Datos", "Normalización, SQL y modelo relacional para la prueba de BD.",
                        "BD201", DYLAN, false, "DEMOBD", List.of(
                        new Mensaje(DYLAN, "Hice un resumen de las formas normales, lo traigo a la sesión."),
                        new Mensaje(DANIEL, "Gracias. La 3FN es la que más cuesta: quitar dependencias transitivas."),
                        new Mensaje(ISAIAS, "¿Alguien tiene ejercicios de JOIN con varias tablas?"),
                        new Mensaje(DYLAN, "Sí, mañana traigo una guía con 10 ejercicios resueltos."),
                        new Mensaje(DANIEL, "Yo explico índices y por qué conviene usar claves UUID."),
                        new Mensaje(ISAIAS, "Genial, nos vemos el miércoles después de clases."))),
                new Grupo("Frontend React y Tailwind", "Componentes, hooks y diseño responsivo.",
                        "WEB301", ISAIAS, false, "DEMOFE", List.of(
                        new Mensaje(ISAIAS, "Bienvenidos. La idea es practicar React Query y formularios."),
                        new Mensaje(DYLAN, "¿Podemos ver también cómo probar componentes?"),
                        new Mensaje(ISAIAS, "Sí, y cómo usar useDebounce para los buscadores."),
                        new Mensaje(DANIEL, "Yo les muestro el formato de errores de la API para mostrarlos bien."),
                        new Mensaje(DYLAN, "Me sirve mucho para las pruebas E2E con Playwright."),
                        new Mensaje(ISAIAS, "Mañana les muestro el diseño en Figma para practicar con él."))),
                new Grupo("Proyecto Capstone - Duoc Connect", "Coordinación del equipo: sprints, tareas y entregas.",
                        "ISW401", DYLAN, true, "DEMOCP", List.of(
                        new Mensaje(DYLAN, "Daily: ¿qué hicieron ayer, qué harán hoy y tienen algún impedimento?"),
                        new Mensaje(DANIEL, "Terminé la integración con S3. Hoy reviso el despliegue en AWS."),
                        new Mensaje(ISAIAS, "Hoy cierro las pantallas de invitaciones. Sin impedimentos."),
                        new Mensaje(DYLAN, "Perfecto. Actualizo el tablero Scrum y el registro de impedimentos."),
                        new Mensaje(DANIEL, "La review del sprint es el viernes, preparemos la demo."),
                        new Mensaje(ISAIAS, "Yo armo la presentación con capturas de la plataforma."))),
                new Grupo("Cloud y AWS", "Despliegue, S3, Docker y buenas prácticas en la nube.",
                        "CLD401", DANIEL, false, "DEMOAW", List.of(
                        new Mensaje(DANIEL, "Comparto lo que aprendí configurando un bucket S3 privado."),
                        new Mensaje(DYLAN, "¿Cómo evitaron subir las claves de AWS a GitHub?"),
                        new Mensaje(DANIEL, "Van en un .env.local que está en el .gitignore, nunca en el repo."),
                        new Mensaje(ISAIAS, "¿Y el frontend dónde lo publicarían?"),
                        new Mensaje(DANIEL, "Todo en un servidor Lightsail con Docker y HTTPS automático con Caddy."),
                        new Mensaje(DYLAN, "Interesante, ¿hacemos una sesión práctica el sábado?"))),
                new Grupo("Ciberseguridad básica", "OWASP, contraseñas seguras y buenas prácticas.",
                        "CIB401", ISAIAS, false, "DEMOCS", List.of(
                        new Mensaje(ISAIAS, "Revisemos el OWASP Top 10 para la evaluación."),
                        new Mensaje(DANIEL, "En el proyecto guardamos las contraseñas con BCrypt, nunca en texto plano."),
                        new Mensaje(DYLAN, "Y validamos el tipo real de los PDF, no solo la extensión."),
                        new Mensaje(ISAIAS, "Buen ejemplo. ¿Qué es path traversal?"),
                        new Mensaje(DANIEL, "Cuando alguien usa ../ en una ruta para leer archivos fuera de la carpeta."),
                        new Mensaje(DYLAN, "Lo agrego a los casos de prueba de seguridad.")))
        );

        Instant inicio = Instant.now().minus(12, ChronoUnit.DAYS);
        for (int i = 0; i < grupos.size(); i++) {
            Grupo g = grupos.get(i);
            GrupoEstudioEntity grupo = new GrupoEstudioEntity();
            grupo.setNombre(g.nombre());
            grupo.setDescripcion(g.descripcion());
            grupo.setCarrera(carrera);
            grupo.setAsignatura(asignaturas.get(g.asignatura()));
            grupo.setCreador(usuarios.get(g.creador()));
            grupo.setMaxMiembros((short) 8);
            grupo.setPrivado(g.privado());
            grupo.setCodigoInvitacion(g.codigo());
            grupo = grupoRepository.save(grupo);

            // El creador es administrador del grupo; los otros dos, miembros.
            for (int u = 0; u < usuarios.size(); u++) {
                GrupoMiembroEntity miembro = new GrupoMiembroEntity();
                miembro.setId(new GrupoMiembroId(grupo.getId(), usuarios.get(u).getId()));
                miembro.setGrupo(grupo);
                miembro.setUsuario(usuarios.get(u));
                miembro.setRol(u == g.creador() ? RolGrupo.ADMIN_GRUPO : RolGrupo.MIEMBRO);
                miembroRepository.save(miembro);
            }

            Instant momento = inicio.plus(Duration.ofDays(i * 2L)).plus(Duration.ofHours(19));
            for (Mensaje m : g.mensajes()) {
                MensajeGrupoEntity mensaje = new MensajeGrupoEntity();
                mensaje.setGrupo(grupo);
                mensaje.setUsuario(usuarios.get(m.autor()));
                mensaje.setContenido(m.texto());
                mensaje.setCreatedAt(momento);
                mensajeRepository.save(mensaje);
                momento = momento.plus(Duration.ofMinutes(7));
            }
        }
    }

    // ------------------------------------------------------------------ foro

    private record Respuesta(int autor, String texto, boolean aceptada) {}

    private record Pregunta(String titulo, String contenido, String asignatura, int autor, List<Respuesta> respuestas) {}

    private void crearForo(List<UsuarioEntity> usuarios, CarreraEntity carrera,
                           Map<String, AsignaturaEntity> asignaturas) {
        List<Pregunta> preguntas = List.of(
                new Pregunta("¿Cuál es la diferencia entre un access token y un refresh token?",
                        "En el proyecto usamos JWT con dos tokens. ¿Por qué no basta con uno solo de larga duración?",
                        "ARQ401", ISAIAS, List.of(
                        new Respuesta(DANIEL, "El access token dura poco (15 min) y va en cada petición. El refresh dura más y solo sirve para pedir uno nuevo.", true),
                        new Respuesta(DYLAN, "Si roban el access token, el daño se limita a esos minutos.", false),
                        new Respuesta(DANIEL, "Además el backend revisa el tipo de token: un refresh no sirve para llamar a la API.", false),
                        new Respuesta(ISAIAS, "Entendido, por eso el frontend lo renueva antes de que venza.", false),
                        new Respuesta(DYLAN, "Exacto, y si el refresh falla se cierra la sesión.", false))),
                new Pregunta("¿Cómo llevo una tabla a tercera forma normal?",
                        "Tengo una tabla de apuntes con la carrera y la asignatura. ¿Está en 3FN?",
                        "BD201", DYLAN, List.of(
                        new Respuesta(DANIEL, "No: la carrera depende de la asignatura, no del apunte. Es una dependencia transitiva.", true),
                        new Respuesta(ISAIAS, "La solución es dejar solo asignatura_id y obtener la carrera por la relación.", false),
                        new Respuesta(DYLAN, "Claro, así no puede quedar una carrera que no corresponda a la asignatura.", false),
                        new Respuesta(DANIEL, "Es justo lo que hicimos en la migración V7 del proyecto.", false),
                        new Respuesta(ISAIAS, "Muy buen ejemplo para la prueba, gracias.", false))),
                new Pregunta("¿Cuándo conviene usar React Query en vez de useEffect?",
                        "Siempre cargaba datos con useEffect y useState. ¿Qué gano con React Query?",
                        "WEB301", DANIEL, List.of(
                        new Respuesta(ISAIAS, "Caché, reintentos, estados de carga y error, y refresco automático sin escribirlo a mano.", true),
                        new Respuesta(DYLAN, "Y evita pedir lo mismo dos veces cuando varias pantallas usan el mismo dato.", false),
                        new Respuesta(ISAIAS, "Con invalidateQueries refrescas los datos después de crear o editar algo.", false),
                        new Respuesta(DANIEL, "Me convenció, lo uso en el próximo proyecto.", false),
                        new Respuesta(DYLAN, "Ojo con el staleTime: para un chat conviene que sea 0.", false))),
                new Pregunta("¿Qué hace un ChannelInterceptor en Spring WebSocket?",
                        "Vi que el chat valida el token con un interceptor. ¿En qué momento se ejecuta?",
                        "ARQ401", DYLAN, List.of(
                        new Respuesta(DANIEL, "Intercepta cada trama STOMP: en CONNECT valida el JWT y en SUBSCRIBE revisa que seas miembro del grupo.", true),
                        new Respuesta(ISAIAS, "Por eso nadie puede escuchar el chat de un grupo ajeno.", false),
                        new Respuesta(DANIEL, "Y el usuario se pasa al hilo que procesa el mensaje con beforeHandle.", false),
                        new Respuesta(DYLAN, "Lo agrego a la documentación de pruebas de seguridad.", false),
                        new Respuesta(ISAIAS, "Muy útil para entender el flujo completo del chat.", false))),
                new Pregunta("¿Cómo subo archivos a S3 sin dejar el bucket público?",
                        "Quiero guardar PDF en S3 pero que solo los vean usuarios con sesión.",
                        "CLD401", ISAIAS, List.of(
                        new Respuesta(DANIEL, "Deja el bucket privado y haz que la descarga pase por el backend, que revisa la sesión.", true),
                        new Respuesta(DYLAN, "Y el usuario IAM debe tener permisos solo sobre la carpeta que usa la app.", false),
                        new Respuesta(DANIEL, "Las claves van en variables de entorno, nunca en el código ni en GitHub.", false),
                        new Respuesta(ISAIAS, "¿Y si después quiero cambiar a otro almacenamiento?", false),
                        new Respuesta(DANIEL, "Con puertos y adaptadores solo cambias el adaptador, no los servicios.", false))),
                new Pregunta("¿Qué incluye una buena Sprint Review?",
                        "Es nuestra primera review con el docente. ¿Qué deberíamos mostrar?",
                        "ISW401", DANIEL, List.of(
                        new Respuesta(DYLAN, "Una demo funcionando de lo terminado en el sprint, no diapositivas de lo que falta.", true),
                        new Respuesta(ISAIAS, "Muestren las historias de usuario cumplidas con su criterio de aceptación.", false),
                        new Respuesta(DYLAN, "Al final, recojan la retroalimentación para ajustar el backlog.", false),
                        new Respuesta(DANIEL, "Entonces preparamos datos de prueba para que la demo se vea completa.", false),
                        new Respuesta(ISAIAS, "Y ensayen el recorrido antes para no improvisar.", false)))
        );

        Instant inicio = Instant.now().minus(10, ChronoUnit.DAYS);
        List<PreguntaEntity> guardadas = new ArrayList<>();
        List<List<RespuestaEntity>> respuestasGuardadas = new ArrayList<>();
        for (int i = 0; i < preguntas.size(); i++) {
            Pregunta p = preguntas.get(i);
            Instant momento = inicio.plus(Duration.ofDays(i)).plus(Duration.ofHours(10));
            PreguntaEntity pregunta = new PreguntaEntity();
            pregunta.setTitulo(p.titulo());
            pregunta.setContenido(p.contenido());
            pregunta.setUsuario(usuarios.get(p.autor()));
            pregunta.setCarrera(carrera);
            pregunta.setAsignatura(asignaturas.get(p.asignatura()));
            pregunta.setVotos(0);
            pregunta.setCreatedAt(momento);
            pregunta.setUpdatedAt(momento);
            pregunta = preguntaRepository.save(pregunta);
            guardadas.add(pregunta);

            List<RespuestaEntity> lista = new ArrayList<>();
            for (Respuesta r : p.respuestas()) {
                momento = momento.plus(Duration.ofMinutes(25));
                RespuestaEntity respuesta = new RespuestaEntity();
                respuesta.setPregunta(pregunta);
                respuesta.setUsuario(usuarios.get(r.autor()));
                respuesta.setContenido(r.texto());
                respuesta.setAceptada(r.aceptada());
                respuesta.setVotos(0);
                respuesta.setCreatedAt(momento);
                respuesta.setUpdatedAt(momento);
                lista.add(respuestaRepository.save(respuesta));
            }
            respuestasGuardadas.add(lista);
        }
        preguntaRepository.flush();
        respuestaRepository.flush();

        // Votos al final: las consultas de voto limpian el contexto de persistencia.
        for (int i = 0; i < guardadas.size(); i++) {
            int autor = preguntas.get(i).autor();
            for (int u = 0; u < usuarios.size(); u++) {
                if (u != autor && preguntaRepository.insertarVoto(guardadas.get(i).getId(), usuarios.get(u).getId()) == 1) {
                    preguntaRepository.ajustarVotos(guardadas.get(i).getId(), 1);
                }
            }
            List<Respuesta> definicion = preguntas.get(i).respuestas();
            for (int r = 0; r < definicion.size(); r++) {
                if (!definicion.get(r).aceptada() && r % 2 == 1) {
                    continue; // no todas las respuestas tienen votos
                }
                int autorRespuesta = definicion.get(r).autor();
                for (int u = 0; u < usuarios.size(); u++) {
                    var id = respuestasGuardadas.get(i).get(r).getId();
                    if (u != autorRespuesta && respuestaRepository.insertarVoto(id, usuarios.get(u).getId()) == 1) {
                        respuestaRepository.ajustarVotos(id, 1);
                    }
                }
            }
        }
    }
}
