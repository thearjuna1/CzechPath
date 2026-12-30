package com.czechpath.admin;

import com.czechpath.curriculum.AudioStorage;
import com.czechpath.language.LanguageService;
import com.czechpath.language.LearningLanguage;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/** Adding, publishing and removing the languages that can be studied, and their courses. */
@Service
public class AdminLanguageService {
    private static final String OF_LANGUAGE = """
             JOIN lessons l ON l.id=%s JOIN units u ON u.id=l.unit_id
             JOIN courses c ON c.id=u.course_id WHERE c.language_id=?
            """;

    private final JdbcTemplate jdbc;
    private final LanguageService languages;
    private final AudioStorage audio;

    public AdminLanguageService(JdbcTemplate jdbc, LanguageService languages, AudioStorage audio) {
        this.jdbc = jdbc;
        this.languages = languages;
        this.audio = audio;
    }

    public List<Map<String, Object>> all() {
        List<Map<String, Object>> result = new ArrayList<>();
        for (LearningLanguage language : languages.all(false)) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("language", language);
            row.put("courses", count("SELECT COUNT(*) FROM courses WHERE language_id=?", language.id()));
            row.put("lessons", count("SELECT COUNT(*) FROM lessons l JOIN units u ON u.id=l.unit_id "
                    + "JOIN courses c ON c.id=u.course_id WHERE c.language_id=?", language.id()));
            row.put("publishedLessons", publishedLessons(language.id()));
            row.put("learners", count("SELECT COUNT(*) FROM user_languages WHERE language_id=?", language.id()));
            result.add(row);
        }
        return result;
    }

    @Transactional
    public LearningLanguage create(AdminLanguageDtos.LanguageInput input) {
        if (count("SELECT COUNT(*) FROM languages WHERE code=?", input.code()) > 0) {
            throw conflict("A language with this code already exists.");
        }
        if (input.published()) {
            throw badRequest("Add and publish a lesson before publishing the language.");
        }
        int order = count("SELECT COALESCE(MAX(sort_order),-1)+1 FROM languages");
        jdbc.update("""
                INSERT INTO languages (code,name,native_name,flag,script,text_direction,speech_locale,
                  speech_rate,pronunciation_system,word_separation,published,sort_order)
                VALUES (?,?,?,?,?,?,?,?,?,?,FALSE,?)
                """, input.code(), input.name().trim(), input.nativeName().trim(), input.flag(), input.script(),
                input.direction(), input.speechLocale(), input.speechRate(), input.pronunciationSystem(),
                input.wordSeparation(), order);
        LearningLanguage created = languages.byCode(input.code());
        saveLevels(created.id(), input.levels());
        audit("CREATE_LANGUAGE", input.code());
        return languages.byId(created.id());
    }

    @Transactional
    public LearningLanguage update(String code, AdminLanguageDtos.LanguageInput input) {
        LearningLanguage existing = languages.byCode(code);
        if (!existing.code().equals(input.code())) {
            throw badRequest("A language code cannot be changed.");
        }
        if (LearningLanguage.DEFAULT_CODE.equals(code) && !input.published()) {
            throw conflict("Czech is the default language and stays published.");
        }
        if (input.published() && !existing.published() && publishedLessons(existing.id()) == 0) {
            throw conflict("Publish at least one lesson in a published course first.");
        }
        for (String used : jdbc.queryForList("SELECT DISTINCT cefr_code FROM courses WHERE language_id=?",
                String.class, existing.id())) {
            if (!input.levels().contains(used)) {
                throw conflict("Level " + used + " has a course, so it cannot be removed.");
            }
        }
        jdbc.update("""
                UPDATE languages SET name=?,native_name=?,flag=?,script=?,text_direction=?,speech_locale=?,
                  speech_rate=?,pronunciation_system=?,word_separation=?,published=? WHERE id=?
                """, input.name().trim(), input.nativeName().trim(), input.flag(), input.script(),
                input.direction(), input.speechLocale(), input.speechRate(), input.pronunciationSystem(),
                input.wordSeparation(), input.published(), existing.id());
        saveLevels(existing.id(), input.levels());
        audit("UPDATE_LANGUAGE", code + (input.published() ? " (published)" : " (hidden)"));
        return languages.byId(existing.id());
    }

    /** Only a hidden language that no one has learned anything in can be removed, with its drafts. */
    @Transactional
    public void delete(String code) {
        LearningLanguage language = languages.byCode(code);
        if (LearningLanguage.DEFAULT_CODE.equals(code)) {
            throw conflict("Czech is the default language and cannot be deleted.");
        }
        if (language.published()) {
            throw conflict("Unpublish the language before deleting it.");
        }
        long id = language.id();
        long activity = count("SELECT COUNT(*) FROM xp_transactions WHERE language_id=?", id)
                + count("SELECT COUNT(*) FROM tutor_conversations WHERE language_id=?", id)
                + count("SELECT COUNT(*) FROM lesson_progress p" + OF_LANGUAGE.formatted("p.lesson_id"), id)
                + count("SELECT COUNT(*) FROM exercise_attempts a JOIN lesson_exercises e ON e.id=a.exercise_id"
                        + OF_LANGUAGE.formatted("e.lesson_id"), id)
                + count("SELECT COUNT(*) FROM flashcard_progress f JOIN vocabulary v ON v.id=f.vocabulary_id"
                        + OF_LANGUAGE.formatted("v.lesson_id"), id)
                + count("SELECT COUNT(*) FROM voice_practice_attempts a JOIN vocabulary v ON v.id=a.vocabulary_id"
                        + OF_LANGUAGE.formatted("v.lesson_id"), id);
        if (activity > 0) {
            throw conflict("Someone has already studied this language, so it is kept. Leave it unpublished instead.");
        }
        List<String> recordings = jdbc.queryForList("SELECT a.file_name FROM vocabulary_audio a "
                + "JOIN vocabulary v ON v.id=a.vocabulary_id" + OF_LANGUAGE.formatted("v.lesson_id"), String.class, id);
        jdbc.update("DELETE FROM courses WHERE language_id=?", id);
        jdbc.update("DELETE FROM user_languages WHERE language_id=?", id);
        jdbc.update("DELETE FROM streak_language WHERE language_id=?", id);
        jdbc.update("DELETE FROM languages WHERE id=?", id);
        recordings.forEach(audio::delete);
        audit("DELETE_LANGUAGE", code);
    }

    /** A new course starts hidden, with one unit ready for lessons. */
    @Transactional
    public long createCourse(AdminLanguageDtos.NewCourse input) {
        LearningLanguage language = languages.byCode(input.language());
        if (!language.levels().contains(input.level())) {
            throw badRequest(language.name() + " does not offer level " + input.level() + ".");
        }
        for (AdminDtos.CatalogueText text : List.of(input.en(), input.hi())) {
            if (text.description() == null || text.description().isBlank()) {
                throw badRequest("A course needs a description.");
            }
        }
        if (count("SELECT COUNT(*) FROM courses WHERE slug=?", input.slug()) > 0) {
            throw conflict("A course with this address already exists.");
        }
        int order = count("SELECT COALESCE(MAX(sort_order),-1)+1 FROM courses WHERE language_id=?", language.id());
        jdbc.update("INSERT INTO courses (slug,cefr_code,sort_order,published,language_id) VALUES (?,?,?,FALSE,?)",
                input.slug(), input.level(), order, language.id());
        long course = jdbc.queryForObject("SELECT id FROM courses WHERE slug=?", Long.class, input.slug());
        jdbc.update("INSERT INTO units (course_id,slug,sort_order,published) VALUES (?,?,0,TRUE)",
                course, input.slug() + "-unit-1");
        long unit = jdbc.queryForObject("SELECT id FROM units WHERE course_id=?", Long.class, course);
        String sql = "INSERT INTO %s_translations (%s_id,language_code,title,description) VALUES (?,?,?,?)";
        for (var text : Map.of("en", input.en(), "hi", input.hi()).entrySet()) {
            jdbc.update(sql.formatted("course", "course"), course, text.getKey(),
                    text.getValue().title(), text.getValue().description());
            jdbc.update(sql.formatted("unit", "unit"), unit, text.getKey(),
                    text.getValue().title(), text.getValue().description());
        }
        audit("CREATE_COURSE", input.slug());
        return course;
    }

    private void saveLevels(long languageId, List<String> levels) {
        jdbc.update("DELETE FROM language_levels WHERE language_id=?", languageId);
        levels.stream().distinct().forEach(level ->
                jdbc.update("INSERT INTO language_levels (language_id,cefr_code) VALUES (?,?)", languageId, level));
    }

    private long publishedLessons(long languageId) {
        return count("SELECT COUNT(*) FROM lessons l JOIN units u ON u.id=l.unit_id "
                + "JOIN courses c ON c.id=u.course_id WHERE c.language_id=? AND l.published=TRUE "
                + "AND c.published=TRUE", languageId);
    }

    private int count(String sql, Object... args) {
        Integer value = jdbc.queryForObject(sql, Integer.class, args);
        return value == null ? 0 : value;
    }

    private void audit(String action, String target) {
        jdbc.update("INSERT INTO admin_audit_log (admin_email,action,target,created_at) VALUES (?,?,?,?)",
                SecurityContextHolder.getContext().getAuthentication().getName(), action, target,
                Timestamp.valueOf(LocalDateTime.now(ZoneOffset.UTC)));
    }

    private static ResponseStatusException conflict(String message) {
        return new ResponseStatusException(HttpStatus.CONFLICT, message);
    }

    private static ResponseStatusException badRequest(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}
