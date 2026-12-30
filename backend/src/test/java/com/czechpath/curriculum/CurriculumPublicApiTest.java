package com.czechpath.curriculum;

import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(CurriculumController.class)
@AutoConfigureMockMvc(addFilters = false)
class CurriculumPublicApiTest {
    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private CurriculumService service;

    @Test
    void returnsEnglishCourseCatalogue() throws Exception {
        given(service.courses("en", null, null)).willReturn(List.of(
                new CourseSummary(1, "a0-first-steps", "A0", 0,
                        "A0 - First Steps", "Learn introductory Czech.", "cs")));

        mockMvc.perform(get("/api/curriculum/courses").param("language", "en"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].slug").value("a0-first-steps"))
                .andExpect(jsonPath("$[0].cefrCode").value("A0"));
    }

    @Test
    void returnsHindiCourseCatalogue() throws Exception {
        given(service.courses("hi", null, null)).willReturn(List.of(
                new CourseSummary(1, "a0-first-steps", "A0", 0,
                        "A0 - पहली बातें", "साधारण चेक सीखें।", "cs")));

        mockMvc.perform(get("/api/curriculum/courses").param("language", "hi"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].title").value("A0 - पहली बातें"));
    }
}
