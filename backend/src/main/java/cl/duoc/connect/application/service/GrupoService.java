package cl.duoc.connect.application.service;

import cl.duoc.connect.application.dto.request.CreateGrupoRequest;
import cl.duoc.connect.application.dto.request.EnviarMensajeRequest;
import cl.duoc.connect.application.dto.request.UnirseGrupoRequest;
import cl.duoc.connect.application.dto.request.UpdateGrupoRequest;
import cl.duoc.connect.application.dto.response.GrupoResponse;
import cl.duoc.connect.application.dto.response.InvitacionResponse;
import cl.duoc.connect.application.dto.response.MensajeGrupoResponse;
import cl.duoc.connect.application.dto.response.MiembroGrupoResponse;
import cl.duoc.connect.application.dto.response.PageResponse;
import cl.duoc.connect.application.dto.response.SalidaGrupoResponse;
import cl.duoc.connect.application.mapper.GrupoMapper;
import cl.duoc.connect.application.port.out.EmailPort;
import cl.duoc.connect.domain.enums.RolGrupo;
import cl.duoc.connect.domain.enums.RolUsuario;
import cl.duoc.connect.domain.exception.BusinessException;
import cl.duoc.connect.domain.exception.EntityNotFoundException;
import cl.duoc.connect.infrastructure.persistence.entity.AsignaturaEntity;
import cl.duoc.connect.infrastructure.persistence.entity.CarreraEntity;
import cl.duoc.connect.infrastructure.persistence.entity.GrupoEstudioEntity;
import cl.duoc.connect.infrastructure.persistence.entity.GrupoMiembroEntity;
import cl.duoc.connect.infrastructure.persistence.entity.GrupoMiembroId;
import cl.duoc.connect.infrastructure.persistence.entity.MensajeGrupoEntity;
import cl.duoc.connect.infrastructure.persistence.entity.UsuarioEntity;
import cl.duoc.connect.infrastructure.persistence.repository.AsignaturaJpaRepository;
import cl.duoc.connect.infrastructure.persistence.repository.CarreraJpaRepository;
import cl.duoc.connect.infrastructure.persistence.repository.GrupoEstudioJpaRepository;
import cl.duoc.connect.infrastructure.persistence.repository.GrupoMiembroJpaRepository;
import cl.duoc.connect.infrastructure.persistence.repository.MensajeGrupoJpaRepository;
import cl.duoc.connect.infrastructure.persistence.repository.UsuarioJpaRepository;
import cl.duoc.connect.infrastructure.security.UserPrincipal;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
public class GrupoService {

    private static final String CODIGO_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Pattern CORREO_INSTITUCIONAL = Pattern.compile("^[^@\\s]+@duocuc\\.cl$");

    private final GrupoEstudioJpaRepository grupoRepository;
    private final GrupoMiembroJpaRepository miembroRepository;
    private final MensajeGrupoJpaRepository mensajeRepository;
    private final CarreraJpaRepository carreraRepository;
    private final AsignaturaJpaRepository asignaturaRepository;
    private final UsuarioJpaRepository usuarioRepository;
    private final GrupoMapper grupoMapper;
    private final SimpMessagingTemplate messagingTemplate;
    private final NotificacionService notificacionService;
    private final EmailPort emailPort;

    @Value("${app.frontend-url:http://localhost:5173}")
    private String frontendUrl;

    @Transactional
    public GrupoResponse crearGrupo(CreateGrupoRequest request) {
        UsuarioEntity creador = getCurrentUsuario();

        CarreraEntity carrera = carreraRepository.findById(request.getCarreraId())
                .orElseThrow(() -> new BusinessException("CARRERA_NOT_FOUND", "Carrera no encontrada"));
        AccesoPorCarrera.validar(creador, carrera.getId(), "Solo puedes crear grupos de tu carrera");

        AsignaturaEntity asignatura = null;
        if (request.getAsignaturaId() != null) {
            asignatura = asignaturaRepository.findByIdWithCarrera(request.getAsignaturaId())
                    .orElseThrow(() -> new BusinessException("ASIGNATURA_NOT_FOUND", "Asignatura no encontrada"));
            if (!asignatura.getCarrera().getId().equals(carrera.getId())) {
                throw new BusinessException("ASIGNATURA_INVALID", "La asignatura no pertenece a la carrera seleccionada");
            }
        }

        GrupoEstudioEntity grupo = new GrupoEstudioEntity();
        grupo.setNombre(request.getNombre().trim());
        grupo.setDescripcion(StringUtils.hasText(request.getDescripcion()) ? request.getDescripcion().trim() : null);
        grupo.setCarrera(carrera);
        grupo.setAsignatura(asignatura);
        grupo.setCreador(creador);
        grupo.setMaxMiembros(request.getMaxMiembros() != null ? request.getMaxMiembros() : 20);
        grupo.setPrivado(Boolean.TRUE.equals(request.getPrivado()));
        grupo.setCodigoInvitacion(generarCodigoInvitacion());

        GrupoEstudioEntity saved = grupoRepository.save(grupo);
        agregarMiembro(saved, creador, RolGrupo.ADMIN_GRUPO);

        return grupoMapper.toResponse(saved, 1, true, RolGrupo.ADMIN_GRUPO);
    }

