package com.czechpath.tutor;

import com.czechpath.tutor.TutorDtos.Message;
import com.czechpath.tutor.TutorDtos.OllamaMessage;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/**
 * Turns one learner message into a tutor reply: first proofread it, then answer the corrected version.
 * The model fills in fields; the server writes the reply, so the correction always comes first.
 */
@Component
public class TutorEngine {
    record Turn(String teachingLanguage, TutorScenarios.Scenario scenario, String level, String targetCode,
                String targetName, List<OllamaMessage> history, String message) {
    }

    private static final String CORRECTION_EN = "Correction:";
    private static final String CORRECTION_HI = "सुधार:";

    private final OllamaTutorClient client;
    private final ObjectMapper json = new ObjectMapper();

    public boolean available() {
        return client.configured();
    }

    public TutorEngine(OllamaTutorClient client) {
        this.client = client;
    }

    String answer(Turn turn) {
        boolean hindi = "hi".equals(turn.teachingLanguage());
        String tag = TutorScenarios.lineTag(turn.targetCode());

        // Small models are poor at telling questions apart, so the server decides. A question asked in
        // English or Hindi is not {target} practice and is never proofread.
        boolean question = asksAboutLanguage(turn.message());
        JsonNode check = question && askedInExplanationLanguage(turn.message()) ? json.createObjectNode() : ask(List.of(
                        new OllamaMessage("system", TutorScenarios.checkPrompt(
                                turn.teachingLanguage(), turn.targetCode(), turn.targetName())),
                        new OllamaMessage("user", turn.message())),
                checkShape(), 300, 0.0,
                node -> node.hasNonNull("has_error") && (!node.path("has_error").asBoolean()
                        || (!hindi || devanagari(text(node, "explanation")))
                        && inScript(turn.targetCode(), text(node, "corrected"))));
        String corrected = text(check, "corrected");
        // A "correction" that changes only punctuation or capitals is not a mistake.
        boolean wrong = check.path("has_error").asBoolean() && !corrected.isEmpty()
                && !plain(corrected).equals(plain(turn.message()));

        List<OllamaMessage> messages = new ArrayList<>();
        messages.add(new OllamaMessage("system", TutorScenarios.replyPrompt(turn.teachingLanguage(),
                turn.scenario(), turn.level(), turn.targetCode(), turn.targetName(), question)));
        messages.addAll(turn.history());
        messages.add(new OllamaMessage("user", wrong ? corrected : turn.message()));
        int limit = TutorScenarios.maxWords(turn.level());
        JsonNode reply = ask(messages, replyShape(question), 700, 0.3,
                node -> !text(node, "line").isEmpty() && !text(node, "translation").isEmpty()
                        && withinLevel(text(node, "line"), limit)
                        && inScript(turn.targetCode(), text(node, "line"))
                        && (!hindi || devanagari(text(node, "translation")))
                        && (!question || (!text(node, "answer").isEmpty() && node.path("examples").size() >= 2
                        && (!hindi || devanagari(text(node, "answer"))))));

        StringBuilder out = new StringBuilder();
        if (wrong) {
            out.append(hindi ? CORRECTION_HI : CORRECTION_EN).append('\n')
                    .append(tag).append(' ').append(corrected).append('\n')
                    .append(text(check, "explanation")).append("\n\n");
        }
        if (question) {
            out.append(text(reply, "answer")).append('\n');
            for (JsonNode example : reply.path("examples")) {
                out.append("• ").append(text(example, "sentence")).append(" — ")
                        .append(text(example, "meaning")).append('\n');
            }
            out.append('\n');
        }
        return out.append(tag).append(' ').append(text(reply, "line")).append('\n')
                .append(text(reply, "translation")).toString();
    }

