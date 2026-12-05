package br.edu.ifsp.kaluana.professional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import br.edu.ifsp.kaluana.access.AccessLogService;
import br.edu.ifsp.kaluana.access.AccessSettingsService;
import br.edu.ifsp.kaluana.guardian.MinorConsentService;
import br.edu.ifsp.kaluana.pairing.PairingProperties;
import br.edu.ifsp.kaluana.pairing.PairingService;
import br.edu.ifsp.kaluana.professional.PatientDTOs.PatientPage;
import br.edu.ifsp.kaluana.responsible.DependentsService;
import br.edu.ifsp.kaluana.support.PostgresIntegrationTest;
import jakarta.persistence.EntityManager;

@Import({ProfessionalService.class, PairingService.class, AccessSettingsService.class, MinorConsentService.class,
        AccessLogService.class, DependentsService.class, ProfessionalIntegrationTest.Fixed.class})
@org.springframework.boot.context.properties.EnableConfigurationProperties(PairingProperties.class)
class ProfessionalIntegrationTest extends PostgresIntegrationTest {

    static final Instant NOW = Instant.parse("2027-03-10T15:00:00Z");

    @TestConfiguration
    static class Fixed {
        @Bean
        Clock clock() {
            return Clock.fixed(NOW, ZoneOffset.UTC);
        }
    }

    @Autowired ProfessionalService professional;
    @Autowired DependentsService dependents;
    @Autowired PairingService pairing;
    @Autowired MinorConsentService minors;
    @Autowired EntityManager em;

