package br.edu.ifsp.kaluana.assistant;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import br.edu.ifsp.kaluana.appointment.Appointment;
import br.edu.ifsp.kaluana.appointment.AppointmentItemRepository;
import br.edu.ifsp.kaluana.appointment.AppointmentRepository;
import br.edu.ifsp.kaluana.task.Task;
import br.edu.ifsp.kaluana.task.TaskRepository;

/**
 * Agente proativo sem push do servidor: ao abrir o app, calcula por regras (sem chamar a IA e sem enviar dados) até
 * 3 sugestões pendentes. Aceitar não grava nada além do status: devolve a ação que o app abre, e a mudança só vale
 * depois do aceite do usuário nessa tela.
 */
@Service
public class AiSuggestionService {

    public static final int MAX_PENDING = 3;
    public static final int POSTPONED_LIMIT = 3;

    public record Accepted(UUID id, AiSuggestion.Type type, UUID refId, String action) {
    }

    public record Item(UUID id, AiSuggestion.Type type, UUID refId, String message) {
        static Item from(AiSuggestion s) {
            return new Item(s.getId(), s.getType(), s.getRefId(), s.getMessage());
        }
    }

    private final AiSuggestionRepository suggestions;
    private final AppointmentRepository appointments;
    private final AppointmentItemRepository appointmentItems;
    private final TaskRepository tasks;
    private final Clock clock;

    public AiSuggestionService(AiSuggestionRepository suggestions, AppointmentRepository appointments,
            AppointmentItemRepository appointmentItems, TaskRepository tasks, Clock clock) {
        this.suggestions = suggestions;
        this.appointments = appointments;
        this.appointmentItems = appointmentItems;
        this.tasks = tasks;
        this.clock = clock;
    }

    @Transactional
    public List<Item> pending(UUID userId) {
        OffsetDateTime now = OffsetDateTime.now(clock);
        OffsetDateTime startOfDay = LocalDate.now(clock).atStartOfDay(ZoneId.of(clock.getZone().getId())).toOffsetDateTime();
        long pending = suggestions.countByUserIdAndStatus(userId, AiSuggestion.Status.PENDING);

        if (pending < MAX_PENDING) {
            for (AiSuggestion candidate : candidates(userId, now)) {
                if (pending >= MAX_PENDING) {
                    break;
                }
                if (!suggestions.blocksCreation(userId, candidate.getDedupeKey(), startOfDay)) {
                    suggestions.save(candidate);
                    pending++;
                }
            }
        }
        return suggestions.findByUserIdAndStatusOrderByCreatedAtAsc(userId, AiSuggestion.Status.PENDING).stream()
                .limit(MAX_PENDING).map(Item::from).toList();
    }

    @Transactional
    public Accepted accept(UUID userId, UUID id) {
        AiSuggestion suggestion = findPending(userId, id);
        suggestion.resolve(AiSuggestion.Status.ACCEPTED, OffsetDateTime.now(clock));
        return new Accepted(suggestion.getId(), suggestion.getType(), suggestion.getRefId(), suggestion.getType().action());
    }

    @Transactional
    public void dismiss(UUID userId, UUID id) {
        findPending(userId, id).resolve(AiSuggestion.Status.DISMISSED, OffsetDateTime.now(clock));
    }

    private AiSuggestion findPending(UUID userId, UUID id) {
        AiSuggestion suggestion = suggestions.findByIdAndUserId(id, userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Sugestão não encontrada."));
        if (suggestion.getStatus() != AiSuggestion.Status.PENDING) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Esta sugestão já foi respondida.");
        }
        return suggestion;
    }

    private List<AiSuggestion> candidates(UUID userId, OffsetDateTime now) {
        List<AiSuggestion> result = new ArrayList<>();
        appointments.findFirstByUserIdAndScheduledAtGreaterThanEqualOrderByScheduledAtAsc(userId, now).ifPresent(next -> {
            Duration until = Duration.between(now, next.getScheduledAt());
            if (until.compareTo(Duration.ofHours(24)) <= 0) {
                long open = appointmentItems.countOpenByAppointmentId(next.getId());
                if (open > 0) {
                    result.add(new AiSuggestion(userId, AiSuggestion.Type.BRING_ITEMS, next.getId(),
                            "Faltam " + open + (open == 1 ? " item" : " itens") + " para levar à consulta (" + when(until) + ").",
                            "BRING:" + next.getId() + ":" + now.toLocalDate(), now));
                }
            }
            if (until.compareTo(Duration.ofHours(48)) <= 0 && isBlank(next)) {
                result.add(new AiSuggestion(userId, AiSuggestion.Type.AGENDA_REVIEW, next.getId(),
                        "Sua consulta é " + when(until) + ". Revisar a pauta?", "AGENDA:" + next.getId(), now));
            }
        });
        for (Task task : tasks.findPostponedWithoutSteps(userId, POSTPONED_LIMIT)) {
            result.add(new AiSuggestion(userId, AiSuggestion.Type.BREAK_TASK, task.getId(),
                    "A tarefa \"" + shorten(task.getTitle()) + "\" foi adiada " + task.getPostponedCount()
                            + " vezes. Quebrar em etapas?", "BREAK:" + task.getId(), now));
        }
        return result;
    }

    private static boolean isBlank(Appointment appointment) {
        return appointment.getAgendaText() == null || appointment.getAgendaText().isBlank();
    }

    private static String when(Duration until) {
        long hours = until.toHours();
        if (hours < 24) {
            return "nas próximas 24 horas";
        }
        long days = Math.round(hours / 24.0);
        return "em " + days + (days == 1 ? " dia" : " dias");
    }

    private static String shorten(String text) {
        return text.length() > 60 ? text.substring(0, 57) + "..." : text;
    }
}
