package com.czechpath.language;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** Adds languages the way an administrator would, then studies them as a learner. */
@SpringBootTest
@AutoConfigureMockMvc
class MultilingualIntegrationTest {
    private static final String TEXT = "{\"title\":\"T\",\"description\":\"D\",\"objective\":\"O\"}";

    @Autowired
    private MockMvc mvc;
    @Autowired
    private JdbcTemplate jdbc;

    private final RequestPostProcessor admin = user("boss@example.test").roles("ADMIN");
    private final String email = "polyglot-" + UUID.randomUUID() + "@example.test";
    private final RequestPostProcessor learner = user(email).roles("STUDENT");

    @BeforeEach
    void createLearner() {
        jdbc.update("""
                INSERT INTO users (email,password_hash,display_name,email_verified,enabled,created_at,updated_at)
                VALUES (?,'x','Polyglot',TRUE,TRUE,NOW(6),NOW(6))
                """, email);
        jdbc.update("INSERT INTO user_preferences (user_id) SELECT id FROM users WHERE email=?", email);
    }

    @AfterEach
    void removeEverythingAdded() {
        jdbc.update("DELETE FROM users WHERE email=?", email);
        jdbc.update("DELETE FROM courses WHERE slug LIKE 'mt-%'");
        jdbc.update("DELETE FROM languages WHERE code IN ('de','ar','zh')");
    }

