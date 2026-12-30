package com.czechpath.curriculum;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.TestingAuthenticationToken;

/** Submits the stored answer to every exercise, in both languages, through the real grader. */
@SpringBootTest
class CurriculumAnswerKeyTest {
    @Autowired
    private CurriculumService service;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private ObjectMapper json;

    @Test
    void everyExerciseAcceptsItsAnswerAndNeverShipsTheSolutionOrder() throws Exception {
        String email = "answer-key-" + UUID.randomUUID() + "@example.test";
        jdbc.update("""
                INSERT INTO users (email,password_hash,display_name,email_verified,enabled,created_at,updated_at)
                VALUES (?,'x','Answer Key',TRUE,TRUE,NOW(6),NOW(6))
                """, email);
        jdbc.update("INSERT INTO user_preferences (user_id) SELECT id FROM users WHERE email=?", email);
        // Unpublished drafts are graded too, so they are correct before anyone publishes them.
        List<Long> draftLessons = jdbc.queryForList("SELECT id FROM lessons WHERE published=FALSE", Long.class);
        List<Long> draftCourses = jdbc.queryForList("SELECT id FROM courses WHERE published=FALSE", Long.class);
        try {
            draftLessons.forEach(id -> jdbc.update("UPDATE lessons SET published=TRUE WHERE id=?", id));
            draftCourses.forEach(id -> jdbc.update("UPDATE courses SET published=TRUE WHERE id=?", id));
            var admin = new TestingAuthenticationToken(email, "x", "ROLE_ADMIN");
            List<String> failures = new ArrayList<>();
            for (String language : List.of("en", "hi")) {
                for (String slug : jdbc.queryForList("SELECT slug FROM lessons WHERE published=TRUE", String.class)) {
                    for (ExerciseDto exercise : service.lesson(slug, language, admin).exercises()) {
                        String answer = answerFor(exercise, language);
                        var result = service.submitExercise(exercise.id(), answer, language, admin);
                        if (!result.correct()) {
                            failures.add(language + " " + slug + " " + exercise.exerciseType() + " " + answer);
                        }
                        if (exercise.exerciseType().startsWith("SENTENCE_")) {
                            assertNotEquals(result.correctAnswer(), String.join(" ", exercise.options()));
                        }
                    }
                }
            }
            assertEquals(List.of(), failures);
        } finally {
            draftLessons.forEach(id -> jdbc.update("UPDATE lessons SET published=FALSE WHERE id=?", id));
            draftCourses.forEach(id -> jdbc.update("UPDATE courses SET published=FALSE WHERE id=?", id));
            jdbc.update("DELETE FROM users WHERE email=?", email);
        }
    }

    private String answerFor(ExerciseDto exercise, String language) throws Exception {
        Map<String, Object> row = jdbc.queryForMap("""
                SELECT e.answer_czech,
                       COALESCE(t.expected_answers_json,e.expected_answers_json) expected,
                       t.options_json localized, e.config_json
                FROM lesson_exercises e JOIN lesson_exercise_translations t
                  ON t.exercise_id=e.id AND t.language_code=?
                WHERE e.id=?
                """, language, exercise.id());
        if (exercise.exerciseType().equals("WORD_MATCHING")) {
            Object localized = row.get("localized");
            return localized != null ? localized.toString()
                    : json.readTree(row.get("config_json").toString()).get("pairs").toString();
        }
        String answer = row.get("expected") == null ? (String) row.get("answer_czech")
                : json.readTree(row.get("expected").toString()).get(0).asText();
        return exercise.exerciseType().startsWith("SENTENCE_")
                ? json.writeValueAsString(answer.split(" ")) : answer;
    }
}
