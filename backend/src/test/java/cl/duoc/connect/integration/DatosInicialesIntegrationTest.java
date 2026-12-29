package cl.duoc.connect.integration;

import cl.duoc.connect.domain.enums.RolUsuario;
import cl.duoc.connect.infrastructure.config.AdminBootstrap;
import cl.duoc.connect.infrastructure.config.DemoDataSeeder;
import cl.duoc.connect.infrastructure.persistence.entity.CarreraEntity;
import cl.duoc.connect.infrastructure.persistence.entity.UsuarioEntity;
import cl.duoc.connect.infrastructure.persistence.repository.GrupoEstudioJpaRepository;
import cl.duoc.connect.infrastructure.persistence.repository.PerfilProyectoJpaRepository;
import cl.duoc.connect.infrastructure.persistence.repository.PreguntaJpaRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.config.AutowireCapableBeanFactory;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Administrador inicial y datos de demostración. Estas clases no se cargan con el perfil "test", por eso se crean a
 * mano. Cada prueba corre en una transacción que se revierte al terminar.
 */
@Transactional
class DatosInicialesIntegrationTest extends IntegrationTest {

    @Autowired private AutowireCapableBeanFactory beans;
    @Autowired private GrupoEstudioJpaRepository grupos;
    @Autowired private PreguntaJpaRepository preguntas;
    @Autowired private PerfilProyectoJpaRepository perfiles;

    @BeforeEach
    void carreraDeInformatica() {
        if (carreras.findAll().stream().noneMatch(c -> "INF".equals(c.getCodigo()))) {
            CarreraEntity informatica = new CarreraEntity();
            informatica.setId(UUID.randomUUID());
            informatica.setCodigo("INF");
            informatica.setNombre("Ingeniería en Informática");
            informatica.setCreatedAt(Instant.now());
            carreras.save(informatica);
        }
    }

    private AdminBootstrap bootstrap(String email, String password) {
        AdminBootstrap bootstrap = beans.createBean(AdminBootstrap.class);
        ReflectionTestUtils.setField(bootstrap, "adminEmail", email);
        ReflectionTestUtils.setField(bootstrap, "adminPassword", password);
        return bootstrap;
    }

    @Test
    @DisplayName("El administrador inicial se crea una vez y no se modifica en los siguientes arranques")
    void administradorInicial() {
        String email = "admin." + sufijo() + "@duocuc.cl";
        bootstrap(email, "Primera-clave-1").run(null);
        bootstrap(email, "Otra-clave-2").run(null);

        UsuarioEntity admin = usuarios.findByEmailIgnoreCase(email).orElseThrow();
        assertThat(admin.getRol()).isEqualTo(RolUsuario.ADMINISTRADOR);
        assertThat(passwordEncoder.matches("Primera-clave-1", admin.getPasswordHash())).isTrue();
    }

    @Test
    @DisplayName("Sin contraseña configurada no se crea un administrador")
    void administradorSinClave() {
        String email = "admin." + sufijo() + "@duocuc.cl";
        bootstrap(email, "").run(null);
        assertThat(usuarios.existsByEmailIgnoreCase(email)).isFalse();
    }

    @Test
    @DisplayName("Los datos de demostración se cargan una sola vez aunque la aplicación se reinicie")
    void datosDeDemostracion() {
        long gruposAntes = grupos.count();
        long preguntasAntes = preguntas.count();
        long perfilesAntes = perfiles.count();
        DemoDataSeeder seeder = beans.createBean(DemoDataSeeder.class);

        seeder.run(null);
        seeder.run(null);

        assertThat(grupos.count() - gruposAntes).isEqualTo(6);
        assertThat(preguntas.count() - preguntasAntes).isEqualTo(6);
        assertThat(perfiles.count() - perfilesAntes).isEqualTo(3);
        assertThat(usuarios.findByEmailIgnoreCase("daniel@duocuc.cl")).isPresent();
        assertThat(preguntas.findAll()).filteredOn(p -> p.getUsuario().getEmail().equals("daniel@duocuc.cl"))
                .allSatisfy(p -> assertThat(p.getVotos()).isEqualTo(2));
    }
}
