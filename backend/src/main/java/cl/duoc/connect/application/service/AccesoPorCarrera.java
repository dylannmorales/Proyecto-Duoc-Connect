package cl.duoc.connect.application.service;

import cl.duoc.connect.domain.enums.RolUsuario;
import cl.duoc.connect.domain.exception.BusinessException;
import cl.duoc.connect.infrastructure.persistence.entity.UsuarioEntity;

import java.util.UUID;

/**
 * Regla central de acceso por carrera: un estudiante solo ve y publica contenido de su propia carrera.
 * El administrador no tiene restricción, porque modera toda la plataforma.
 */
final class AccesoPorCarrera {

    static final String CODIGO = "CARRERA_RESTRINGIDA";

    private AccesoPorCarrera() {
    }

    static boolean puedeAcceder(UsuarioEntity usuario, UUID carreraId) {
        return usuario.getRol() == RolUsuario.ADMINISTRADOR || usuario.getCarrera().getId().equals(carreraId);
    }

    static void validar(UsuarioEntity usuario, UUID carreraId, String mensaje) {
        if (!puedeAcceder(usuario, carreraId)) {
            throw new BusinessException(CODIGO, mensaje);
        }
    }

    /**
     * Carrera por la que se filtra una búsqueda: el estudiante siempre queda en la suya (pedir otra es
     * un error) y el administrador puede elegir cualquiera, o ninguna (null) para verlas todas.
     */
    static UUID carreraParaBuscar(UsuarioEntity usuario, UUID carreraSolicitada) {
        if (usuario.getRol() == RolUsuario.ADMINISTRADOR) {
            return carreraSolicitada;
        }
        if (carreraSolicitada != null) {
            validar(usuario, carreraSolicitada, "Solo puedes buscar contenido de tu carrera");
        }
        return usuario.getCarrera().getId();
    }
}
