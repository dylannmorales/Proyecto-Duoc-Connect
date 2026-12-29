package cl.duoc.connect.application.service;

import cl.duoc.connect.application.dto.response.ApunteDescarga;
import cl.duoc.connect.application.dto.response.ApunteResponse;
import cl.duoc.connect.application.dto.response.InvitacionResponse;
import cl.duoc.connect.application.port.out.EmailPort;
import cl.duoc.connect.application.dto.response.PageResponse;
import cl.duoc.connect.application.mapper.ApunteMapper;
import cl.duoc.connect.application.port.out.FileStoragePort;
import cl.duoc.connect.domain.exception.BusinessException;
import cl.duoc.connect.domain.exception.EntityNotFoundException;
import cl.duoc.connect.infrastructure.persistence.entity.ApunteEntity;
import cl.duoc.connect.infrastructure.persistence.entity.AsignaturaEntity;
import cl.duoc.connect.infrastructure.persistence.entity.UsuarioEntity;
import cl.duoc.connect.infrastructure.persistence.entity.ValoracionApunteEntity;
import cl.duoc.connect.infrastructure.persistence.entity.ValoracionApunteId;
import cl.duoc.connect.infrastructure.persistence.repository.ApunteJpaRepository;
import cl.duoc.connect.infrastructure.persistence.repository.AsignaturaJpaRepository;
import cl.duoc.connect.infrastructure.persistence.repository.CarreraJpaRepository;
import cl.duoc.connect.infrastructure.persistence.repository.UsuarioJpaRepository;
import cl.duoc.connect.infrastructure.persistence.repository.ValoracionApunteJpaRepository;
import cl.duoc.connect.infrastructure.security.UserPrincipal;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ApunteService {

    private final ApunteJpaRepository apunteRepository;
    private final CarreraJpaRepository carreraRepository;
    private final AsignaturaJpaRepository asignaturaRepository;
    private final UsuarioJpaRepository usuarioRepository;
    private final ValoracionApunteJpaRepository valoracionRepository;
    private final FileStoragePort fileStoragePort;
    private final ApunteMapper apunteMapper;
    private final EmailPort emailPort;
    private final NotificacionService notificacionService;

    private static final Pattern CORREO_INSTITUCIONAL = Pattern.compile("^[^@\\s]+@duocuc\\.cl$");

    @Value("${app.frontend-url:http://localhost:5173}")
    private String frontendUrl;

    @Transactional
    public ApunteResponse subirApunte(
            String titulo,
            String descripcion,
            UUID carreraId,
            UUID asignaturaId,
            MultipartFile file) {

        UsuarioEntity usuario = getCurrentUsuario();

        if (!StringUtils.hasText(titulo)) {
            throw new BusinessException("VALIDATION_ERROR", "El título es obligatorio");
        }

        if (!carreraRepository.existsById(carreraId)) {
            throw new BusinessException("CARRERA_NOT_FOUND", "Carrera no encontrada");
        }
        AccesoPorCarrera.validar(usuario, carreraId, "Solo puedes subir apuntes de tu carrera");

        AsignaturaEntity asignatura = asignaturaRepository.findByIdWithCarrera(asignaturaId)
                .orElseThrow(() -> new BusinessException("ASIGNATURA_NOT_FOUND", "Asignatura no encontrada"));

        if (!asignatura.getCarrera().getId().equals(carreraId)) {
            throw new BusinessException("ASIGNATURA_INVALID", "La asignatura no pertenece a la carrera seleccionada");
        }

        String archivoUrl = fileStoragePort.storeApuntePdf(file);
        String nombreArchivo = StringUtils.cleanPath(
                file.getOriginalFilename() != null ? file.getOriginalFilename() : "apunte.pdf");

        ApunteEntity apunte = new ApunteEntity();
        apunte.setTitulo(titulo.trim());
        apunte.setDescripcion(StringUtils.hasText(descripcion) ? descripcion.trim() : null);
        apunte.setUsuario(usuario);
        apunte.setAsignatura(asignatura);
        apunte.setArchivoUrl(archivoUrl);
        apunte.setNombreArchivo(nombreArchivo);
        apunte.setTamanoBytes(file.getSize());

        ApunteEntity saved = apunteRepository.save(apunte);
        saved.setUsuario(usuario);
        saved.setAsignatura(asignatura);

        return apunteMapper.toResponse(saved, null);
    }

    @Transactional(readOnly = true)
    public PageResponse<ApunteResponse> buscarApuntes(
            UUID carreraId,
            UUID asignaturaId,
            String q,
            int page,
            int size) {

        UsuarioEntity usuario = getCurrentUsuario();
        UUID carreraVisible = AccesoPorCarrera.carreraParaBuscar(usuario, carreraId);
        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
        String query = StringUtils.hasText(q) ? q.trim() : null;

        Page<ApunteEntity> result = query == null
                ? apunteRepository.buscarApuntes(carreraVisible, asignaturaId, pageable)
                : apunteRepository.buscarApuntesConTexto(carreraVisible, asignaturaId, query, pageable);

        Map<UUID, Short> misValoraciones = result.isEmpty()
                ? Map.of()
                : valoracionRepository
                        .findByUsuarioIdAndApunteIdIn(
                                usuario.getId(),
                                result.getContent().stream().map(ApunteEntity::getId).toList())
                        .stream()
                        .collect(Collectors.toMap(v -> v.getApunte().getId(), ValoracionApunteEntity::getPuntuacion));

        List<ApunteResponse> content = result.getContent().stream()
                .map(apunte -> apunteMapper.toResponse(apunte, misValoraciones.get(apunte.getId())))
                .toList();

        return PageResponse.<ApunteResponse>builder()
                .content(content)
                .page(result.getNumber())
                .size(result.getSize())
                .totalElements(result.getTotalElements())
                .totalPages(result.getTotalPages())
                .last(result.isLast())
                .build();
    }

    @Transactional(readOnly = true)
    public ApunteResponse obtenerApunte(UUID id) {
        UsuarioEntity usuario = getCurrentUsuario();
        ApunteEntity apunte = findApunteAccesible(id, usuario);
        Short miValoracion = valoracionRepository.findByApunteIdAndUsuarioId(id, usuario.getId())
                .map(ValoracionApunteEntity::getPuntuacion)
                .orElse(null);
        return apunteMapper.toResponse(apunte, miValoracion);
    }

    @Transactional
    public ApunteDescarga descargarApunte(UUID id) {
        ApunteEntity apunte = findApunteAccesible(id, getCurrentUsuario());
        Resource resource = fileStoragePort.loadAsResource(apunte.getArchivoUrl());
        apunteRepository.incrementarDescargas(id);
        return new ApunteDescarga(resource, apunte.getNombreArchivo());
    }

    @Transactional
    public ApunteResponse valorarApunte(UUID id, short puntuacion) {
        UsuarioEntity usuario = getCurrentUsuario();
        ApunteEntity apunte = findApunteAccesible(id, usuario);

        if (apunte.getUsuario().getId().equals(usuario.getId())) {
            throw new BusinessException("RATING_OWN_NOTE", "No puedes valorar tu propio apunte");
        }

        ValoracionApunteEntity valoracion = valoracionRepository
                .findByApunteIdAndUsuarioId(id, usuario.getId())
                .orElseGet(() -> {
                    ValoracionApunteEntity nueva = new ValoracionApunteEntity();
                    nueva.setId(new ValoracionApunteId(id, usuario.getId()));
                    nueva.setApunte(apunte);
                    nueva.setUsuario(usuario);
                    return nueva;
                });
        valoracion.setPuntuacion(puntuacion);
        valoracionRepository.saveAndFlush(valoracion);

        Double promedio = valoracionRepository.promedioPorApunte(id);
        apunte.setPromedioValoracion(BigDecimal.valueOf(promedio == null ? 0 : promedio)
                .setScale(2, RoundingMode.HALF_UP));
        apunte.setTotalValoraciones((int) valoracionRepository.countByApunteId(id));
        apunteRepository.save(apunte);

        return apunteMapper.toResponse(apunte, puntuacion);
    }

    /**
     * Comparte el apunte por correo institucional (estilo "Compartir" de Google Drive). Si el
     * destinatario está registrado, además recibe una notificación in-app con el enlace.
     */
    @Transactional
    public List<InvitacionResponse> compartirPorCorreo(UUID apunteId, List<String> emails, String mensaje) {
        UsuarioEntity remitente = getCurrentUsuario();
        ApunteEntity apunte = findApunteAccesible(apunteId, remitente);
        UUID carreraId = apunte.getCarrera().getId();
        String link = frontendUrl + "/apuntes/" + apunte.getId();
        String nota = StringUtils.hasText(mensaje) ? mensaje.trim() : null;

        Set<String> procesados = new LinkedHashSet<>();
        for (String email : emails) {
            if (StringUtils.hasText(email)) {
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
            if (registrado.filter(u -> !AccesoPorCarrera.puedeAcceder(u, carreraId)).isPresent()) {
                resultados.add(InvitacionResponse.otraCarrera(email));
                continue;
            }
            emailPort.sendNoteShareEmail(
                    email, apunte.getTitulo(), apunte.getAsignatura().getNombre(), remitente.getNombre(), link, nota);
            registrado
                    .filter(u -> !u.getId().equals(remitente.getId()))
                    .ifPresent(u -> notificacionService.notificarApunteCompartido(
                            u, apunte.getTitulo(), remitente.getNombre(), apunte.getId()));
            resultados.add(InvitacionResponse.compartido(email));
        }
        return resultados;
    }

    /** El autor conserva el acceso a sus apuntes aunque un administrador le haya corregido la carrera. */
    private ApunteEntity findApunteAccesible(UUID id, UsuarioEntity usuario) {
        ApunteEntity apunte = apunteRepository.findByIdWithDetails(id)
                .orElseThrow(() -> new EntityNotFoundException("Apunte no encontrado"));
        if (!apunte.getUsuario().getId().equals(usuario.getId())) {
            AccesoPorCarrera.validar(usuario, apunte.getCarrera().getId(), "Este apunte es de otra carrera");
        }
        return apunte;
    }

    private UsuarioEntity getCurrentUsuario() {
        UserPrincipal principal = (UserPrincipal) SecurityContextHolder.getContext()
                .getAuthentication()
                .getPrincipal();
        return usuarioRepository.findById(principal.getId())
                .orElseThrow(() -> new EntityNotFoundException("Usuario no encontrado"));
    }
}