    @Transactional(readOnly = true)
    public PageResponse<GrupoResponse> buscarGrupos(UUID carreraId, String q, int page, int size) {
        UsuarioEntity usuario = getCurrentUsuario();
        UUID usuarioId = usuario.getId();
        // Al estudiante se le muestran los grupos de su carrera y aquellos en los que ya participa.
        UUID carreraVisible = AccesoPorCarrera.carreraParaBuscar(usuario, carreraId);
        boolean incluirMisGrupos = usuario.getRol() != RolUsuario.ADMINISTRADOR;
        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));

        String query = StringUtils.hasText(q) ? q.trim() : null;
        Page<GrupoEstudioEntity> result = query == null
                ? grupoRepository.buscarGrupos(usuarioId, carreraVisible, incluirMisGrupos, pageable)
                : grupoRepository.buscarGruposConTexto(usuarioId, carreraVisible, incluirMisGrupos, query, pageable);

        List<GrupoResponse> content = result.getContent().stream()
                .map(grupo -> toGrupoResponse(grupo, usuarioId))
                .toList();

        return PageResponse.<GrupoResponse>builder()
                .content(content)
                .page(result.getNumber())
                .size(result.getSize())
                .totalElements(result.getTotalElements())
                .totalPages(result.getTotalPages())
                .last(result.isLast())
                .build();
    }

    @Transactional(readOnly = true)
    public GrupoResponse obtenerGrupo(UUID grupoId) {
        UsuarioEntity usuario = getCurrentUsuario();
        GrupoEstudioEntity grupo = findGrupoWithDetails(grupoId);
        validarCarreraDelGrupo(grupo, usuario);
        validarAccesoGrupo(grupo, usuario.getId());
        return toGrupoResponse(grupo, usuario.getId());
    }

    @Transactional(readOnly = true)
    public GrupoResponse buscarPorCodigo(String codigo) {
        String codigoNormalizado = codigo.trim().toUpperCase();
        GrupoEstudioEntity grupo = grupoRepository.findByCodigoInvitacionIgnoreCase(codigoNormalizado)
                .orElseThrow(() -> new BusinessException("CODE_NOT_FOUND", "Código de invitación inválido"));

        UsuarioEntity usuario = getCurrentUsuario();
        validarCarreraDelGrupo(grupo, usuario);
        return toGrupoResponse(grupo, usuario.getId());
    }

    @Transactional
    public GrupoResponse unirsePorCodigo(String codigo) {
        String codigoNormalizado = codigo.trim().toUpperCase();
        GrupoEstudioEntity grupo = grupoRepository.findByCodigoInvitacionIgnoreCase(codigoNormalizado)
                .orElseThrow(() -> new BusinessException("CODE_NOT_FOUND", "Código de invitación inválido"));

        UnirseGrupoRequest joinRequest = new UnirseGrupoRequest();
        joinRequest.setCodigoInvitacion(codigoNormalizado);
        return unirseGrupo(grupo.getId(), joinRequest);
    }

    @Transactional
    public GrupoResponse unirseGrupo(UUID grupoId, UnirseGrupoRequest request) {
        UsuarioEntity usuario = getCurrentUsuario();
        GrupoEstudioEntity grupo = findGrupoWithDetails(grupoId);

        if (miembroRepository.existsByGrupoIdAndUsuarioId(grupoId, usuario.getId())) {
            throw new BusinessException("ALREADY_MEMBER", "Ya eres miembro de este grupo");
        }
        AccesoPorCarrera.validar(usuario, grupo.getCarrera().getId(), "Este grupo es de otra carrera");

        long miembros = miembroRepository.countByGrupoId(grupoId);
        if (miembros >= grupo.getMaxMiembros()) {
            throw new BusinessException("GROUP_FULL", "El grupo ha alcanzado el máximo de miembros");
        }

        if (Boolean.TRUE.equals(grupo.getPrivado())) {
            String codigo = request != null ? request.getCodigoInvitacion() : null;
            if (!StringUtils.hasText(codigo) || !grupo.getCodigoInvitacion().equalsIgnoreCase(codigo.trim())) {
                throw new BusinessException("INVALID_CODE", "Código de invitación inválido");
            }
        }

        agregarMiembro(grupo, usuario, RolGrupo.MIEMBRO);
        return grupoMapper.toResponse(grupo, miembros + 1, true, RolGrupo.MIEMBRO);
    }

    @Transactional
    public GrupoResponse editarGrupo(UUID grupoId, UpdateGrupoRequest request) {
        UsuarioEntity usuario = getCurrentUsuario();
        UUID usuarioId = usuario.getId();
        GrupoEstudioEntity grupo = findGrupoWithDetails(grupoId);
        validarPuedeEditar(grupo, usuarioId);

        CarreraEntity carrera = carreraRepository.findById(request.getCarreraId())
                .orElseThrow(() -> new BusinessException("CARRERA_NOT_FOUND", "Carrera no encontrada"));
        if (!carrera.getId().equals(grupo.getCarrera().getId())) {
            AccesoPorCarrera.validar(usuario, carrera.getId(), "No puedes pasar el grupo a otra carrera");
        }

        AsignaturaEntity asignatura = null;
        if (request.getAsignaturaId() != null) {
            asignatura = asignaturaRepository.findByIdWithCarrera(request.getAsignaturaId())
                    .orElseThrow(() -> new BusinessException("ASIGNATURA_NOT_FOUND", "Asignatura no encontrada"));
            if (!asignatura.getCarrera().getId().equals(carrera.getId())) {
                throw new BusinessException("ASIGNATURA_INVALID", "La asignatura no pertenece a la carrera seleccionada");
            }
        }

        long miembros = miembroRepository.countByGrupoId(grupoId);
        if (request.getMaxMiembros() < miembros) {
            throw new BusinessException("MAX_MIEMBROS_INVALID",
                    "El máximo no puede ser menor que los " + miembros + " integrantes actuales");
        }

        grupo.setNombre(request.getNombre().trim());
        grupo.setDescripcion(StringUtils.hasText(request.getDescripcion()) ? request.getDescripcion().trim() : null);
        grupo.setCarrera(carrera);
        grupo.setAsignatura(asignatura);
        grupo.setMaxMiembros(request.getMaxMiembros());
        grupo.setPrivado(request.getPrivado());
        grupoRepository.save(grupo);

        return toGrupoResponse(grupo, usuarioId);
    }

    /**
     * Envía la invitación por correo con el vínculo para unirse. Si el correo pertenece a un usuario
     * registrado, además recibe una notificación in-app.
     */
    @Transactional
    public List<InvitacionResponse> invitarPorCorreo(UUID grupoId, List<String> emails) {
        UsuarioEntity invitador = getCurrentUsuario();
        GrupoEstudioEntity grupo = findGrupoWithDetails(grupoId);
        validarMembresia(grupoId, invitador.getId());

        String link = frontendUrl + "/grupos/unirse/" + grupo.getCodigoInvitacion();
        Set<String> procesados = new LinkedHashSet<>();
        for (String email : emails) {
            if (email != null && StringUtils.hasText(email)) {
                procesados.add(email.trim().toLowerCase(Locale.ROOT));
            }
        }

        List<InvitacionResponse> resultados = new ArrayList<>();
        for (String email : procesados) {
            if (!CORREO_INSTITUCIONAL.matcher(email).matches()) {
                resultados.add(InvitacionResponse.invalido(email));
                continue;
            }

            Optional<UsuarioEntity> registrado = usuarioRepository.findByEmailIgnoreCase(email);
            if (registrado.isPresent()
                    && miembroRepository.existsByGrupoIdAndUsuarioId(grupoId, registrado.get().getId())) {
                resultados.add(InvitacionResponse.yaEsMiembro(email));
                continue;
            }
            if (registrado.filter(u -> !AccesoPorCarrera.puedeAcceder(u, grupo.getCarrera().getId())).isPresent()) {
                resultados.add(InvitacionResponse.otraCarrera(email));
                continue;
            }

            emailPort.sendGroupInvitationEmail(
                    email, grupo.getNombre(), invitador.getNombre(), link, grupo.getCodigoInvitacion());
            registrado.ifPresent(usuario -> notificacionService.notificarInvitacionGrupo(
                    usuario, grupo.getNombre(), invitador.getNombre(), grupo.getCodigoInvitacion()));
            resultados.add(InvitacionResponse.enviada(email));
        }
        return resultados;
    }

    /**
     * Si sale el último integrante, el grupo se elimina junto con su chat. Si sale el administrador,
     * la administración pasa al integrante que lleva más tiempo en el grupo.
     */
    @Transactional
    public SalidaGrupoResponse salirGrupo(UUID grupoId) {
        UsuarioEntity usuario = getCurrentUsuario();
        GrupoMiembroEntity membresia = miembroRepository.findByGrupoIdAndUsuarioId(grupoId, usuario.getId())
                .orElseThrow(() -> new BusinessException("NOT_MEMBER", "No eres miembro de este grupo"));

        long totalMiembros = miembroRepository.countByGrupoId(grupoId);

        if (totalMiembros == 1) {
            grupoRepository.eliminarGrupo(grupoId);
            return new SalidaGrupoResponse(true, null);
        }

        boolean esAdmin = membresia.getRol() == RolGrupo.ADMIN_GRUPO;
        miembroRepository.delete(membresia);
        miembroRepository.flush();

        String nuevoAdministrador = null;
        if (esAdmin) {
            List<GrupoMiembroEntity> restantes = miembroRepository.findMiembrosOrdenados(grupoId);
            if (!restantes.isEmpty()) {
                GrupoMiembroEntity nuevoAdmin = restantes.get(0);
                nuevoAdmin.setRol(RolGrupo.ADMIN_GRUPO);
                miembroRepository.save(nuevoAdmin);
                nuevoAdministrador = nuevoAdmin.getUsuario().getNombre();
            }
        }
        return new SalidaGrupoResponse(false, nuevoAdministrador);
    }

    @Transactional(readOnly = true)
    public List<MiembroGrupoResponse> listarMiembros(UUID grupoId) {
        validarMembresia(grupoId, getCurrentUserId());
        return miembroRepository.findByGrupoIdWithUsuario(grupoId).stream()
                .map(grupoMapper::toMiembroResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public PageResponse<MensajeGrupoResponse> listarMensajes(UUID grupoId, int page, int size) {
        validarMembresia(grupoId, getCurrentUserId());

        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.ASC, "createdAt"));
        Page<MensajeGrupoEntity> result = mensajeRepository.findByGrupoId(grupoId, pageable);

        List<MensajeGrupoResponse> content = result.getContent().stream()
                .map(grupoMapper::toMensajeResponse)
                .toList();

        return PageResponse.<MensajeGrupoResponse>builder()
                .content(content)
                .page(result.getNumber())
                .size(result.getSize())
                .totalElements(result.getTotalElements())
                .totalPages(result.getTotalPages())
                .last(result.isLast())
                .build();
    }

    @Transactional
    public MensajeGrupoResponse enviarMensaje(UUID grupoId, EnviarMensajeRequest request) {
        UsuarioEntity usuario = getCurrentUsuario();
        validarMembresia(grupoId, usuario.getId());

        GrupoEstudioEntity grupo = grupoRepository.findById(grupoId)
                .orElseThrow(() -> new EntityNotFoundException("Grupo no encontrado"));

        MensajeGrupoEntity mensaje = new MensajeGrupoEntity();
        mensaje.setGrupo(grupo);
        mensaje.setUsuario(usuario);
        mensaje.setContenido(request.getContenido().trim());

        MensajeGrupoEntity saved = mensajeRepository.save(mensaje);
        saved.setUsuario(usuario);
        MensajeGrupoResponse response = grupoMapper.toMensajeResponse(saved);
        messagingTemplate.convertAndSend("/topic/grupos/" + grupoId, response);

        miembroRepository.findByGrupoIdWithUsuario(grupoId).stream()
                .filter(m -> !m.getUsuario().getId().equals(usuario.getId()))
                .forEach(m -> notificacionService.notificarMensajeGrupo(
                        m.getUsuario().getId(),
                        grupo.getNombre(),
                        usuario.getNombre(),
                        grupoId));

        return response;
    }

    private GrupoResponse toGrupoResponse(GrupoEstudioEntity grupo, UUID usuarioId) {
        long miembros = miembroRepository.countByGrupoId(grupo.getId());
        var membresia = miembroRepository.findByGrupoIdAndUsuarioId(grupo.getId(), usuarioId);
        boolean esMiembro = membresia.isPresent();
        RolGrupo rol = membresia.map(GrupoMiembroEntity::getRol).orElse(null);
        return grupoMapper.toResponse(grupo, miembros, esMiembro, rol);
    }

    /** Quien ya es integrante conserva su grupo aunque un administrador le haya corregido la carrera. */
    private void validarCarreraDelGrupo(GrupoEstudioEntity grupo, UsuarioEntity usuario) {
        if (!AccesoPorCarrera.puedeAcceder(usuario, grupo.getCarrera().getId())
                && !miembroRepository.existsByGrupoIdAndUsuarioId(grupo.getId(), usuario.getId())) {
            throw new BusinessException(AccesoPorCarrera.CODIGO, "Este grupo es de otra carrera");
        }
    }

    private void validarAccesoGrupo(GrupoEstudioEntity grupo, UUID usuarioId) {
        if (Boolean.TRUE.equals(grupo.getPrivado())
                && !miembroRepository.existsByGrupoIdAndUsuarioId(grupo.getId(), usuarioId)) {
            throw new BusinessException("FORBIDDEN", "No tienes acceso a este grupo privado");
        }
    }

    /** Puede editar quien creó el grupo (si sigue siendo integrante) o el administrador actual del grupo. */
    private void validarPuedeEditar(GrupoEstudioEntity grupo, UUID usuarioId) {
        var membresia = miembroRepository.findByGrupoIdAndUsuarioId(grupo.getId(), usuarioId);
        boolean esAdmin = membresia.map(m -> m.getRol() == RolGrupo.ADMIN_GRUPO).orElse(false);
        boolean esCreador = membresia.isPresent() && grupo.getCreador().getId().equals(usuarioId);
        if (!esAdmin && !esCreador) {
            throw new BusinessException("GROUP_ADMIN_REQUIRED",
                    "Solo quien creó el grupo o su administrador pueden editarlo");
        }
    }

    private void validarMembresia(UUID grupoId, UUID usuarioId) {
        if (!miembroRepository.existsByGrupoIdAndUsuarioId(grupoId, usuarioId)) {
            throw new BusinessException("NOT_MEMBER", "Debes ser miembro del grupo para realizar esta acción");
        }
    }

    private GrupoEstudioEntity findGrupoWithDetails(UUID grupoId) {
        return grupoRepository.findByIdWithDetails(grupoId)
                .orElseThrow(() -> new EntityNotFoundException("Grupo no encontrado"));
    }

    private void agregarMiembro(GrupoEstudioEntity grupo, UsuarioEntity usuario, RolGrupo rol) {
        GrupoMiembroEntity miembro = new GrupoMiembroEntity();
        miembro.setId(new GrupoMiembroId(grupo.getId(), usuario.getId()));
        miembro.setGrupo(grupo);
        miembro.setUsuario(usuario);
        miembro.setRol(rol);
        miembroRepository.save(miembro);
    }

    private String generarCodigoInvitacion() {
        String codigo;
        do {
            StringBuilder builder = new StringBuilder(6);
            for (int i = 0; i < 6; i++) {
                builder.append(CODIGO_CHARS.charAt(RANDOM.nextInt(CODIGO_CHARS.length())));
            }
            codigo = builder.toString();
        } while (grupoRepository.existsByCodigoInvitacion(codigo));
        return codigo;
    }

    private UUID getCurrentUserId() {
        return getCurrentUsuario().getId();
    }

    private UsuarioEntity getCurrentUsuario() {
        UserPrincipal principal = (UserPrincipal) SecurityContextHolder.getContext()
                .getAuthentication()
                .getPrincipal();
        return usuarioRepository.findById(principal.getId())
                .orElseThrow(() -> new EntityNotFoundException("Usuario no encontrado"));
    }
}
