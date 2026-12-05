package br.edu.ifsp.kaluana.appointment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import br.edu.ifsp.kaluana.access.AccessLogService;
import br.edu.ifsp.kaluana.access.AccessSettingsService;
import br.edu.ifsp.kaluana.appointment.AppointmentDTOs.Agreement;
import br.edu.ifsp.kaluana.appointment.AppointmentDTOs.AgreementsRequest;
import br.edu.ifsp.kaluana.appointment.AppointmentDTOs.AppointmentRequest;
import br.edu.ifsp.kaluana.appointment.AppointmentDTOs.ItemRequest;
import br.edu.ifsp.kaluana.guardian.MinorConsentService;
import br.edu.ifsp.kaluana.pairing.PairingProperties;
import br.edu.ifsp.kaluana.pairing.PairingService;
import br.edu.ifsp.kaluana.support.PostgresIntegrationTest;
import jakarta.persistence.EntityManager;

@Import({AppointmentService.class, PairingService.class, AccessSettingsService.class, MinorConsentService.class,
        AccessLogService.class, AppointmentIntegrationTest.Fixed.class})
@EnableConfigurationProperties(PairingProperties.class)
class AppointmentIntegrationTest extends PostgresIntegrationTest {

    static final Instant NOW = Instant.parse("2027-03-10T15:00:00Z");

    @TestConfiguration
    static class Fixed {
        @Bean
        Clock clock() {
            return Clock.fixed(NOW, ZoneOffset.UTC);
        }
    }

    @Autowired AppointmentService service;
    @Autowired EntityManager em;

    private AppointmentRequest request(String title, int daysFromNow) {
        return new AppointmentRequest(title, "Dra. Ana", "Clínica", OffsetDateTime.ofInstant(NOW, ZoneOffset.UTC).plusDays(daysFromNow));
    }

    private void link(UUID viewer, UUID patient, boolean shareAppointments) {
        jdbc.update("INSERT INTO responsible_links (responsible_id, primary_user_id, relationship, share_appointments)"
                + " VALUES (?, ?, 'HEALTH_PROFESSIONAL', ?)", viewer, patient, shareAppointments);
    }

    @Test
    void crudDeConsultaEDoCadernoComExclusaoLogica() {
        UUID user = insertUser("PRIMARY");

        var created = service.create(user, request("Retorno", 5));
        var item = service.addItem(user, created.id(), new ItemRequest("Levar exames", false));
        service.addItem(user, created.id(), new ItemRequest("Perguntar sobre sono", false));
        service.updateItem(user, created.id(), item.id(), new ItemRequest("Levar exames", true));
        em.flush();
        em.clear();

        var detail = service.get(user, created.id());
        assertThat(detail.items()).hasSize(2);
        assertThat(detail.itemsDone()).isEqualTo(1);
        assertThat(service.upcoming(user)).singleElement().satisfies(a -> {
            assertThat(a.itemsTotal()).isEqualTo(2);
            assertThat(a.itemsDone()).isEqualTo(1);
        });

        service.update(user, created.id(), request("Retorno com a Dra. Ana", 6));
        service.deleteItem(user, created.id(), item.id());
        em.flush();
        em.clear();
        assertThat(service.get(user, created.id()).items()).hasSize(1);
        assertThat(service.get(user, created.id()).title()).isEqualTo("Retorno com a Dra. Ana");

        service.delete(user, created.id());
        em.flush();
        em.clear();
        assertThat(service.upcoming(user)).isEmpty();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM appointments WHERE id = ? AND deleted_at IS NOT NULL",
                Integer.class, created.id())).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM appointment_items WHERE appointment_id = ? AND deleted_at IS NOT NULL",
                Integer.class, created.id())).isEqualTo(2);
    }

    @Test
    void usuarioNaoAcessaAConsultaDeOutro() {
        UUID owner = insertUser("PRIMARY");
        UUID other = insertUser("PRIMARY");
        var created = service.create(owner, request("Privada", 3));

        assertThatThrownBy(() -> service.get(other, created.id())).isInstanceOfSatisfying(ResponseStatusException.class,
                e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND));
        assertThatThrownBy(() -> service.addItem(other, created.id(), new ItemRequest("x", false)))
                .isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> service.delete(other, created.id())).isInstanceOf(ResponseStatusException.class);
    }

    @Test
    void combinadosViramTarefasLigadasAConsulta() {
        UUID user = insertUser("PRIMARY");
        var created = service.create(user, request("Retorno", -1));

        var tasks = service.createAgreements(user, created.id(), new AgreementsRequest(List.of(
                new Agreement("Tomar o remédio às 8h", null),
                new Agreement("Marcar exame", LocalDate.of(2027, 3, 20)))));

        assertThat(tasks).hasSize(2);
        assertThat(tasks).allSatisfy(t -> assertThat(t.originAppointmentId()).isEqualTo(created.id()));
        em.flush();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM tasks WHERE origin_appointment_id = ? AND user_id = ?",
                Integer.class, created.id(), user)).isEqualTo(2);
    }

    @Test
    void vinculadoSoVeAsConsultasSeAPessoaLiberou() {
        UUID patient = insertUser("PRIMARY");
        UUID pro = insertUser("PROFESSIONAL");
        UUID blocked = insertUser("PROFESSIONAL");
        service.addItem(patient, service.create(patient, request("Retorno", 2)).id(), new ItemRequest("Levar exames", false));
        link(pro, patient, true);
        link(blocked, patient, false);

        var seen = service.linked(pro, patient);

        assertThat(seen).singleElement().satisfies(a -> assertThat(a.items()).hasSize(1));
        assertThatThrownBy(() -> service.linked(blocked, patient)).isInstanceOfSatisfying(ResponseStatusException.class,
                e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN));
        em.flush();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM access_logs WHERE primary_user_id = ? AND action = 'VIEW_APPOINTMENTS'",
                Integer.class, patient)).isEqualTo(1);
    }
}
