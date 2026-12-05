package br.edu.ifsp.kaluana.assistant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.sun.net.httpserver.HttpServer;

/** Contrato com a Messages API usando um servidor local no lugar da Anthropic (nenhuma chamada real, nenhum custo). */
class AnthropicPlanningAssistantTest {

    private HttpServer server;
    private final AtomicReference<String> body = new AtomicReference<>();
    private final AtomicReference<String> apiKey = new AtomicReference<>();
    private final AtomicReference<String> version = new AtomicReference<>();
    private final AtomicReference<String> path = new AtomicReference<>();
    private volatile String reply = "{\"etapas\": [\"Abrir o arquivo\", \"Ler o enunciado\", \"Resolver o primeiro item\"]}";
    private volatile long delayMillis = 0;

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            body.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            apiKey.set(exchange.getRequestHeaders().getFirst("x-api-key"));
            version.set(exchange.getRequestHeaders().getFirst("anthropic-version"));
            path.set(exchange.getRequestURI().getPath());
            try {
                Thread.sleep(delayMillis);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
            String json = "{\"content\":[{\"type\":\"text\",\"text\":" + quote(reply) + "}]}";
            byte[] out = json.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, out.length);
            exchange.getResponseBody().write(out);
            exchange.close();
        });
        server.start();
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    private static String quote(String text) {
        return "\"" + text.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }

    private AnthropicPlanningAssistant assistant(Duration timeout) {
        return new AnthropicPlanningAssistant(new AssistantProperties(true, "http://unused", "llama3.2:3b", "chave-de-teste",
                timeout, 20, "none", "anthropic", "http://127.0.0.1:" + server.getAddress().getPort()));
    }

    @Test
    void chamaAMessagesApiComChaveVersaoEModeloHaiku() {
        List<String> steps = assistant(Duration.ofSeconds(5)).checklist("Entregar o trabalho");

        assertThat(steps).hasSize(3);
        assertThat(path.get()).isEqualTo("/v1/messages");
        assertThat(apiKey.get()).isEqualTo("chave-de-teste");
        assertThat(version.get()).isEqualTo("2023-06-01");
        assertThat(body.get()).contains("\"model\":\"claude-haiku-5-5\"").contains("\"max_tokens\":600");
        assertThat(body.get()).contains("Tarefa: Entregar o trabalho");
    }

    @Test
    void oPromptDeSistemaProibeDiagnosticoEOrientaCriseParaOProfissional() {
        assistant(Duration.ofSeconds(5)).checklist("Qualquer tarefa");

        String system = body.get();
        assertThat(system).contains("Nunca faça diagnóstico");
        assertThat(system).contains("profissional de saúde ou um contato de confiança");
        assertThat(system).contains("não um profissional de saúde");
    }

    @Test
    void apoioDoGuiaTemNoMaximoTresFrasesEIndicesDasOpcoesDaEtapa() {
        reply = "{\"mensagem\": \"Respire. Escolha o mais leve. Você consegue. Esta frase não deve aparecer.\", \"ordem\": [1, 0, 7]}";

        PlanningAssistant.GuideSupport support = assistant(Duration.ofSeconds(5))
                .guideSupport("O que fazer agora?", List.of("Pausar", "Respirar"), "estou travado", 2);

        assertThat(support.message()).isEqualTo("Respire. Escolha o mais leve. Você consegue.");
        assertThat(support.order()).containsExactly(1, 0);
        assertThat(body.get()).contains("0: Pausar").contains("1: Respirar").contains("estou travado");
    }

    @Test
    void naoEnviaNomeEmailNemIdentificadores() {
        reply = "{\"pauta\": [\"Levar os exames\", \"Perguntar sobre o sono\"]}";

        assistant(Duration.ofSeconds(5)).agenda(List.of("Levar os exames", "Perguntar sobre o sono"),
                List.of("Check-ins feitos nos últimos 7 dias: 4"));

        assertThat(body.get()).doesNotContainPattern("[\\w.]+@[\\w.]+");
        assertThat(body.get()).doesNotContainPattern("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");
        assertThat(body.get()).contains("Levar os exames").contains("Check-ins feitos nos últimos 7 dias: 4");
    }

    @Test
    void timeoutViraErroTratado() {
        delayMillis = 1500;

        assertThatThrownBy(() -> assistant(Duration.ofMillis(300)).checklist("Qualquer"))
                .isInstanceOf(AssistantUnavailableException.class);
    }

    @Test
    void respostaComPoucasEtapasNaoServeParaChecklist() {
        reply = "{\"etapas\": [\"Só uma\"]}";

        assertThatThrownBy(() -> assistant(Duration.ofSeconds(5)).checklist("Qualquer"))
                .isInstanceOf(AssistantUnavailableException.class);
    }

    @Test
    void checklistTemNoMaximoSeteEtapas() {
        reply = "{\"etapas\": [\"a\",\"b\",\"c\",\"d\",\"e\",\"f\",\"g\",\"h\"]}";

        assertThat(assistant(Duration.ofSeconds(5)).checklist("Qualquer")).hasSize(7);
    }

    @Test
    void modeloDoOllamaNaoVazaParaAAnthropic() {
        assertThat(assistant(Duration.ofSeconds(5)).modelName()).isEqualTo("claude-haiku-5-5");
    }
}
