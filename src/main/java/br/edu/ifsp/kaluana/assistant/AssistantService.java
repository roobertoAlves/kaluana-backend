package br.edu.ifsp.kaluana.assistant;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import br.edu.ifsp.kaluana.assistant.PlanningAssistant.TaskSummary;
import br.edu.ifsp.kaluana.security.RedisRateLimiter;
import br.edu.ifsp.kaluana.appointment.AppointmentService;
import br.edu.ifsp.kaluana.checkin.CheckInRepository;
import br.edu.ifsp.kaluana.review.DayReviewRepository;
import br.edu.ifsp.kaluana.task.TaskRepository;
import br.edu.ifsp.kaluana.task.TaskService;
import br.edu.ifsp.kaluana.task.TaskStatus;


@Service
public class AssistantService {

    private static final Logger logger = LoggerFactory.getLogger(AssistantService.class);
    private static final Duration LIMIT_WINDOW = Duration.ofHours(1);

    private final PlanningAssistant assistant;
    private final AssistantProperties properties;
    private final RedisRateLimiter rateLimiter;
    private final TaskService taskService;
    private final AiConsentService consentService;
    private final AppointmentService appointmentService;
    private final CheckInRepository checkIns;
    private final TaskRepository tasks;
    private final DayReviewRepository reviews;
    private final Clock clock;

    public AssistantService(PlanningAssistant assistant, AssistantProperties properties,
                            RedisRateLimiter rateLimiter, TaskService taskService, AiConsentService consentService,
                            AppointmentService appointmentService, CheckInRepository checkIns, TaskRepository tasks,
                            DayReviewRepository reviews, Clock clock) {
        this.assistant = assistant;
        this.properties = properties;
        this.rateLimiter = rateLimiter;
        this.taskService = taskService;
        this.consentService = consentService;
        this.appointmentService = appointmentService;
        this.checkIns = checkIns;
        this.tasks = tasks;
        this.reviews = reviews;
        this.clock = clock;
    }

    public AssistantStatusDTO status(UUID userId) {
        return new AssistantStatusDTO(assistant.isEnabled(), assistant.modelName(), consentService.isActive(userId));
    }

    public Optional<List<Integer>> suggestOrder(UUID userId, List<TaskSummary> tasks, Integer energyLevel) {
        if (!assistant.isEnabled() || tasks.isEmpty() || !consentService.isActive(userId)) {
            return Optional.empty();
        }
        consumeQuota(userId);
        try {
            return Optional.of(assistant.suggestOrder(tasks, energyLevel));
        } catch (AssistantUnavailableException e) {
            logger.warn("Assistente indisponível ao ordenar tarefas: {}", e.getMessage());
            return Optional.empty();
        }
    }

