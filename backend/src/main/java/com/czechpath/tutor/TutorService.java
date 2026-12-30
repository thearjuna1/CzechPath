package com.czechpath.tutor;

import com.czechpath.auth.AppUserRepository;
import com.czechpath.tutor.TutorDtos.ChatRequest;
import com.czechpath.tutor.TutorDtos.ChatResponse;
import com.czechpath.tutor.TutorDtos.Conversation;
import com.czechpath.tutor.TutorDtos.Message;
import com.czechpath.tutor.TutorDtos.OllamaMessage;
import com.czechpath.tutor.TutorDtos.Usage;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import com.czechpath.language.LanguageService;
import com.czechpath.language.LearningLanguage;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

@Service
public class TutorService {
    private static final int HISTORY_LIMIT = 12;

    private final JdbcTemplate jdbc;
    private final AppUserRepository users;
    private final OllamaTutorClient tutorClient;
    private final TransactionTemplate transactions;
    private final LanguageService languages;

    private final int dailyLimit;
    private final int monthlyLimit;

    public TutorService(JdbcTemplate jdbc, AppUserRepository users, OllamaTutorClient tutorClient,
                        TransactionTemplate transactions, LanguageService languages,
                        @Value("${czechpath.tutor.daily-message-limit:30}") int dailyLimit,
                        @Value("${czechpath.tutor.monthly-message-limit:3000}") int monthlyLimit) {
        this.dailyLimit = dailyLimit;
        this.monthlyLimit = monthlyLimit;
        this.jdbc = jdbc;
        this.users = users;
        this.tutorClient = tutorClient;
        this.transactions = transactions;
        this.languages = languages;
    }

    private static final String CONVERSATION_SELECT = """
            SELECT t.id, t.title, t.teaching_language, t.updated_at, t.version, t.scenario, t.cefr_level,
                   g.code target_code
            FROM tutor_conversations t JOIN languages g ON g.id=t.language_id
            """;

    private static Conversation conversationRow(java.sql.ResultSet rs) throws java.sql.SQLException {
        return new Conversation(rs.getLong("id"), rs.getString("title"),
                rs.getString("teaching_language"), rs.getTimestamp("updated_at").toInstant(),
                rs.getLong("version"), rs.getString("scenario"), rs.getString("cefr_level"),
                rs.getString("target_code"));
    }

    public List<Conversation> conversations(Authentication authentication, String target) {
        long userId = userId(authentication);
        return jdbc.query(CONVERSATION_SELECT
                        + " WHERE t.user_id=? AND t.language_id=? ORDER BY t.updated_at DESC, t.id DESC LIMIT 50",
                (rs, row) -> conversationRow(rs), userId, languages.resolve(authentication, target).id());
    }

    public List<Message> messages(Authentication authentication, long conversationId) {
        long userId = userId(authentication);
        requireConversation(userId, conversationId);
        List<Message> result = jdbc.query("""
                SELECT m.id, m.role, m.content, m.created_at
                FROM tutor_messages m
                JOIN tutor_conversations c ON c.id=m.conversation_id
                WHERE c.id=? AND c.user_id=? ORDER BY m.id DESC LIMIT 200
                """, messageMapper(), conversationId, userId);
        Collections.reverse(result);
        return result;
    }

