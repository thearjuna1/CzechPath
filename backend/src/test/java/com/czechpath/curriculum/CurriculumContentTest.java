package com.czechpath.curriculum;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

@SpringBootTest
class CurriculumContentTest {
    @Autowired
    private JdbcTemplate jdbc;

    private int count(String sql) {
        return jdbc.queryForObject(sql, Integer.class);
    }

    @Test
    void everyPublishedLessonHasTeachingContentAndExercises() {
        assertEquals(0, count("""
                SELECT COUNT(*) FROM lessons l WHERE l.published=TRUE AND (
                  (SELECT COUNT(*) FROM lesson_sections s WHERE s.lesson_id=l.id) < 2
                  OR (SELECT COUNT(*) FROM vocabulary v WHERE v.lesson_id=l.id) < 4
                  OR (SELECT COUNT(*) FROM lesson_exercises e WHERE e.lesson_id=l.id) < 8)
                """));
    }

    @Test
    void lessonsSectionsWordsAndExercisesExistInBothLanguages() {
        assertEquals(0, count("SELECT COUNT(*) FROM lessons l WHERE (SELECT COUNT(*) "
                + "FROM lesson_translations t WHERE t.lesson_id=l.id) <> 2"));
        assertEquals(0, count("SELECT COUNT(*) FROM lesson_sections s WHERE (SELECT COUNT(*) "
                + "FROM lesson_section_translations t WHERE t.section_id=s.id) <> 2"));
        assertEquals(0, count("SELECT COUNT(*) FROM vocabulary v WHERE (SELECT COUNT(*) "
                + "FROM vocabulary_translations t WHERE t.vocabulary_id=v.id) <> 2"));
        assertEquals(0, count("SELECT COUNT(*) FROM lesson_exercises e WHERE (SELECT COUNT(*) "
                + "FROM lesson_exercise_translations t WHERE t.exercise_id=e.id) <> 2"));
    }

    @Test
    void everyCefrLevelHasAtLeastThreeLessons() {
        assertEquals(5, count("""
                SELECT COUNT(*) FROM (SELECT c.cefr_code FROM courses c
                  JOIN units u ON u.course_id=c.id JOIN lessons l ON l.unit_id=u.id
                  GROUP BY c.cefr_code HAVING COUNT(l.id) >= 3) levels
                """));
    }
}
