package com.czechpath.admin;

import com.czechpath.admin.AdminDtos.CatalogueInput;
import com.czechpath.admin.AdminDtos.CatalogueText;
import com.czechpath.admin.AdminDtos.NewUnit;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/** CEFR levels, courses, units and learning statistics. */
@Service
public class CatalogueService {
    private final JdbcTemplate jdbc;

    public CatalogueService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Map<String, Object> catalogue() {
        return Map.of(
                "levels", jdbc.queryForList("SELECT code,title FROM cefr_levels ORDER BY sort_order"),
                "courses", jdbc.queryForList("""
                        SELECT c.id,c.slug,c.cefr_code level,g.code language,c.published,e.title titleEn,e.description descriptionEn,
                               h.title titleHi,h.description descriptionHi
                        FROM courses c JOIN languages g ON g.id=c.language_id
                        LEFT JOIN course_translations e ON e.course_id=c.id AND e.language_code='en'
                        LEFT JOIN course_translations h ON h.course_id=c.id AND h.language_code='hi'
                        ORDER BY g.sort_order,c.sort_order
                        """),
                "units", jdbc.queryForList("""
                        SELECT u.id,u.course_id courseId,u.slug,u.published,c.cefr_code level,g.code language,
                               e.title titleEn,e.description descriptionEn,h.title titleHi,h.description descriptionHi
                        FROM units u JOIN courses c ON c.id=u.course_id JOIN languages g ON g.id=c.language_id
                        LEFT JOIN unit_translations e ON e.unit_id=u.id AND e.language_code='en'
                        LEFT JOIN unit_translations h ON h.unit_id=u.id AND h.language_code='hi'
                        ORDER BY g.sort_order,c.sort_order,u.sort_order
                        """));
    }

    public Map<String, Object> analytics() {
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        return Map.of(
                "newUsers30Days", jdbc.queryForObject("SELECT COUNT(*) FROM users WHERE created_at>=?",
                        Long.class, Timestamp.valueOf(now.minusDays(30))),
                "activeLearners7Days", jdbc.queryForObject(
                        "SELECT COUNT(DISTINCT user_id) FROM exercise_attempts WHERE attempted_at>=?",
                        Long.class, Timestamp.valueOf(now.minusDays(7))),
                "lessons", jdbc.queryForList("""
                        SELECT l.id,t.title,COUNT(a.id) attempts,
                          COALESCE(ROUND(100*AVG(a.is_correct)),0) correctPercent,
                          (SELECT COUNT(*) FROM lesson_progress p
                           WHERE p.lesson_id=l.id AND p.status='COMPLETED') completions
                        FROM lessons l
                        JOIN lesson_translations t ON t.lesson_id=l.id AND t.language_code='en'
                        JOIN lesson_exercises x ON x.lesson_id=l.id
                        JOIN exercise_attempts a ON a.exercise_id=x.id
                        GROUP BY l.id,t.title ORDER BY correctPercent,attempts DESC LIMIT 50
                        """));
    }

    @Transactional
    public void updateLevel(String code, String title) {
        require("SELECT COUNT(*) FROM cefr_levels WHERE code=?", code);
        jdbc.update("UPDATE cefr_levels SET title=? WHERE code=?", title, code);
        audit("UPDATE_LEVEL", code);
    }

    @Transactional
    public void updateCourse(long id, CatalogueInput input) {
        require("SELECT COUNT(*) FROM courses WHERE id=?", id);
        for (CatalogueText text : List.of(input.en(), input.hi())) {
            if (text.description() == null || text.description().isBlank()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A course needs a description.");
            }
        }
        jdbc.update("UPDATE courses SET published=? WHERE id=?", input.published(), id);
        saveText("course", id, "en", input.en());
        saveText("course", id, "hi", input.hi());
        audit("UPDATE_COURSE", "course " + id);
    }

    @Transactional
    public void createUnit(NewUnit input) {
        require("SELECT COUNT(*) FROM courses WHERE id=?", input.courseId());
        Integer taken = jdbc.queryForObject("SELECT COUNT(*) FROM units WHERE course_id=? AND slug=?",
                Integer.class, input.courseId(), input.slug());
        if (taken != null && taken > 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "A unit with this address already exists.");
        }
        jdbc.update("""
                INSERT INTO units (course_id,slug,sort_order,published)
                SELECT ?,?,COALESCE(MAX(sort_order),-1)+1,FALSE FROM units WHERE course_id=?
                """, input.courseId(), input.slug(), input.courseId());
        long id = jdbc.queryForObject("SELECT id FROM units WHERE course_id=? AND slug=?",
                Long.class, input.courseId(), input.slug());
        saveText("unit", id, "en", input.en());
        saveText("unit", id, "hi", input.hi());
        audit("CREATE_UNIT", input.slug());
    }

    @Transactional
    public void updateUnit(long id, CatalogueInput input) {
        require("SELECT COUNT(*) FROM units WHERE id=?", id);
        jdbc.update("UPDATE units SET published=? WHERE id=?", input.published(), id);
        saveText("unit", id, "en", input.en());
        saveText("unit", id, "hi", input.hi());
        audit("UPDATE_UNIT", "unit " + id);
    }

    /** kind is always one of the two literals above, never user input. */
    private void saveText(String kind, long id, String language, CatalogueText text) {
        jdbc.update("INSERT INTO " + kind + "_translations (" + kind + "_id,language_code,title,description) "
                + "VALUES (?,?,?,?) ON DUPLICATE KEY UPDATE title=VALUES(title),description=VALUES(description)",
                id, language, text.title(), text.description());
    }

    private void require(String sql, Object key) {
        Integer count = jdbc.queryForObject(sql, Integer.class, key);
        if (count == null || count == 0) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Not found.");
        }
    }

    private void audit(String action, String target) {
        jdbc.update("INSERT INTO admin_audit_log (admin_email,action,target,created_at) VALUES (?,?,?,?)",
                SecurityContextHolder.getContext().getAuthentication().getName(), action, target,
                Timestamp.valueOf(LocalDateTime.now(ZoneOffset.UTC)));
    }
}
