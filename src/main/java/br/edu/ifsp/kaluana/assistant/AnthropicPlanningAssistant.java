package br.edu.ifsp.kaluana.assistant;

import java.net.http.HttpClient;
import java.util.List;

import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Claude Haiku 5.5 pela Messages API da Anthropic, com o RestClient do Spring (sem SDK).
 * A chave vem só de ASSISTANT_API_KEY. O texto enviado traz apenas o necessário: sem nome, e-mail nem identificadores.
 */
class AnthropicPlanningAssistant extends LlmPlanningAssistant {

    static final String DEFAULT_MODEL = "claude-haiku-5-5";
    static final String API_VERSION = "2023-06-01";
    private static final int MAX_TOKENS = 600;

    private final RestClient client;
    private final String model;

    AnthropicPlanningAssistant(AssistantProperties properties) {
        HttpClient httpClient = HttpClient.newBuilder().connectTimeout(properties.timeout()).build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(properties.timeout());

        this.client = RestClient.builder()
                .baseUrl(properties.anthropicBaseUrl())
                .requestFactory(requestFactory)
                .defaultHeader("x-api-key", properties.apiKey())
                .defaultHeader("anthropic-version", API_VERSION)
                .defaultHeader("content-type", MediaType.APPLICATION_JSON_VALUE)
                .build();
        this.model = properties.model() != null && properties.model().startsWith("claude") ? properties.model() : DEFAULT_MODEL;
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
        MessagesRequest request = new MessagesRequest(model, MAX_TOKENS, 0.2, instructionsWithSafety(instructions),
                List.of(new Message("user", input)));
        try {
            MessagesResponse response = client.post().uri("/v1/messages").body(request).retrieve().body(MessagesResponse.class);
            if (response == null || response.content() == null) {
                throw new AssistantUnavailableException("Resposta vazia do serviço de IA.");
            }
            return response.content().stream()
                    .filter(block -> "text".equals(block.type()) && block.text() != null)
                    .map(ContentBlock::text)
                    .findFirst()
                    .orElseThrow(() -> new AssistantUnavailableException("Resposta sem texto do serviço de IA."));
        } catch (RestClientException e) {
            throw new AssistantUnavailableException("Serviço de IA indisponível.", e);
        }
    }

    record Message(String role, String content) {
    }

    record MessagesRequest(String model, @JsonProperty("max_tokens") int maxTokens, double temperature, String system,
                           List<Message> messages) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record MessagesResponse(List<ContentBlock> content) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record ContentBlock(String type, String text) {
    }
}