    private UUID link(UUID viewer, UUID patient, String relationship, boolean events, boolean checkIns, boolean usage,
            boolean tasks, boolean reports) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO responsible_links (id, responsible_id, primary_user_id, relationship, share_events,"
                + " share_check_ins, share_usage, share_tasks, share_reports) VALUES (?,?,?,?,?,?,?,?,?)",
                id, viewer, patient, relationship, events, checkIns, usage, tasks, reports);
        return id;
    }

    private void checkIn(UUID user, String day, int level) {
        jdbc.update("INSERT INTO check_ins (user_id, day, level) VALUES (?, ?::date, ?)", user, day, level);
    }

    private int logs(UUID patient, String action) {
        em.flush();
        return jdbc.queryForObject("SELECT count(*) FROM access_logs WHERE primary_user_id = ? AND action = ?",
                Integer.class, patient, action);
    }

    private UUID user(String role, String name) {
        UUID id = insertUser(role);
        jdbc.update("UPDATE users SET name = ? WHERE id = ?", name, id);
        return id;
    }

    @Test
    void profissionalComTresPacientesListaOsTresEOPacienteRevogaOAcesso() {
        UUID pro = insertUser("PROFESSIONAL");
        UUID a = user("PRIMARY", "Ana");
        UUID b = user("PRIMARY", "Bruno");
        UUID c = user("PRIMARY", "Carla");
        link(pro, a, "HEALTH_PROFESSIONAL", false, true, true, true, true);
        link(pro, b, "HEALTH_PROFESSIONAL", false, true, true, true, true);
        link(pro, c, "HEALTH_PROFESSIONAL", false, true, true, true, true);

        PatientPage page = professional.patients(pro, 0, 20);

        assertThat(page.total()).isEqualTo(3);
        assertThat(page.items()).extracting(PatientDTOs.PatientItem::name).containsExactly("Ana", "Bruno", "Carla");
        assertThat(logs(a, "VIEW_PATIENTS")).isEqualTo(1);

        pairing.unlink(b, pro);
        em.flush();
        em.clear();

        assertThat(professional.patients(pro, 0, 20).items()).extracting(PatientDTOs.PatientItem::name)
                .containsExactly("Ana", "Carla");
        assertThatThrownBy(() -> professional.summary(pro, b, LocalDate.of(2027, 3, 1), LocalDate.of(2027, 3, 10)))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN));
    }

    @Test
    void alertaDeDiasSemCheckInSoApareceSeOPacienteAutorizou() {
        UUID pro = insertUser("PROFESSIONAL");
        UUID shared = user("PRIMARY", "Com permissão");
        UUID hidden = user("PRIMARY", "Sem permissão");
        link(pro, shared, "HEALTH_PROFESSIONAL", false, true, false, false, true);
        link(pro, hidden, "HEALTH_PROFESSIONAL", false, false, false, false, true);
        checkIn(shared, "2027-03-05", 3);
        checkIn(hidden, "2027-03-05", 3);

        var items = professional.patients(pro, 0, 20).items();

        assertThat(items.get(0).name()).isEqualTo("Com permissão");
        assertThat(items.get(0).daysWithoutCheckIn()).isEqualTo(5L);
        assertThat(items.get(1).daysWithoutCheckIn()).isNull();
        assertThat(items.get(1).lastCheckInDay()).isNull();
    }

    @Test
    void resumoPorPeriodoTraSoOQueFoiAutorizadoESemTextoLivre() {
        UUID pro = insertUser("PROFESSIONAL");
        UUID patient = user("PRIMARY", "Paciente");
        link(pro, patient, "HEALTH_PROFESSIONAL", false, true, false, true, true);
        checkIn(patient, "2027-03-02", 4);
        checkIn(patient, "2027-03-03", 2);
        checkIn(patient, "2027-02-20", 5);
        jdbc.update("INSERT INTO tasks (user_id, title, priority, status, completed_at, created_at, updated_at)"
                + " VALUES (?, 'Concluída', 'LOW', 'DONE', '2027-03-04T12:00:00Z', now(), now())", patient);
        jdbc.update("INSERT INTO tasks (user_id, title, priority, status, created_at, updated_at) VALUES (?, 'Aberta', 'LOW', 'TODO', now(), now())", patient);
        jdbc.update("INSERT INTO day_reviews (user_id, review_date, moved_tomorrow, unscheduled, completed) VALUES (?, '2027-03-04', 2, 0, 1)", patient);

        var summary = professional.summary(pro, patient, LocalDate.of(2027, 3, 1), LocalDate.of(2027, 3, 10));

        assertThat(summary.checkIns().count()).isEqualTo(2);
        assertThat(summary.tasks().completed()).isEqualTo(1);
        assertThat(summary.tasks().open()).isEqualTo(1);
        assertThat(summary.tasks().postponed()).isEqualTo(2);
        assertThat(summary.usage()).as("uso não autorizado").isNull();
        assertThat(summary.disclaimer()).contains("Não é diagnóstico");
        assertThat(logs(patient, "VIEW_SUMMARY")).isEqualTo(1);
    }

    @Test
    void semPermissaoDeRelatorioOResumoRetorna403() {
        UUID pro = insertUser("PROFESSIONAL");
        UUID patient = user("PRIMARY", "Paciente");
        link(pro, patient, "HEALTH_PROFESSIONAL", false, true, true, true, false);

        assertThatThrownBy(() -> professional.summary(pro, patient, LocalDate.of(2027, 3, 1), LocalDate.of(2027, 3, 10)))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN));
    }

    @Test
    void menorDe12SemConsentimentoNaoCompartilhaNadaEDepoisCompartilha() {
        UUID pro = insertUser("PROFESSIONAL");
        UUID guardian = insertUser("RESPONSIBLE");
        UUID child = user("PRIMARY", "Criança");
        jdbc.update("UPDATE users SET birth_date = '2020-01-01' WHERE id = ?", child);
        link(pro, child, "HEALTH_PROFESSIONAL", false, true, true, true, true);
        link(guardian, child, "FAMILY", false, true, true, true, true);
        checkIn(child, "2027-03-09", 4);

        assertThat(professional.patients(pro, 0, 20).items().get(0).blocked()).isTrue();
        assertThat(professional.patients(pro, 0, 20).items().get(0).lastCheckInDay()).isNull();
        assertThatThrownBy(() -> professional.summary(pro, child, LocalDate.of(2027, 3, 1), LocalDate.of(2027, 3, 10)))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN));
        assertThat(dependents.list(guardian).get(0).blocked()).isTrue();

        minors.give(guardian, child);
        em.flush();
        em.clear();

        assertThat(professional.patients(pro, 0, 20).items().get(0).blocked()).isFalse();
        assertThat(professional.summary(pro, child, LocalDate.of(2027, 3, 1), LocalDate.of(2027, 3, 10)).checkIns().count())
                .isEqualTo(1);

        minors.revoke(guardian, child);
        em.flush();
        em.clear();
        assertThat(professional.patients(pro, 0, 20).items().get(0).blocked()).isTrue();
    }

    @Test
    void adolescenteDe12a17TemContaPropriaSemConsentimento() {
        UUID pro = insertUser("PROFESSIONAL");
        UUID teen = user("PRIMARY", "Adolescente");
        jdbc.update("UPDATE users SET birth_date = '2013-03-01' WHERE id = ?", teen); // 14 anos em 2027-03-10
        link(pro, teen, "HEALTH_PROFESSIONAL", false, true, true, true, true);

        assertThat(professional.patients(pro, 0, 20).items().get(0).blocked()).isFalse();
    }

    @Test
    void soFamiliarVinculadoDaConsentimento() {
        UUID other = insertUser("RESPONSIBLE");
        UUID guardian = insertUser("RESPONSIBLE");
        UUID child = user("PRIMARY", "Criança");
        jdbc.update("UPDATE users SET birth_date = '2020-01-01' WHERE id = ?", child);
        link(guardian, child, "OTHER", false, false, false, false, false);

        assertThatThrownBy(() -> minors.give(other, child)).isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> minors.give(guardian, child)).as("vínculo não é FAMILY").isInstanceOf(ResponseStatusException.class);
    }

    @Test
    void responsavelComDoisDependentesRecebeDoisResumosSoComCamposAutorizados() {
        UUID guardian = insertUser("RESPONSIBLE");
        UUID d1 = user("PRIMARY", "Dep Um");
        UUID d2 = user("PRIMARY", "Dep Dois");
        link(guardian, d1, "FAMILY", false, true, false, true, false);
        link(guardian, d2, "FAMILY", false, false, true, false, false);
        checkIn(d1, "2027-03-10", 4);
        checkIn(d2, "2027-03-10", 2);

        var list = dependents.list(guardian);

        assertThat(list).hasSize(2);
        var one = list.get(1);
        assertThat(one.name()).isEqualTo("Dep Um");
        assertThat(one.today().checkInLevel()).isEqualTo((short) 4);
        assertThat(one.today().tasksOpen()).isNotNull();
        assertThat(one.today().focusSessions()).isNull();
        var two = list.get(0);
        assertThat(two.name()).isEqualTo("Dep Dois");
        assertThat(two.today().checkInLevel()).as("check-in não autorizado").isNull();
        assertThat(two.today().tasksDone()).isNull();
        assertThat(two.today().focusSessions()).isEqualTo(0L);
        assertThat(logs(d1, "VIEW_DEPENDENTS")).isEqualTo(1);
    }

    @Test
    void listaMostraAProximaConsultaEOsItensDaPautaSoComPermissao() {
        UUID pro = insertUser("PROFESSIONAL");
        UUID shared = user("PRIMARY", "Libera");
        UUID hidden = user("PRIMARY", "Nao libera");
        link(pro, shared, "HEALTH_PROFESSIONAL", false, false, false, false, true);
        link(pro, hidden, "HEALTH_PROFESSIONAL", false, false, false, false, true);
        jdbc.update("UPDATE responsible_links SET share_appointments = true WHERE primary_user_id = ?", shared);
        for (UUID patient : new UUID[] {shared, hidden}) {
            UUID appointment = UUID.randomUUID();
            jdbc.update("INSERT INTO appointments (id, user_id, title, scheduled_at) VALUES (?, ?, 'Retorno', '2027-03-12T14:00:00Z')", appointment, patient);
            jdbc.update("INSERT INTO appointment_items (appointment_id, text) VALUES (?, 'a'), (?, 'b')", appointment, appointment);
        }

        var items = professional.patients(pro, 0, 20).items();

        assertThat(items.get(0).name()).isEqualTo("Libera");
        assertThat(items.get(0).agendaItems()).isEqualTo(2);
        assertThat(items.get(0).nextAppointment()).isNotNull();
        assertThat(items.get(1).agendaItems()).isNull();
        assertThat(items.get(1).nextAppointment()).isNull();
    }

    @Test
    void vincularPorCodigoCriaVinculoDeProfissionalDeSaude() {
        UUID pro = insertUser("PROFESSIONAL");
        UUID patient = user("PRIMARY", "Paciente");
        String code = pairing.generateCode(patient).code();

        var linked = pairing.linkByCode(pro, br.edu.ifsp.kaluana.user.UserRole.PROFESSIONAL, code);

        assertThat(linked.userId()).isEqualTo(patient);
        assertThat(pairing.findLink(pro, patient).orElseThrow().getRelationship())
                .isEqualTo(br.edu.ifsp.kaluana.pairing.LinkRelationship.HEALTH_PROFESSIONAL);
        assertThatThrownBy(() -> pairing.linkByCode(pro, br.edu.ifsp.kaluana.user.UserRole.PROFESSIONAL, code))
                .as("código usa uma vez só").isInstanceOf(ResponseStatusException.class);
    }
}
