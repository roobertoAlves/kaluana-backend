package br.edu.ifsp.kaluana.assistant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import br.edu.ifsp.kaluana.support.PostgresIntegrationTest;
import br.edu.ifsp.kaluana.task.ReviewAction;
import br.edu.ifsp.kaluana.task.TaskService;
import jakarta.persistence.EntityManager;

@Import({AiConsentService.class, AiSuggestionService.class, TaskService.class, AiAgentIntegrationTest.Fixed.class})
class AiAgentIntegrationTest extends PostgresIntegrationTest {

    static final Instant NOW = Instant.parse("2027-04-10T12:00:00Z");

    @TestConfiguration
    static class Fixed {
        @Bean
        Clock clock() {
            return Clock.fixed(NOW, ZoneOffset.UTC);
        }
    }

    @Autowired AiConsentService consent;
    @Autowired AiSuggestionService agent;
    @Autowired TaskService taskService;
    @Autowired EntityManager em;

    private UUID appointment(UUID user, String when, String agenda) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO appointments (id, user_id, title, scheduled_at, agenda_text) VALUES (?, ?, 'Retorno', ?::timestamptz, ?)",
                id, user, when, agenda);
        return id;
    }

    @Test
    void semConsentimentoARotaDaIaRetorna403EDepoisDeAceitarLibera() {
        UUID user = insertUser("PRIMARY");

        assertThatThrownBy(() -> consent.require(user)).isInstanceOfSatisfying(ResponseStatusException.class,
                e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN));
        assertThat(consent.isActive(user)).isFalse();

        consent.grant(user);
        em.flush();
        em.clear();
        consent.require(user);

        consent.revoke(user);
        em.flush();
        em.clear();
        assertThat(consent.isActive(user)).as("revogar desliga na hora").isFalse();
        assertThatThrownBy(() -> consent.require(user)).isInstanceOf(ResponseStatusException.class);

        consent.grant(user);
        em.flush();
        em.clear();
        assertThat(consent.isActive(user)).as("pode consentir de novo").isTrue();
    }

    @Test
    void ConsultaEm2DiasSemPautaGeraSugestaoEAceitarDevolveAAcao() {
        UUID user = insertUser("PRIMARY");
        UUID appt = appointment(user, "2027-04-12T11:00:00Z", null);

        var list = agent.pending(user);

        assertThat(list).singleElement().satisfies(s -> {
            assertThat(s.type()).isEqualTo(AiSuggestion.Type.AGENDA_REVIEW);
            assertThat(s.refId()).isEqualTo(appt);
            assertThat(s.message()).contains("2 dias");
        });

        var accepted = agent.accept(user, list.get(0).id());
        assertThat(accepted.action()).isEqualTo("OPEN_AGENDA");
        em.flush();
        em.clear();
        assertThat(agent.pending(user)).as("aceita não volta").isEmpty();
        assertThat(jdbc.queryForObject("SELECT status FROM ai_suggestions WHERE id = ?", String.class, accepted.id())).isEqualTo("ACCEPTED");
    }

    @Test
    void consultaComPautaJaCompartilhadaNaoGeraSugestaoDePauta() {
        UUID user = insertUser("PRIMARY");
        appointment(user, "2027-04-12T11:00:00Z", "- Levar exames");

        assertThat(agent.pending(user)).isEmpty();
    }

    @Test
    void tarefaAdiada3VezesSugereQuebrarEmEtapasEDispensarNaoVoltaNoMesmoDia() {
        UUID user = insertUser("PRIMARY");
        UUID task = UUID.randomUUID();
        jdbc.update("INSERT INTO tasks (id, user_id, title, priority, status, postponed_count, created_at, updated_at)"
                + " VALUES (?, ?, 'Declarar imposto', 'HIGH', 'TODO', 3, now(), now())", task, user);

        var first = agent.pending(user);
        assertThat(first).singleElement().satisfies(s -> {
            assertThat(s.type()).isEqualTo(AiSuggestion.Type.BREAK_TASK);
            assertThat(s.message()).contains("Declarar imposto").contains("3 vezes");
        });

        agent.dismiss(user, first.get(0).id());
        em.flush();
        em.clear();

        assertThat(agent.pending(user)).as("dispensada hoje não volta").isEmpty();
        assertThat(jdbc.queryForObject("SELECT status FROM ai_suggestions WHERE id = ?", String.class, first.get(0).id()))
                .isEqualTo("DISMISSED");
    }

    @Test
    void geraNoMaximoTresSugestoes() {
        UUID user = insertUser("PRIMARY");
        for (int i = 0; i < 5; i++) {
            jdbc.update("INSERT INTO tasks (user_id, title, priority, status, postponed_count, created_at, updated_at)"
                    + " VALUES (?, ?, 'LOW', 'TODO', 4, now(), now())", user, "Tarefa " + i);
        }

        assertThat(agent.pending(user)).hasSize(3);
        em.flush();
        em.clear();
        assertThat(agent.pending(user)).hasSize(3);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM ai_suggestions WHERE user_id = ?", Integer.class, user)).isEqualTo(3);
    }

    @Test
    void faltamItensParaLevarNasProximas24Horas() {
        UUID user = insertUser("PRIMARY");
        UUID appt = appointment(user, "2027-04-11T09:00:00Z", "- pauta pronta");
        jdbc.update("INSERT INTO appointment_items (appointment_id, text, done) VALUES (?, 'Exames', false), (?, 'Carteirinha', true)", appt, appt);

        var list = agent.pending(user);

        assertThat(list).singleElement().satisfies(s -> {
            assertThat(s.type()).isEqualTo(AiSuggestion.Type.BRING_ITEMS);
            assertThat(s.message()).contains("Faltam 1 item");
        });
    }

    @Test
    void revisaoDoDiaQueEmpurraParaAmanhaContaOAdiamento() {
        UUID user = insertUser("PRIMARY");
        var created = taskService.create(user, new br.edu.ifsp.kaluana.task.TaskRequestDTO(
                "Ligar para o banco", br.edu.ifsp.kaluana.task.TaskPriority.MEDIUM, null, null, null, null));

        for (int i = 0; i < 3; i++) {
            taskService.applyReview(user, created.id(), ReviewAction.TOMORROW, LocalDate.of(2027, 4, 10).plusDays(i));
        }
        em.flush();

        assertThat(jdbc.queryForObject("SELECT postponed_count FROM tasks WHERE id = ?", Integer.class, created.id())).isEqualTo(3);
        assertThat(agent.pending(user)).singleElement().satisfies(s -> assertThat(s.type()).isEqualTo(AiSuggestion.Type.BREAK_TASK));
    }
}
