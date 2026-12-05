package br.edu.ifsp.kaluana.assistant;

import java.time.LocalDate;
import java.util.List;

public interface PlanningAssistant {

    record TaskSummary(String title, int minutes) {
    }

    /** Resposta do apoio dentro de uma etapa do guia: texto curto e a ordem sugerida das opções da própria etapa. */
    record GuideSupport(String message, List<Integer> order) {
    }

    boolean isEnabled();

    String modelName();

    List<Integer> suggestOrder(List<TaskSummary> tasks, Integer energyLevel);

    List<String> suggestSteps(String taskTitle);

    List<Integer> rankOptions(String question, List<String> options, Integer energyLevel);

    ParsedTaskDTO parseTask(String phrase, LocalDate today);

    GuideSupport guideSupport(String question, List<String> options, String userText, Integer energyLevel);

    /** De 3 a 7 microetapas sugeridas; nada é gravado até o usuário aceitar. */
    List<String> checklist(String taskTitle);

    /** Tópicos da pauta da consulta a partir dos itens anotados e dos fatos que o usuário autorizou. */
    List<String> agenda(List<String> items, List<String> facts);
}
