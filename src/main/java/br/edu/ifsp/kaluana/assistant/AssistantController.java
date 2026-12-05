package br.edu.ifsp.kaluana.assistant;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/assistant")
public class AssistantController {

    private final AssistantService assistantService;
    private final AiConsentService consentService;
    private final AiSuggestionService suggestionService;

    public AssistantController(AssistantService assistantService, AiConsentService consentService,
                               AiSuggestionService suggestionService) {
        this.assistantService = assistantService;
        this.consentService = consentService;
        this.suggestionService = suggestionService;
    }

    @GetMapping("/status")
    public AssistantStatusDTO status(@AuthenticationPrincipal UUID userId) {
        return assistantService.status(userId);
    }

    @PostMapping("/consent")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void giveConsent(@AuthenticationPrincipal UUID userId) {
        consentService.grant(userId);
    }

    @DeleteMapping("/consent")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void revokeConsent(@AuthenticationPrincipal UUID userId) {
        consentService.revoke(userId);
    }

    @PostMapping("/guide/{sessionId}/support")
    public AssistantService.SupportResponse guideSupport(@AuthenticationPrincipal UUID userId,
                                                         @PathVariable UUID sessionId,
                                                         @Valid @RequestBody SupportRequest request) {
        return assistantService.guideSupport(userId, request.question(), request.options(), request.text(), request.energyLevel());
    }

    @PostMapping("/tasks/{taskId}/checklist")
    public AssistantService.ChecklistResponse checklist(@AuthenticationPrincipal UUID userId, @PathVariable UUID taskId) {
        return assistantService.checklist(userId, taskId);
    }

    @PostMapping("/appointments/{id}/agenda")
    public AssistantService.AgendaResponse agenda(@AuthenticationPrincipal UUID userId, @PathVariable UUID id,
                                                  @RequestBody(required = false) AgendaRequest request) {
        return assistantService.agenda(userId, id, request != null && request.includeWeekFacts());
    }

    @GetMapping("/suggestions")
    public List<AiSuggestionService.Item> suggestions(@AuthenticationPrincipal UUID userId) {
        consentService.require(userId);
        return suggestionService.pending(userId);
    }

    @PostMapping("/suggestions/{id}/accept")
    public AiSuggestionService.Accepted accept(@AuthenticationPrincipal UUID userId, @PathVariable UUID id) {
        consentService.require(userId);
        return suggestionService.accept(userId, id);
    }

    @PostMapping("/suggestions/{id}/dismiss")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void dismiss(@AuthenticationPrincipal UUID userId, @PathVariable UUID id) {
        consentService.require(userId);
        suggestionService.dismiss(userId, id);
    }

    @PostMapping("/tasks/{taskId}/steps")
    public AssistantStepsDTO suggestSteps(@AuthenticationPrincipal UUID userId, @PathVariable UUID taskId) {
        return assistantService.suggestSteps(userId, taskId);
    }

    @PostMapping("/guide/rank")
    public RankResponse rankOptions(@AuthenticationPrincipal UUID userId, @Valid @RequestBody RankRequest request) {
        return new RankResponse(assistantService.rankOptions(userId, request.question(), request.options(), request.energyLevel()));
    }

    @PostMapping("/tasks/parse")
    public ParsedTaskDTO parseTask(@AuthenticationPrincipal UUID userId, @Valid @RequestBody ParseRequest request) {
        return assistantService.parseTask(userId, request.phrase(), request.today());
    }

    public record RankRequest(
            @NotBlank @Size(max = 300) String question,
            @NotNull @Size(min = 2, max = 3, message = "Cada etapa tem 2 ou 3 opções.") List<@NotBlank @Size(max = 120) String> options,
            @Min(1) @Max(5) Integer energyLevel) {
    }

    public record SupportRequest(
            @NotBlank @Size(max = 300) String question,
            @NotNull @Size(min = 2, max = 3, message = "Cada etapa tem 2 ou 3 opções.") List<@NotBlank @Size(max = 120) String> options,
            @Size(max = 300) String text,
            @Min(1) @Max(5) Integer energyLevel) {
    }

    public record AgendaRequest(boolean includeWeekFacts) {
    }

    public record RankResponse(List<Integer> order) {
    }

    public record ParseRequest(
            @NotBlank(message = "Escreva a frase da tarefa.") @Size(max = 400) String phrase,
            @NotNull LocalDate today) {
    }
}