    @Test
    void czechStaysAsItWasAndGainsAdvancedLevels() throws Exception {
        mvc.perform(get("/api/languages")).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].code").value("cs"))
                .andExpect(jsonPath("$[0].levels.length()").value(7));
        for (String level : List.of("A0", "A1", "A2", "B1", "B2")) {
            mvc.perform(get("/api/curriculum/courses"))
                    .andExpect(jsonPath("$[?(@.cefrCode=='" + level + "')]").exists());
        }
        for (String level : List.of("C1", "C2")) {
            long course = createCourse("cs", level, "mt-cs-" + level.toLowerCase());
            assertEquals("cs", jdbc.queryForObject("SELECT g.code FROM courses c JOIN languages g "
                    + "ON g.id=c.language_id WHERE c.id=?", String.class, course));
        }
        send(delete("/api/admin/languages/cs"), null).andExpect(status().isConflict());
        send(put("/api/admin/languages/cs"), language("cs", "Czech", "Latn", "LTR", "SPACES", false))
                .andExpect(status().isConflict());
    }

    @Test
    void anAdminAddsGermanAndALearnerKeepsSeparateProgress() throws Exception {
        addLanguage("de", "German", "Latn", "LTR", "SPACES");
        // Hidden until it has something to study.
        mvc.perform(get("/api/curriculum/courses").param("target", "de")).andExpect(status().isNotFound());
        send(put("/api/admin/languages/de"), language("de", "German", "Latn", "LTR", "SPACES", true))
                .andExpect(status().isConflict());

        long lesson = createLesson("de", "A1", "mt-de-a1");
        long exercise = addExercise(lesson, "TRANSLATION", "Guten Tag");
        publish("de", "German", "Latn", "LTR", "SPACES", lesson, "mt-de-a1");

        mvc.perform(get("/api/curriculum/courses").param("target", "de"))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].languageCode").value("de"));
        send(put("/api/languages/me"), "{\"code\":\"de\"}", learner)
                .andExpect(status().isOk()).andExpect(jsonPath("$.current").value("de"));
        mvc.perform(get("/api/curriculum/courses").with(learner))
                .andExpect(jsonPath("$[0].languageCode").value("de"));
        mvc.perform(get("/api/curriculum/lessons/mt-de-a1-lesson").with(learner))
                .andExpect(jsonPath("$.target.code").value("de"));

        submit(exercise, "guten tag!").andExpect(jsonPath("$.correct").value(true));
        send(post("/api/curriculum/lessons/mt-de-a1-lesson/complete"), "{}", learner).andExpect(status().isOk());

        mvc.perform(get("/api/gamification/progress").with(learner))
                .andExpect(jsonPath("$.totalXp").value(55))
                .andExpect(jsonPath("$.languageCode").value("de"))
                .andExpect(jsonPath("$.languages[?(@.code=='de')].xp").value(55))
                .andExpect(jsonPath("$.languages[?(@.code=='de')].currentStreak").value(1))
                .andExpect(jsonPath("$.cefrProgress[0].completed").value(1));
        mvc.perform(get("/api/gamification/progress").param("target", "cs").with(learner))
                .andExpect(jsonPath("$.cefrProgress[0].completed").value(0));
        mvc.perform(get("/api/curriculum/dashboard").param("target", "cs").with(learner))
                .andExpect(jsonPath("$.completedLessons").value(0));
        mvc.perform(get("/api/curriculum/dashboard").with(learner))
                .andExpect(jsonPath("$.completedLessons").value(1));

        send(put("/api/languages/me"), "{\"code\":\"cs\"}", learner)
                .andExpect(jsonPath("$.current").value("cs"))
                .andExpect(jsonPath("$.enrolled.length()").value(2));

        // Learner history protects the language from deletion.
        send(put("/api/admin/languages/de"), language("de", "German", "Latn", "LTR", "SPACES", false))
                .andExpect(status().isOk());
        send(delete("/api/admin/languages/de"), null).andExpect(status().isConflict());
    }

    @Test
    void rightToLeftAndUnspacedScriptsAreMarkedCorrectly() throws Exception {
        addLanguage("ar", "Arabic", "Arab", "RTL", "SPACES");
        long arabic = createLesson("ar", "A1", "mt-ar-a1");
        long greeting = addExercise(arabic, "TRANSLATION", "مرحبا");
        publish("ar", "Arabic", "Arab", "RTL", "SPACES", arabic, "mt-ar-a1");
        mvc.perform(get("/api/curriculum/lessons/mt-ar-a1-lesson").with(learner))
                .andExpect(jsonPath("$.target.direction").value("RTL"));
        submit(greeting, "مرحبا؟").andExpect(jsonPath("$.correct").value(true));

        addLanguage("zh", "Chinese", "Hans", "LTR", "CHARACTERS");
        long chinese = createLesson("zh", "A1", "mt-zh-a1");
        long hello = addExercise(chinese, "TRANSLATION", "你好");
        long sentence = addExercise(chinese, "SENTENCE_ORDERING", "我喜欢茶");
        publish("zh", "Chinese", "Hans", "LTR", "CHARACTERS", chinese, "mt-zh-a1");
        submit(hello, "你 好。").andExpect(jsonPath("$.correct").value(true));
        mvc.perform(get("/api/curriculum/lessons/mt-zh-a1-lesson").with(learner))
                .andExpect(jsonPath("$.exercises[1].options.length()").value(4));
        submit(sentence, "[\"我\",\"喜\",\"欢\",\"茶\"]").andExpect(jsonPath("$.correct").value(true));
    }

    @Test
    void anUnusedDraftLanguageCanBeDeleted() throws Exception {
        addLanguage("de", "German", "Latn", "LTR", "SPACES");
        createLesson("de", "A1", "mt-de-a1");
        send(delete("/api/admin/languages/de"), null).andExpect(status().isOk());
        assertEquals(0, jdbc.queryForObject(
                "SELECT COUNT(*) FROM lessons WHERE slug='mt-de-a1-lesson'", Integer.class));
    }

    private ResultActions send(MockHttpServletRequestBuilder request, String body) throws Exception {
        return send(request, body, admin);
    }

    private ResultActions send(MockHttpServletRequestBuilder request, String body, RequestPostProcessor who)
            throws Exception {
        if (body != null) {
            request.contentType(MediaType.APPLICATION_JSON).characterEncoding("UTF-8").content(body);
        }
        return mvc.perform(request.with(who).with(csrf()));
    }

    private static String language(String code, String name, String script, String direction,
                                   String separation, boolean published) {
        return ("{\"code\":\"%s\",\"name\":\"%s\",\"nativeName\":\"%s\",\"script\":\"%s\",\"direction\":\"%s\","
                + "\"speechLocale\":\"%s\",\"speechRate\":1.0,\"wordSeparation\":\"%s\","
                + "\"levels\":[\"A0\",\"A1\",\"A2\",\"B1\",\"B2\",\"C1\",\"C2\"],\"published\":%s}")
                .formatted(code, name, name, script, direction, code, separation, published);
    }

    private void addLanguage(String code, String name, String script, String direction, String separation)
            throws Exception {
        send(post("/api/admin/languages"), language(code, name, script, direction, separation, false))
                .andExpect(status().isOk());
    }

    private long createCourse(String code, String level, String slug) throws Exception {
        send(post("/api/admin/courses"), "{\"language\":\"" + code + "\",\"level\":\"" + level + "\",\"slug\":\""
                + slug + "\",\"en\":" + TEXT + ",\"hi\":" + TEXT + "}").andExpect(status().isOk());
        return jdbc.queryForObject("SELECT id FROM courses WHERE slug=?", Long.class, slug);
    }

    private long createLesson(String code, String level, String slug) throws Exception {
        long course = createCourse(code, level, slug);
        send(post("/api/admin/lessons"), "{\"courseId\":" + course + ",\"slug\":\"" + slug + "-lesson\",\"en\":"
                + TEXT + ",\"hi\":" + TEXT + "}").andExpect(status().isOk());
        return jdbc.queryForObject("SELECT id FROM lessons WHERE slug=?", Long.class, slug + "-lesson");
    }

    private long addExercise(long lesson, String type, String answer) throws Exception {
        send(post("/api/admin/lessons/" + lesson + "/exercises"), "{\"type\":\"" + type
                + "\",\"promptCzech\":\"\",\"answers\":[\"" + answer + "\"],\"choices\":[],"
                + "\"promptEn\":\"Answer\",\"promptHi\":\"उत्तर\"}").andExpect(status().isOk());
        return jdbc.queryForObject("SELECT MAX(id) FROM lesson_exercises WHERE lesson_id=?", Long.class, lesson);
    }

    /** Publishes the lesson as a free preview, then its course, then the language. */
    private void publish(String code, String name, String script, String direction, String separation,
                         long lesson, String courseSlug) throws Exception {
        send(put("/api/admin/lessons/" + lesson), "{\"published\":true,\"preview\":true,\"estimatedMinutes\":5,"
                + "\"en\":" + TEXT + ",\"hi\":" + TEXT + "}").andExpect(status().isOk());
        long course = jdbc.queryForObject("SELECT id FROM courses WHERE slug=?", Long.class, courseSlug);
        send(put("/api/admin/courses/" + course), "{\"published\":true,\"en\":" + TEXT + ",\"hi\":" + TEXT + "}")
                .andExpect(status().isOk());
        send(put("/api/admin/languages/" + code), language(code, name, script, direction, separation, true))
                .andExpect(status().isOk());
    }

    private ResultActions submit(long exercise, String answer) throws Exception {
        return send(post("/api/curriculum/exercises/" + exercise + "/submit"),
                "{\"answer\":\"" + answer.replace("\"", "\\\"") + "\",\"language\":\"en\"}", learner)
                .andExpect(status().isOk());
    }
}
