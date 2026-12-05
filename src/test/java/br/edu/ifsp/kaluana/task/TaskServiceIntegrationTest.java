package br.edu.ifsp.kaluana.task;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;

import br.edu.ifsp.kaluana.support.PostgresIntegrationTest;
import jakarta.persistence.EntityManager;

@Import(TaskService.class)
class TaskServiceIntegrationTest extends PostgresIntegrationTest {

    @Autowired
    TaskService taskService;

    @Autowired
    EntityManager em;

    private TaskRequestDTO request(List<String> steps) {
        return new TaskRequestDTO("Entregar o TCC", TaskPriority.HIGH, 30, null, null, steps);
    }

    @Test
    void criaEditaERemoveEtapaSemCascata() {
        UUID userId = insertUser("PRIMARY");

        TaskResponseDTO created = taskService.create(userId, request(List.of("Abrir arquivo", "Ler")));
        assertThat(created.steps()).hasSize(2);

        TaskResponseDTO added = taskService.addStep(userId, created.id(), new TaskStepRequestDTO("Revisar", false));
        assertThat(added.steps()).hasSize(3);

        UUID stepId = added.steps().get(0).id();
        taskService.updateStep(userId, created.id(), stepId, new TaskStepRequestDTO("Abrir o arquivo", true));
        em.flush();
        em.clear();
        assertThat(jdbc.queryForObject("SELECT done FROM task_steps WHERE id = ?", Boolean.class, stepId)).isTrue();

        taskService.removeStep(userId, created.id(), stepId);
        em.flush();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM task_steps WHERE task_id = ?", Integer.class, created.id()))
                .isEqualTo(2);
    }

    @Test
    void apagarTarefaComEtapasNaoGeraErroDeChaveEstrangeira() {
        UUID userId = insertUser("PRIMARY");
        TaskResponseDTO created = taskService.create(userId, request(List.of("A", "B", "C")));
        em.flush();
        em.clear();

        taskService.delete(userId, created.id());
        em.flush();

        assertThat(jdbc.queryForObject("SELECT count(*) FROM task_steps WHERE task_id = ?", Integer.class, created.id()))
                .isEqualTo(3);
        assertThat(jdbc.queryForObject("SELECT deleted_at IS NOT NULL FROM tasks WHERE id = ?", Boolean.class, created.id()))
                .isTrue();
    }
}