    public ChatResponse chat(Authentication authentication, ChatRequest request) {
        long userId = userId(authentication);
        String language = request.teachingLanguage() == null ? "en" : request.teachingLanguage();
        List<OllamaMessage> prompt = new ArrayList<>();

        Conversation current = null;
        List<Message> history = List.of();
        if (request.conversationId() != null) {
            current = requireConversation(userId, request.conversationId());
            history = messages(authentication, current.id());
            for (Message message : history.subList(Math.max(0, history.size() - HISTORY_LIMIT), history.size())) {
                prompt.add(new OllamaMessage(message.role(), message.content()));
            }
        }
        // A conversation stays in the language it started in.
        LearningLanguage learning = languages.resolve(authentication,
                current != null ? current.targetLanguage() : request.targetLanguage());
        String scenarioId = current != null ? current.scenario()
                : request.scenario() == null ? "free" : request.scenario();
        String level = current != null ? current.level()
                : request.level() == null ? suggestedLevel(userId, learning.id()) : request.level();
        TutorScenarios.Scenario scenario = TutorScenarios.require(scenarioId);
        if (scenario == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown scenario.");
        }
        if (!TutorScenarios.suits(scenario, level)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "This role-play starts at level " + scenario.minLevel() + ".");
        }
        prompt.add(0, new OllamaMessage("system",
                TutorScenarios.systemPrompt(language, scenario, level, learning.code(), learning.name())));
        prompt.add(new OllamaMessage("user", request.message().trim()));
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        reserveMessage(userId, today);
        String answer;
        try {
            answer = tutorClient.reply(prompt);
        } catch (RuntimeException exception) {
            // A failed reply does not use up the learner's allowance.
            jdbc.update("""
                    UPDATE tutor_usage SET message_count=GREATEST(message_count-1,0)
                    WHERE user_id=? AND usage_date=?
                    """, userId, Date.valueOf(today));
            throw exception;
        }
        if (answer.length() > 12000) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                    "The local AI tutor response exceeded the supported length.");
        }
        Instant now = Instant.now();

        Conversation previous = current;
        return transactions.execute(status -> {
            Conversation conversation = previous;
            if (conversation == null) {
                long id = insertConversation(userId, request.message().trim(), language, now);
                jdbc.update("UPDATE tutor_conversations SET language_id=? WHERE id=?", learning.id(), id);
                jdbc.update("UPDATE tutor_conversations SET scenario=?, cefr_level=? WHERE id=?",
                        scenarioId, level, id);
                conversation = new Conversation(id, title(request.message()), language, now, 0,
                        scenarioId, level, learning.code());
            } else {
                int updated = jdbc.update("""
                        UPDATE tutor_conversations SET updated_at=?, version=version+1
                        WHERE id=? AND user_id=? AND version=?
                        """, Timestamp.from(now), conversation.id(), userId, conversation.version());
                if (updated != 1) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT,
                            "This conversation changed. Reload it and try again.");
                }
                conversation = new Conversation(conversation.id(), conversation.title(),
                        conversation.teachingLanguage(), now, conversation.version() + 1,
                        scenarioId, level, learning.code());
            }
            Message userMessage = insertMessage(conversation.id(), "user", request.message().trim(), now);
            Message assistantMessage = insertMessage(conversation.id(), "assistant", answer, now);
            return new ChatResponse(conversation, userMessage, assistantMessage);
        });
    }

    public Usage usage(Authentication authentication, String target) {
        long userId = userId(authentication);
        Integer used = jdbc.queryForObject("""
                SELECT COALESCE(SUM(message_count),0) FROM tutor_usage
                WHERE user_id=? AND usage_date=?
                """, Integer.class, userId, Date.valueOf(LocalDate.now(ZoneOffset.UTC)));
        return new Usage(used == null ? 0 : used, dailyLimit,
                suggestedLevel(userId, languages.resolve(authentication, target).id()));
    }

    /** Counts the message before the model is called, so parallel requests cannot pass the limit. */
    private void reserveMessage(long userId, LocalDate today) {
        transactions.executeWithoutResult(status -> {
            jdbc.update("""
                    INSERT INTO tutor_usage (user_id,usage_date,message_count) VALUES (?,?,1)
                    ON DUPLICATE KEY UPDATE message_count=message_count+1
                    """, userId, Date.valueOf(today));
            Integer used = jdbc.queryForObject(
                    "SELECT message_count FROM tutor_usage WHERE user_id=? AND usage_date=?",
                    Integer.class, userId, Date.valueOf(today));
            Integer month = jdbc.queryForObject(
                    "SELECT COALESCE(SUM(message_count),0) FROM tutor_usage WHERE usage_date>=?",
                    Integer.class, Date.valueOf(today.withDayOfMonth(1)));
            if (used > dailyLimit) {
                throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
                        "You have used today's tutor messages. They reset at midnight UTC.");
            }
            if (month > monthlyLimit) {
                throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
                        "The tutor has reached its monthly limit. Please try again next month.");
            }
        });
    }

    /** The highest level in which the learner has completed a lesson. */
    private String suggestedLevel(long userId, long languageId) {
        return jdbc.query("""
                SELECT c.cefr_code FROM lesson_progress p
                JOIN lessons l ON l.id=p.lesson_id JOIN units u ON u.id=l.unit_id
                JOIN courses c ON c.id=u.course_id JOIN cefr_levels v ON v.code=c.cefr_code
                WHERE p.user_id=? AND c.language_id=? AND p.status='COMPLETED' ORDER BY v.sort_order DESC LIMIT 1
                """, rs -> rs.next() ? rs.getString(1) : "A0", userId, languageId);
    }

    public void deleteConversation(Authentication authentication, long conversationId) {
        int deleted = jdbc.update("DELETE FROM tutor_conversations WHERE id=? AND user_id=?",
                conversationId, userId(authentication));
        if (deleted == 0) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Conversation not found.");
        }
    }

    private long insertConversation(long userId, String firstMessage, String language, Instant now) {
        KeyHolder keys = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            PreparedStatement statement = connection.prepareStatement("""
                    INSERT INTO tutor_conversations (user_id, title, teaching_language, created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?)
                    """, Statement.RETURN_GENERATED_KEYS);
            statement.setLong(1, userId);
            statement.setString(2, title(firstMessage));
            statement.setString(3, language);
            statement.setTimestamp(4, Timestamp.from(now));
            statement.setTimestamp(5, Timestamp.from(now));
            return statement;
        }, keys);
        return Objects.requireNonNull(keys.getKey()).longValue();
    }

    private Message insertMessage(long conversationId, String role, String content, Instant now) {
        KeyHolder keys = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            PreparedStatement statement = connection.prepareStatement("""
                    INSERT INTO tutor_messages (conversation_id, role, content, created_at) VALUES (?, ?, ?, ?)
                    """, Statement.RETURN_GENERATED_KEYS);
            statement.setLong(1, conversationId);
            statement.setString(2, role);
            statement.setString(3, content);
            statement.setTimestamp(4, Timestamp.from(now));
            return statement;
        }, keys);
        long id = Objects.requireNonNull(keys.getKey()).longValue();
        return new Message(id, role, content, now);
    }

    private Conversation requireConversation(long userId, long conversationId) {
        List<Conversation> result = jdbc.query(CONVERSATION_SELECT + " WHERE t.id=? AND t.user_id=?",
                (rs, row) -> conversationRow(rs), conversationId, userId);
        if (result.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Conversation not found.");
        }
        return result.get(0);
    }

    private long userId(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()
                || "anonymousUser".equals(authentication.getName())) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required.");
        }
        return users.findByEmailIgnoreCase(authentication.getName())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED,
                        "Authentication required."))
                .getId();
    }

    private static String title(String message) {
        String singleLine = message.replaceAll("\\s+", " ").trim();
        return singleLine.length() <= 100 ? singleLine : singleLine.substring(0, 97) + "...";
    }

    private static RowMapper<Message> messageMapper() {
        return (rs, row) -> new Message(rs.getLong("id"), rs.getString("role"),
                rs.getString("content"), rs.getTimestamp("created_at").toInstant());
    }
}
