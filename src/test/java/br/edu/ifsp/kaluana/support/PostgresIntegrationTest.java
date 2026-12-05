package br.edu.ifsp.kaluana.support;

import java.util.UUID;

import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * Base dos testes de integração com PostgreSQL real (Flyway aplica todas as migrações).
 * Só roda quando KALUANA_TEST_DB_URL está definida, por exemplo:
 * KALUANA_TEST_DB_URL=jdbc:postgresql://localhost:55432/kaluana (usuário e senha: KALUANA_TEST_DB_USER/PASSWORD, padrão kaluana).
 * Cada teste roda numa transação que é desfeita no fim.
 */
@DataJpaTest(properties = {
        "app.jwt.secret=segredo-de-teste-com-mais-de-32-caracteres-ok",
        "app.pairing.code-expiration-minutes=15",
        "spring.jpa.hibernate.ddl-auto=validate"})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@EnabledIfEnvironmentVariable(named = "KALUANA_TEST_DB_URL", matches = ".+")
public abstract class PostgresIntegrationTest {

    @Autowired
    protected JdbcTemplate jdbc;

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> System.getenv("KALUANA_TEST_DB_URL"));
        registry.add("spring.datasource.username",
                () -> System.getenv().getOrDefault("KALUANA_TEST_DB_USER", "kaluana"));
        registry.add("spring.datasource.password",
                () -> System.getenv().getOrDefault("KALUANA_TEST_DB_PASSWORD", "kaluana"));
    }

    protected UUID insertUser(String role) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO users (id, name, email, hash_password, role) VALUES (?, ?, ?, 'x', ?)",
                id, "Teste " + id, id + "@teste.local", role);
        return id;
    }
}