    public AssistantStepsDTO suggestSteps(UUID userId, UUID taskId) {
        consentService.require(userId);
        if (!assistant.isEnabled()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "O assistente está desligado.");
        }
        String title = taskService.titleOf(userId, taskId);
        consumeQuota(userId);
        try {
            return new AssistantStepsDTO(assistant.suggestSteps(title));
        } catch (AssistantUnavailableException e) {
            logger.warn("Assistente indisponível ao sugerir etapas: {}", e.getMessage());
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "O assistente não respondeu agora. Tente de novo em instantes.");
        }
    }

    public List<Integer> rankOptions(UUID userId, String question, List<String> options, Integer energyLevel) {
        consentService.require(userId);
        List<Integer> defaultOrder = java.util.stream.IntStream.range(0, options.size()).boxed().toList();
        if (!assistant.isEnabled() || options.size() < 2) {
            return defaultOrder;
        }
        consumeQuota(userId);
        try {
            return assistant.rankOptions(question, options, energyLevel);
        } catch (AssistantUnavailableException e) {
            logger.warn("Assistente indisponível ao ordenar opções do guia: {}", e.getMessage());
            return defaultOrder;
        }
    }

    public ParsedTaskDTO parseTask(UUID userId, String phrase, LocalDate today) {
        consentService.require(userId);
        if (!assistant.isEnabled()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "O assistente está desligado.");
        }
        consumeQuota(userId);
        try {
            return assistant.parseTask(phrase, today);
        } catch (AssistantUnavailableException e) {
            logger.warn("Assistente indisponível ao interpretar frase: {}", e.getMessage());
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "O assistente não respondeu agora. A tarefa pode ser criada pelas regras.");
        }
    }

    public record SupportResponse(String message, List<Integer> order) {
    }

    public record ChecklistResponse(List<String> steps) {
    }

    public record AgendaResponse(List<String> topics, String text) {
    }

    /** Apoio dentro de uma etapa do guia: até 3 frases e a ordem das opções da própria etapa. O guia segue sem a IA. */
    public SupportResponse guideSupport(UUID userId, String question, List<String> options, String userText, Integer energyLevel) {
        requireReady(userId);
        consumeQuota(userId);
        try {
            PlanningAssistant.GuideSupport support = assistant.guideSupport(question, options, userText, energyLevel);
            return new SupportResponse(support.message(), support.order());
        } catch (AssistantUnavailableException e) {
            logger.warn("Assistente indisponível no apoio do guia: {}", e.getMessage());
            throw unavailable();
        }
    }

    /** De 3 a 7 microetapas sugeridas; nada é gravado até o usuário aceitar cada uma. */
    public ChecklistResponse checklist(UUID userId, UUID taskId) {
        requireReady(userId);
        String title = taskService.titleOf(userId, taskId);
        consumeQuota(userId);
        try {
            return new ChecklistResponse(assistant.checklist(title));
        } catch (AssistantUnavailableException e) {
            logger.warn("Assistente indisponível ao montar o checklist: {}", e.getMessage());
            throw unavailable();
        }
    }

    /** Pauta da consulta só com os itens do caderno e, se a pessoa pedir, contagens da semana. Editável antes de compartilhar. */
    public AgendaResponse agenda(UUID userId, UUID appointmentId, boolean includeWeekFacts) {
        requireReady(userId);
        List<String> items = appointmentService.get(userId, appointmentId).items().stream()
                .map(item -> item.text()).toList();
        if (items.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Anote ao menos um item para montar a pauta.");
        }
        List<String> facts = includeWeekFacts ? weekFacts(userId) : List.of();
        consumeQuota(userId);
        try {
            List<String> topics = assistant.agenda(items, facts);
            return new AgendaResponse(topics, topics.stream().map(t -> "- " + t).collect(java.util.stream.Collectors.joining("\n")));
        } catch (AssistantUnavailableException e) {
            logger.warn("Assistente indisponível ao montar a pauta: {}", e.getMessage());
            throw unavailable();
        }
    }

    private List<String> weekFacts(UUID userId) {
        LocalDate today = LocalDate.now(clock);
        LocalDate from = today.minusDays(6);
        OffsetDateTime start = from.atStartOfDay(clock.getZone()).toOffsetDateTime();
        OffsetDateTime end = today.plusDays(1).atStartOfDay(clock.getZone()).toOffsetDateTime();
        return List.of(
                "Check-ins feitos nos últimos 7 dias: " + checkIns.countByUserIdAndDayBetween(userId, from, today),
                "Tarefas concluídas nos últimos 7 dias: "
                        + tasks.countByUserIdAndStatusAndCompletedAtGreaterThanEqualAndCompletedAtLessThan(userId, TaskStatus.DONE, start, end),
                "Tarefas adiadas para o dia seguinte nos últimos 7 dias: " + reviews.sumMovedTomorrow(userId, from, today));
    }

    private void requireReady(UUID userId) {
        consentService.require(userId);
        if (!assistant.isEnabled()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "O assistente está desligado.");
        }
    }

    private static ResponseStatusException unavailable() {
        return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                "O assistente não respondeu agora. O app segue funcionando sem a IA.");
    }

    private void consumeQuota(UUID userId) {
        if (!rateLimiter.tryConsume("assistant:" + userId, properties.maxRequestsPerHour(), LIMIT_WINDOW)) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
                    "Você usou o assistente muitas vezes nesta hora. O plano pelas regras continua disponível.");
        }
    }
}
