package br.edu.ifsp.kaluana.task;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;

import br.edu.ifsp.kaluana.contact.ContactMethod;
import br.edu.ifsp.kaluana.contact.TrustedContactRequestDTO;
import br.edu.ifsp.kaluana.contact.TrustedContactService;
import br.edu.ifsp.kaluana.event.EventCategory;
import br.edu.ifsp.kaluana.event.LifeEventRequestDTO;
import br.edu.ifsp.kaluana.event.LifeEventService;
import br.edu.ifsp.kaluana.reminder.ReminderFrequency;
import br.edu.ifsp.kaluana.reminder.ReminderInsistence;
import br.edu.ifsp.kaluana.reminder.ReminderRequestDTO;
import br.edu.ifsp.kaluana.reminder.ReminderService;
import br.edu.ifsp.kaluana.support.PostgresIntegrationTest;
import jakarta.persistence.EntityManager;

@Import({TaskService.class, LifeEventService.class, ReminderService.class, TrustedContactService.class})
class SoftDeleteIntegrationTest extends PostgresIntegrationTest {

    @Autowired TaskService tasks;
    @Autowired LifeEventService events;
    @Autowired ReminderService reminders;
    @Autowired TrustedContactService contacts;
    @Autowired EntityManager em;

    private boolean deletedButStored(String table, UUID id) {
        em.flush();
        em.clear();
        Integer rows = jdbc.queryForObject(
                "SELECT count(*) FROM " + table + " WHERE id = ? AND deleted_at IS NOT NULL", Integer.class, id);
        return rows == 1;
    }

    @Test
    void tarefaExcluidaSomeDaListaMasContinuaNoBanco() {
        UUID user = insertUser("PRIMARY");
        TaskResponseDTO task = tasks.create(user,
                new TaskRequestDTO("Estudar", TaskPriority.LOW, 30, null, null, List.of("A", "B")));

        tasks.delete(user, task.id());

        assertThat(tasks.list(user, null)).isEmpty();
        assertThat(deletedButStored("tasks", task.id())).isTrue();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM task_steps WHERE task_id = ?", Integer.class, task.id()))
                .isEqualTo(2);
    }

    @Test
    void eventoExcluidoSomeDaListaMasContinuaNoBanco() {
        UUID user = insertUser("PRIMARY");
        UUID id = events.create(user, new LifeEventRequestDTO(EventCategory.SOCIAL, "nota", false, null)).id();

        events.delete(user, id);

        assertThat(events.list(user)).isEmpty();
        assertThat(deletedButStored("life_events", id)).isTrue();
    }

    @Test
    void lembreteExcluidoSomeDaListaMasContinuaNoBanco() {
        UUID user = insertUser("PRIMARY");
        UUID id = reminders.create(user, new ReminderRequestDTO("Remédio", LocalTime.of(8, 0), 0,
                ReminderFrequency.DAILY, ReminderInsistence.LOW, true)).id();

        reminders.delete(user, id);

        assertThat(reminders.list(user)).isEmpty();
        assertThat(deletedButStored("reminders", id)).isTrue();
    }

    @Test
    void contatoExcluidoSomeDaListaMasContinuaNoBanco() {
        UUID user = insertUser("PRIMARY");
        UUID id = contacts.create(user, new TrustedContactRequestDTO("Mãe", ContactMethod.LIGACAO, "11999999999")).id();

        contacts.delete(user, id);

        assertThat(contacts.list(user)).isEmpty();
        assertThat(deletedButStored("trusted_contacts", id)).isTrue();
    }
}
