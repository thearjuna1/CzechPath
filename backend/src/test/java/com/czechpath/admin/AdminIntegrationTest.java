package com.czechpath.admin;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class AdminIntegrationTest {
    @Autowired
    private MockMvc mvc;
    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void onlyAdminsReachTheDashboard() throws Exception {
        mvc.perform(get("/api/admin/overview")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/admin/overview").with(user("learner@example.test").roles("STUDENT")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/overview").with(user("boss@example.test").roles("ADMIN")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.stats.publishedLessons").value(15));
    }

    @Test
    void catalogueAndStatisticsLoadAndAudioMustReallyBeAudio() throws Exception {
        var admin = user("boss@example.test").roles("ADMIN");
        mvc.perform(get("/api/admin/catalogue").with(admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.levels.length()").value(5));
        mvc.perform(get("/api/admin/analytics").with(admin)).andExpect(status().isOk());
        long word = jdbc.queryForObject("SELECT MIN(id) FROM vocabulary", Long.class);
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .multipart("/api/admin/vocabulary/" + word + "/audio")
                        .file("file", "<html>not audio</html>".getBytes()).with(admin).with(csrf()))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/curriculum/audio/" + word)).andExpect(status().isNotFound());
    }

    @Test
    void draftLessonsCannotBePublishedEmpty() throws Exception {
        var admin = user("boss@example.test").roles("ADMIN");
        long course = jdbc.queryForObject("SELECT id FROM courses ORDER BY sort_order LIMIT 1", Long.class);
        String text = "{\"title\":\"Draft\",\"objective\":\"Draft objective\"}";
        try {
            mvc.perform(post("/api/admin/lessons").with(admin).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                            .content("{\"courseId\":" + course + ",\"slug\":\"admin-test-draft\",\"en\":" + text
                                    + ",\"hi\":" + text + "}"))
                    .andExpect(status().isOk());
            long id = jdbc.queryForObject("SELECT id FROM lessons WHERE slug='admin-test-draft'", Long.class);
            String publish = "{\"published\":true,\"preview\":false,\"estimatedMinutes\":5,\"en\":" + text
                    + ",\"hi\":" + text + "}";
            mvc.perform(put("/api/admin/lessons/" + id).with(admin).with(csrf())
                    .contentType(MediaType.APPLICATION_JSON).content(publish)).andExpect(status().isBadRequest());
            mvc.perform(post("/api/admin/lessons/" + id + "/exercises").with(admin).with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"type":"TRANSLATION","promptCzech":"","answers":["Ahoj"],"choices":[],
                                     "promptEn":"Say hi","promptHi":"नमस्ते कहें"}
                                    """))
                    .andExpect(status().isOk());
            mvc.perform(put("/api/admin/lessons/" + id).with(admin).with(csrf())
                    .contentType(MediaType.APPLICATION_JSON).content(publish)).andExpect(status().isOk());
            mvc.perform(get("/api/admin/lessons/" + id).with(admin))
                    .andExpect(jsonPath("$.exercises[0].answers[0]").value("Ahoj"));

            // A language-specific answer is stored and shown back, so editing it has an effect.
            long exercise = jdbc.queryForObject("SELECT id FROM lesson_exercises WHERE lesson_id=?", Long.class, id);
            mvc.perform(put("/api/admin/lessons/" + id + "/exercises/" + exercise).with(admin).with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"type":"TRANSLATION","promptCzech":"","answers":["Ahoj"],"choices":[],
                                     "promptEn":"Say hi","promptHi":"नमस्ते कहें","answersHi":["Čau"]}
                                    """))
                    .andExpect(status().isOk());
            mvc.perform(get("/api/admin/lessons/" + id).with(admin))
                    .andExpect(jsonPath("$.exercises[0].answersHi[0]").value("Čau"));
        } finally {
            jdbc.update("DELETE FROM lessons WHERE slug='admin-test-draft'");
        }
    }
}
