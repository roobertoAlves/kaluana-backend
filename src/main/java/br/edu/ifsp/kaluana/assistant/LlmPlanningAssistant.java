package br.edu.ifsp.kaluana.assistant;

import java.time.LocalDate;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/** Prompts e leitura das respostas, iguais para qualquer provedor; cada subclasse só sabe falar com o seu. */
abstract class LlmPlanningAssistant implements PlanningAssistant {

    /** Limites que valem para toda chamada (RNF6): a IA organiza, não trata. */
    static final String SAFETY = """
            Regras que valem sempre: você é um apoio de organização do dia a dia, não um profissional de saúde.
            Nunca faça diagnóstico, nunca comente sintomas, medicação ou tratamento e nunca dê conselho clínico.
            Se a pessoa falar em crise, risco para si ou para outros ou sofrimento intenso, não tente resolver:
            responda apenas que vale procurar agora o profissional de saúde ou um contato de confiança.
            Use frases curtas, em português do Brasil, sem pontuação exagerada e sem emojis.
            Use apenas o texto recebido; não invente fatos sobre a pessoa.
            """;

    private static final String GUIDE_SUPPORT_INSTRUCTIONS = """
            Você ajuda a pessoa dentro de uma etapa de um guia de organização pessoal.
            Responda em no máximo 3 frases curtas, acolhendo sem julgar e apontando qual das opções da etapa
            pode ajudar agora. Não crie opções novas e não reescreva as opções.
            Responda somente com JSON no formato {"mensagem": "...", "ordem": [índices]} usando os índices das opções recebidas.""";

    private static final String CHECKLIST_INSTRUCTIONS = """
            Você divide uma tarefa em microetapas concretas e curtas (de 3 a 7), cada uma começando por um verbo.
            Não comente a tarefa; apenas liste as etapas.
            Responda somente com JSON no formato {"etapas": ["...", "..."]}.""";

    private static final String AGENDA_INSTRUCTIONS = """
            Você resume, em tópicos curtos, o que uma pessoa quer levar e conversar na próxima consulta.
            Use somente os itens e os fatos recebidos, na ordem de importância percebida; não interprete nem conclua nada.
            Até 8 tópicos de no máximo 160 caracteres.
            Responda somente com JSON no formato {"pauta": ["...", "..."]}.""";

    private static final String ORDER_INSTRUCTIONS = """
            Você ajuda uma pessoa a decidir a ordem das tarefas do dia.
            Considere a duração e o nível de energia informado (1 = dia difícil, 5 = dia tranquilo):
            com energia baixa, prefira começar por tarefas curtas.
            Não dê conselhos de saúde, diagnósticos nem comentários; apenas ordene.
            Responda somente com JSON no formato {"ordem": [índices]} usando os índices recebidos.""";

    private static final String STEPS_INSTRUCTIONS = """
            Você divide uma tarefa em microetapas concretas e curtas (até 8), cada uma começando por um verbo.
            Não dê conselhos de saúde, diagnósticos nem comentários.
            Responda somente com JSON no formato {"etapas": ["...", "..."]}.""";

    private static final String RANK_INSTRUCTIONS = """
            Você ajuda a ordenar as opções fixas de uma etapa de um guia de organização pessoal.
            Considere o horário e o nível de energia informado (1 = dia difícil, 5 = dia tranquilo).
            Não crie opções novas, não reescreva as opções, não dê conselhos de saúde nem diagnósticos.
            Responda somente com JSON no formato {"ordem": [índices]} usando os índices recebidos.""";

    private static final String PARSE_INSTRUCTIONS = """
            Você transforma uma frase em português em uma tarefa.
            Extraia o título (curto, começando por verbo), a data (AAAA-MM-DD, só se a frase indicar),
            a duração em minutos (só se indicada), a prioridade (LOW, MEDIUM ou HIGH, só se indicada)
            e microetapas (só se a frase listar passos). Não invente informações.
            Responda somente com JSON no formato
            {"titulo": "...", "data": null, "minutos": null, "prioridade": null, "etapas": []}.""";

    /** Envia as instruções e o texto ao modelo e devolve o conteúdo da resposta. */
    protected abstract String complete(String instructions, String input);

    @Override
    public List<Integer> suggestOrder(List<TaskSummary> tasks, Integer energyLevel) {
        String taskList = IntStream.range(0, tasks.size())
                .mapToObj(i -> i + ": " + tasks.get(i).title() + " (" + tasks.get(i).minutes() + " min)")
                .collect(Collectors.joining("\n"));
        String energy = energyLevel != null ? energyLevel.toString() : "não informado";
        String content = complete(ORDER_INSTRUCTIONS, "Energia: " + energy + "\nTarefas:\n" + taskList);
        return AssistantResponseParser.parseOrder(content, tasks.size());
    }

    @Override
    public List<String> suggestSteps(String taskTitle) {
        return AssistantResponseParser.parseSteps(complete(STEPS_INSTRUCTIONS, "Tarefa: " + taskTitle));
    }

    @Override
    public List<Integer> rankOptions(String question, List<String> options, Integer energyLevel) {
        String optionList = IntStream.range(0, options.size())
                .mapToObj(i -> i + ": " + options.get(i))
                .collect(Collectors.joining("\n"));
        String energy = energyLevel != null ? energyLevel.toString() : "não informado";
        String content = complete(RANK_INSTRUCTIONS, "Energia: " + energy + "\nEtapa: " + question + "\nOpções:\n" + optionList);
        return AssistantResponseParser.parseRanking(content, options.size());
    }

    @Override
    public ParsedTaskDTO parseTask(String phrase, LocalDate today) {
        String content = complete(PARSE_INSTRUCTIONS, "Hoje: " + today + "\nFrase: " + phrase);
        return AssistantResponseParser.parseTask(content, today);
    }

    @Override
    public GuideSupport guideSupport(String question, List<String> options, String userText, Integer energyLevel) {
        String optionList = IntStream.range(0, options.size())
                .mapToObj(i -> i + ": " + options.get(i))
                .collect(Collectors.joining("\n"));
        String energy = energyLevel != null ? energyLevel.toString() : "não informado";
        String said = userText == null || userText.isBlank() ? "(a pessoa não escreveu nada)" : userText.trim();
        String content = complete(GUIDE_SUPPORT_INSTRUCTIONS,
                "Energia: " + energy + "\nEtapa: " + question + "\nOpções:\n" + optionList + "\nA pessoa disse: " + said);
        return AssistantResponseParser.parseGuideSupport(content, options.size());
    }

    @Override
    public List<String> checklist(String taskTitle) {
        return AssistantResponseParser.parseChecklist(complete(CHECKLIST_INSTRUCTIONS, "Tarefa: " + taskTitle));
    }

    @Override
    public List<String> agenda(List<String> items, List<String> facts) {
        String itemList = items.stream().map(i -> "- " + i).collect(Collectors.joining("\n"));
        String factList = facts.isEmpty() ? "(nenhum)" : facts.stream().map(f -> "- " + f).collect(Collectors.joining("\n"));
        return AssistantResponseParser.parseAgenda(
                complete(AGENDA_INSTRUCTIONS, "Itens anotados:\n" + itemList + "\nFatos da semana:\n" + factList));
    }

    protected static String instructionsWithSafety(String instructions) {
        return SAFETY + "\n" + instructions;
    }
}
