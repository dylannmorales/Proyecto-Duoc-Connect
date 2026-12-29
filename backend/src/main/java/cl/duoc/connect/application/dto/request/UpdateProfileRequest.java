package cl.duoc.connect.application.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

import java.util.UUID;

@Getter
@Setter
public class UpdateProfileRequest {

    @NotBlank(message = "El nombre es obligatorio")
    @Size(max = 150, message = "El nombre no puede superar 150 caracteres")
    private String nombre;

    /** Opcional. Un estudiante no puede cambiarla: si viene, debe ser la que ya tiene. */
    private UUID carreraId;

    @NotNull(message = "La sede es obligatoria")
    private UUID sedeId;

    @NotNull(message = "El semestre es obligatorio")
    @Min(value = 1, message = "El semestre mínimo es 1")
    @Max(value = 8, message = "El semestre máximo es 8")
    private Short semestre;
}
