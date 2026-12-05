package br.edu.ifsp.kaluana.assistant;

import java.net.http.HttpClient;
import java.time.LocalDate;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;


class OpenAiCompatiblePlanningAssistant extends LlmPlanningAssistant {

    private static final int MAX_TOKENS = 600;

    private final RestClient client;
    private final String model;
    private final String reasoningEffort;

    OpenAiCompatiblePlanningAssistant(AssistantProperties properties) {
        HttpClient httpClient = HttpClient.newBuilder().connectTimeout(properties.timeout()).build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(properties.timeout());

        RestClient.Builder builder = RestClient.builder()
                .baseUrl(properties.baseUrl())
                .requestFactory(requestFactory)
                .defaultHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE);
        if (!properties.apiKey().isBlank()) {
            builder.defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + properties.apiKey());
        }
        this.client = builder.build();
        this.model = properties.model();
        this.reasoningEffort = properties.reasoningEffort().isBlank() ? null : properties.reasoningEffort();
    }

    @Override
    public boolean isEnabled() {
        return true;
    }

    @Override
    public String modelName() {
        return model;
    }

    @Override
    protected String complete(String instructions, String input) {
        ChatRequest request = new ChatRequest(model, List.of(
                new Message("system", instructionsWithSafety(instructions)),
                new Message("user", input)), 0.2, MAX_TOKENS, reasoningEffort);
        try {
            ChatResponse response = client.post().uri("/chat/completions").body(request).retrieve().body(ChatResponse.class);
            if (response == null || response.choices() == null || response.choices().isEmpty()) {
                throw new AssistantUnavailableException("Resposta vazia do serviço de IA.");
            }
            return response.choices().get(0).message().content();
        } catch (RestClientException e) {
            throw new AssistantUnavailableException("Serviço de IA indisponível.", e);
        }
    }

    record Message(String role, String content) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    record ChatRequest(String model, List<Message> messages, double temperature,
                       @JsonProperty("max_tokens") int maxTokens,
                       @JsonProperty("reasoning_effort") String reasoningEffort) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record ChatResponse(List<Choice> choices) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Choice(Message message) {
    }
}
