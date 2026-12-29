package cl.duoc.connect.application.dto.request;

import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

import java.util.UUID;

@Getter
@Setter
public class UpdateCarreraRequest {

    @NotNull(message = "La carrera es obligatoria")
    private UUID carreraId;
}