    /** Earlier turns as the model should see them: corrected sentences only, and only the spoken lines. */
    static List<OllamaMessage> history(List<Message> stored) {
        List<OllamaMessage> result = new ArrayList<>();
        for (Message message : stored) {
            if (!"assistant".equals(message.role())) {
                result.add(new OllamaMessage(message.role(), message.content()));
                continue;
            }
            String[] lines = message.content().split("\n");
            boolean correction = lines.length > 1
                    && (lines[0].equals(CORRECTION_EN) || lines[0].equals(CORRECTION_HI));
            if (correction && !result.isEmpty()) {
                result.set(result.size() - 1,
                        new OllamaMessage("user", lines[1].replaceFirst("^[A-Z-]+: ", "")));
            }
            String spoken = "";
            for (String line : lines) {
                if (line.matches("^[A-Z-]+: .*")) {
                    spoken = line.replaceFirst("^[A-Z-]+: ", "");
                }
            }
            result.add(new OllamaMessage("assistant", spoken.isEmpty() ? message.content() : spoken));
        }
        return result;
    }

    /** Asks up to three times for a whole answer that passes the check; never returns a partial one. */
    private JsonNode ask(List<OllamaMessage> messages, Object shape, int maxTokens, double temperature,
                         Predicate<JsonNode> acceptable) {
        for (int attempt = 0; attempt < 3; attempt++) {
            String raw = client.reply(messages, shape, maxTokens * (attempt + 1), temperature + 0.2 * attempt);
            if (raw == null) {
                continue;
            }
            try {
                JsonNode node = json.readTree(raw);
                if (acceptable.test(node)) {
                    return node;
                }
            } catch (JsonProcessingException exception) {
                // Not the shape we asked for: ask again.
            }
        }
        throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                "The tutor could not give a good answer this time. Please send your message again.");
    }

    private static String text(JsonNode node, String field) {
        return node.path(field).asText("").replaceAll("\\s+", " ").trim();
    }

    static boolean withinLevel(String line, int maxWords) {
        if (maxWords == 0) {
            return true;
        }
        for (String sentence : line.split("[.!?…]+")) {
            if (!sentence.isBlank() && sentence.trim().split("\\s+").length > maxWords) {
                return false;
            }
        }
        return true;
    }

    private static final java.util.regex.Pattern ENGLISH_QUESTION = java.util.regex.Pattern.compile(
            "(?i)\\b(what|how|when|why|which|difference|mean|means|explain|can you|could you)\\b");
    private static final java.util.regex.Pattern CZECH_QUESTION = java.util.regex.Pattern.compile(
            "(?iu)(co znamená|jaký je rozdíl|jak se řekne|jak se říká|kdy se používá)");

    static boolean asksAboutLanguage(String message) {
        return askedInExplanationLanguage(message) || CZECH_QUESTION.matcher(message).find();
    }

    private static boolean askedInExplanationLanguage(String message) {
        return devanagari(message) || ENGLISH_QUESTION.matcher(message).find();
    }

    /** Czech is written in Latin letters; small models sometimes slip in look-alike Cyrillic ones. */
    private static boolean inScript(String targetCode, String value) {
        return !"cs".equals(targetCode) || value.codePoints().filter(Character::isLetter)
                .allMatch(c -> Character.UnicodeScript.of(c) == Character.UnicodeScript.LATIN);
    }

    private static boolean devanagari(String value) {
        return value.codePoints().anyMatch(c -> Character.UnicodeScript.of(c) == Character.UnicodeScript.DEVANAGARI);
    }

    private static String plain(String value) {
        return value.toLowerCase(java.util.Locale.ROOT).replaceAll("[\\p{P}\\s]+", " ").trim();
    }

    private static Map<String, Object> object(Map<String, Object> properties) {
        return Map.of("type", "object", "properties", properties,
                "required", List.copyOf(properties.keySet()));
    }

    private static Object checkShape() {
        Map<String, Object> properties = new java.util.LinkedHashMap<>();
        properties.put("has_error", Map.of("type", "boolean"));
        properties.put("corrected", Map.of("type", "string"));
        properties.put("explanation", Map.of("type", "string"));
        return object(properties);
    }

    private static Object replyShape(boolean question) {
        Map<String, Object> properties = new java.util.LinkedHashMap<>();
        if (question) {
            Map<String, Object> example = new java.util.LinkedHashMap<>();
            example.put("sentence", Map.of("type", "string"));
            example.put("meaning", Map.of("type", "string"));
            properties.put("answer", Map.of("type", "string"));
            properties.put("examples", Map.of("type", "array", "items", object(example), "minItems", 2));
        }
        properties.put("line", Map.of("type", "string"));
        properties.put("translation", Map.of("type", "string"));
        return object(properties);
    }
}
