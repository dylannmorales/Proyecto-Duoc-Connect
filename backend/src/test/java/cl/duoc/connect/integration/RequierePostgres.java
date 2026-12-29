package cl.duoc.connect.integration;

import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.lang.annotation.ElementType;
import java.lang.annotation.Inherited;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Ejecuta la clase solo si {@code TEST_POSTGRES_URL} apunta a una base de pruebas; si no, se omite. */
@Inherited
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@EnabledIfEnvironmentVariable(named = "TEST_POSTGRES_URL", matches = "jdbc:postgresql:.+",
        disabledReason = "Define TEST_POSTGRES_URL para ejecutar las pruebas de integración (ver docs/pruebas.md)")
@interface RequierePostgres {
}
