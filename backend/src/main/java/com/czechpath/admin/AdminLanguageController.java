package com.czechpath.admin;

import com.czechpath.language.LearningLanguage;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Everything under /api/admin requires ROLE_ADMIN (see SecurityConfiguration). */
@RestController
@RequestMapping("/api/admin")
public class AdminLanguageController {
    private final AdminLanguageService service;

    public AdminLanguageController(AdminLanguageService service) {
        this.service = service;
    }

    @GetMapping("/languages")
    public List<Map<String, Object>> languages() {
        return service.all();
    }

    @PostMapping("/languages")
    public LearningLanguage create(@Valid @RequestBody AdminLanguageDtos.LanguageInput input) {
        return service.create(input);
    }

    @PutMapping("/languages/{code}")
    public LearningLanguage update(@PathVariable String code,
                                   @Valid @RequestBody AdminLanguageDtos.LanguageInput input) {
        return service.update(code, input);
    }

    @DeleteMapping("/languages/{code}")
    public void delete(@PathVariable String code) {
        service.delete(code);
    }

    @PostMapping("/courses")
    public Map<String, Long> createCourse(@Valid @RequestBody AdminLanguageDtos.NewCourse input) {
        return Map.of("id", service.createCourse(input));
    }
}
