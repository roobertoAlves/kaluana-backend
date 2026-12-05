package br.edu.ifsp.kaluana.assistant;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
class AssistantConfig {

    @Bean
    PlanningAssistant planningAssistant(AssistantProperties properties) {
        if (!properties.enabled()) {
            return new DisabledPlanningAssistant();
        }
        return "anthropic".equalsIgnoreCase(properties.provider())
                ? new AnthropicPlanningAssistant(properties)
                : new OpenAiCompatiblePlanningAssistant(properties);
    }
}
