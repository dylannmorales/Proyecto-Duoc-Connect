package cl.duoc.connect.integration;

import cl.duoc.connect.domain.enums.RolGrupo;
import cl.duoc.connect.infrastructure.persistence.entity.GrupoEstudioEntity;
import cl.duoc.connect.infrastructure.persistence.entity.GrupoMiembroEntity;
import cl.duoc.connect.infrastructure.persistence.entity.GrupoMiembroId;
import cl.duoc.connect.infrastructure.persistence.entity.UsuarioEntity;
import cl.duoc.connect.infrastructure.persistence.repository.GrupoEstudioJpaRepository;
import cl.duoc.connect.infrastructure.persistence.repository.GrupoMiembroJpaRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.messaging.converter.MappingJackson2MessageConverter;
import org.springframework.messaging.simp.stomp.StompFrameHandler;
import org.springframework.messaging.simp.stomp.StompHeaders;
import org.springframework.messaging.simp.stomp.StompSession;
import org.springframework.messaging.simp.stomp.StompSessionHandlerAdapter;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.messaging.WebSocketStompClient;

import java.lang.reflect.Type;
import java.util.Map;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Chat en tiempo real con un servidor y clientes WebSocket reales. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ChatWebSocketIntegrationTest extends IntegrationTest {

    @LocalServerPort private int puerto;
    @Autowired private GrupoEstudioJpaRepository grupos;
    @Autowired private GrupoMiembroJpaRepository miembros;

    private WebSocketStompClient cliente;
    private GrupoEstudioEntity grupo;
    private UsuarioEntity ana;
    private UsuarioEntity leo;

    @BeforeEach
    void preparar() {
        cliente = new WebSocketStompClient(new StandardWebSocketClient());
        cliente.setMessageConverter(new MappingJackson2MessageConverter());
        ana = nuevoEstudiante("Ana");
        leo = nuevoEstudiante("Leo");
        grupo = new GrupoEstudioEntity();
        grupo.setNombre("Chat");
        grupo.setCarrera(carrera);
        grupo.setCreador(ana);
        grupo.setMaxMiembros((short) 5);
        grupo.setPrivado(true);
        grupo.setCodigoInvitacion(sufijo());
        grupo = grupos.save(grupo);
        agregar(ana);
        agregar(leo);
    }

    @AfterEach
    void cerrar() {
        cliente.stop();
    }

    private void agregar(UsuarioEntity usuario) {
        GrupoMiembroEntity miembro = new GrupoMiembroEntity();
        miembro.setId(new GrupoMiembroId(grupo.getId(), usuario.getId()));
        miembro.setGrupo(grupo);
        miembro.setUsuario(usuario);
        miembro.setRol(RolGrupo.MIEMBRO);
        miembros.save(miembro);
    }

    private StompSession conectar(String authorization) throws Exception {
        StompHeaders headers = new StompHeaders();
        if (authorization != null) {
            headers.add("Authorization", authorization);
        }
        return cliente.connectAsync("ws://localhost:" + puerto + "/ws-native", new WebSocketHttpHeaders(), headers,
                new StompSessionHandlerAdapter() { }).get(10, TimeUnit.SECONDS);
    }

    private BlockingQueue<Map<?, ?>> escuchar(StompSession sesion) {
        BlockingQueue<Map<?, ?>> recibidos = new LinkedBlockingQueue<>();
        sesion.subscribe("/topic/grupos/" + grupo.getId(), new StompFrameHandler() {
            @Override
            public Type getPayloadType(StompHeaders headers) {
                return Map.class;
            }

            @Override
            public void handleFrame(StompHeaders headers, Object payload) {
                recibidos.add((Map<?, ?>) payload);
            }
        });
        return recibidos;
    }

    /** La suscripción es asíncrona: se reenvía hasta que llegue el primer mensaje. */
    private Map<?, ?> enviarHastaRecibir(StompSession emisor, String texto, BlockingQueue<Map<?, ?>> recibidos)
            throws InterruptedException {
        for (int intento = 0; intento < 20; intento++) {
            emisor.send("/app/grupos/" + grupo.getId() + "/mensajes", Map.of("contenido", texto));
            Map<?, ?> mensaje = recibidos.poll(500, TimeUnit.MILLISECONDS);
            if (mensaje != null) {
                return mensaje;
            }
        }
        return null;
    }

    @Test
    @DisplayName("Un mensaje llega al instante a otro integrante y queda guardado")
    void mensajeEnTiempoReal() throws Exception {
        BlockingQueue<Map<?, ?>> recibidos = escuchar(conectar(bearer(leo)));

        Map<?, ?> mensaje = enviarHastaRecibir(conectar(bearer(ana)), "Hola en vivo", recibidos);

        assertThat(mensaje).isNotNull();
        assertThat(mensaje.get("contenido")).isEqualTo("Hola en vivo");
        assertThat(mensaje.get("usuarioNombre")).isEqualTo("Ana");
        assertThat(leer(getComo(leo, "/grupos/{id}/mensajes", grupo.getId()), "$.data.content[0].contenido")
                .toString()).isEqualTo("Hola en vivo");
    }

    @Test
    @DisplayName("Quien no es integrante no recibe los mensajes del grupo")
    void ajenoNoRecibe() throws Exception {
        BlockingQueue<Map<?, ?>> delAjeno = escuchar(conectar(bearer(nuevoEstudiante("Eva"))));
        BlockingQueue<Map<?, ?>> deLeo = escuchar(conectar(bearer(leo)));

        assertThat(enviarHastaRecibir(conectar(bearer(ana)), "Solo para el grupo", deLeo)).isNotNull();
        assertThat(delAjeno.poll(1, TimeUnit.SECONDS)).isNull();
    }

    @Test
    @DisplayName("Sin un token válido no se puede conectar al chat")
    void conexionSinToken() {
        assertThatThrownBy(() -> conectar(null)).isInstanceOf(ExecutionException.class);
        assertThatThrownBy(() -> conectar("Bearer falso")).isInstanceOf(ExecutionException.class);
    }
}
