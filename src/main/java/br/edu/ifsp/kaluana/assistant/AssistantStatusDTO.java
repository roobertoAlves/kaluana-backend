package br.edu.ifsp.kaluana.assistant;

/** consented: a pessoa aceitou o termo da IA (desligada por padrão). */
public record AssistantStatusDTO(boolean enabled, String model, boolean consented) {
}
