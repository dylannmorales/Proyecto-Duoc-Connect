package cl.duoc.connect.application.dto.response;

/** Resultado de invitar un correo a un grupo. estado: ENVIADA, YA_ES_MIEMBRO, OTRA_CARRERA o INVALIDO. */
public record InvitacionResponse(String email, String estado, String mensaje) {

    public static InvitacionResponse enviada(String email) {
        return new InvitacionResponse(email, "ENVIADA", "Invitación enviada");
    }

    public static InvitacionResponse compartido(String email) {
        return new InvitacionResponse(email, "ENVIADA", "Apunte compartido");
    }

    public static InvitacionResponse yaEsMiembro(String email) {
        return new InvitacionResponse(email, "YA_ES_MIEMBRO", "Ya es miembro del grupo");
    }

    public static InvitacionResponse otraCarrera(String email) {
        return new InvitacionResponse(email, "OTRA_CARRERA", "Es estudiante de otra carrera");
    }

    public static InvitacionResponse invalido(String email) {
        return new InvitacionResponse(email, "INVALIDO", "Debe ser un correo institucional @duocuc.cl");
    }
}
