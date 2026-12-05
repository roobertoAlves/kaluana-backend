package br.edu.ifsp.kaluana.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.web.server.ResponseStatusException;

import br.edu.ifsp.kaluana.auth.RefreshToken;
import br.edu.ifsp.kaluana.auth.RefreshTokenRepository;
import br.edu.ifsp.kaluana.pairing.ResponsibleLink;
import br.edu.ifsp.kaluana.pairing.ResponsibleLinkRepository;
import br.edu.ifsp.kaluana.support.PostgresIntegrationTest;
import jakarta.persistence.EntityManager;

@Import(UserService.class)
class AccountDeletionIntegrationTest extends PostgresIntegrationTest {

    @Autowired UserService userService;
    @Autowired UserRepository users;
    @Autowired ResponsibleLinkRepository links;
    @Autowired RefreshTokenRepository refreshTokens;
    @Autowired EntityManager em;

    private void sync() {
        em.flush();
        em.clear();
    }

    @Test
    void excluirContaMarcaRevogaVinculosESessoes() {
        UUID primary = insertUser("PRIMARY");
        UUID responsible = insertUser("RESPONSIBLE");
        links.save(new ResponsibleLink(responsible, primary));
        refreshTokens.save(new RefreshToken(primary, "hash-" + primary, OffsetDateTime.now().plusDays(1)));
        sync();
        String email = jdbc.queryForObject("SELECT email FROM users WHERE id = ?", String.class, primary);

        userService.deleteAccount(primary);
        sync();

        assertThat(users.findById(primary)).isEmpty();
        assertThat(users.findByEmailIgnoreCase(email)).as("login da conta excluída").isEmpty();
        assertThat(users.existsByEmailIgnoreCase(email)).as("e-mail segue reservado").isTrue();
        assertThat(links.findAllInvolving(responsible)).as("responsável perde o acesso").isEmpty();
        assertThat(jdbc.queryForObject("SELECT revoked_at IS NOT NULL FROM responsible_links WHERE primary_user_id = ?",
                Boolean.class, primary)).isTrue();
        assertThat(jdbc.queryForObject("SELECT revoked_at IS NOT NULL FROM refresh_tokens WHERE user_id = ?",
                Boolean.class, primary)).isTrue();
        assertThat(jdbc.queryForObject("SELECT deleted_at IS NOT NULL FROM users WHERE id = ?", Boolean.class, primary))
                .isTrue();
        assertThatThrownBy(() -> userService.me(primary)).isInstanceOf(ResponseStatusException.class);
    }

    @Test
    void vinculoRevogadoPodeSerRecriado() {
        UUID primary = insertUser("PRIMARY");
        UUID responsible = insertUser("RESPONSIBLE");
        ResponsibleLink first = links.save(new ResponsibleLink(responsible, primary));
        first.revoke();
        sync();

        links.save(new ResponsibleLink(responsible, primary));
        sync();

        assertThat(links.findAllInvolving(primary)).hasSize(1);
    }

    @Test
    void anonimizaSoContasExcluidasHaMaisDeNDias() {
        UUID old = insertUser("PRIMARY");
        UUID recent = insertUser("PRIMARY");
        Instant now = Instant.parse("2027-02-01T12:00:00Z");
        jdbc.update("UPDATE users SET deleted_at = ?, nickname = 'apelido' WHERE id = ?",
                OffsetDateTime.ofInstant(now.minusSeconds(31L * 86400), ZoneOffset.UTC), old);
        jdbc.update("UPDATE users SET deleted_at = ? WHERE id = ?",
                OffsetDateTime.ofInstant(now.minusSeconds(10L * 86400), ZoneOffset.UTC), recent);
        UUID task = UUID.randomUUID();
        jdbc.update("INSERT INTO tasks (id, user_id, title, priority, status, created_at, updated_at, deleted_at)"
                + " VALUES (?, ?, 'Segredo médico', 'LOW', 'TODO', now(), now(), now())", task, old);
        jdbc.update("INSERT INTO task_steps (task_id, text, position, done, created_at) VALUES (?, 'etapa privada', 0, false, now())", task);
        jdbc.update("INSERT INTO life_events (user_id, category, note, urgent, occurred_at, created_at) VALUES (?, 'SOCIAL', 'texto livre', false, now(), now())", old);

        var service = new AccountAnonymizationService(jdbc, Clock.fixed(now, ZoneOffset.UTC), 30,
                new AvatarService(null, null, System.getProperty("java.io.tmpdir"), 2097152));
        int total = service.anonymizeDue();

        assertThat(total).isEqualTo(1);
        var row = jdbc.queryForMap("SELECT name, email, nickname, anonymized_at FROM users WHERE id = ?", old);
        assertThat(row.get("name")).isEqualTo("Conta excluída");
        assertThat((String) row.get("email")).endsWith("@anonimizado.invalid");
        assertThat(row.get("nickname")).isNull();
        assertThat(row.get("anonymized_at")).isNotNull();
        assertThat(jdbc.queryForObject("SELECT title FROM tasks WHERE id = ?", String.class, task)).isEqualTo("[removido]");
        assertThat(jdbc.queryForObject("SELECT text FROM task_steps WHERE task_id = ?", String.class, task)).isEqualTo("[removido]");
        assertThat(jdbc.queryForObject("SELECT note FROM life_events WHERE user_id = ?", String.class, old)).isNull();
        assertThat(jdbc.queryForObject("SELECT anonymized_at FROM users WHERE id = ?", Object.class, recent)).isNull();
        assertThat(service.anonymizeDue()).as("idempotente").isZero();
    }
}
