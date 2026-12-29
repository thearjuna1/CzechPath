package com.czechpath.admin;

import com.czechpath.admin.AdminDtos.AccessInput;
import com.czechpath.admin.AdminDtos.ExerciseInput;
import com.czechpath.admin.AdminDtos.LessonUpdate;
import com.czechpath.admin.AdminDtos.NewLesson;
import com.czechpath.admin.AdminDtos.PriceInput;
import com.czechpath.admin.AdminDtos.SectionInput;
import com.czechpath.admin.AdminDtos.WordInput;
import jakarta.validation.Valid;
import java.io.IOException;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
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
public class AdminController {
    private final AdminService service;

    private final CatalogueService catalogue;

    public AdminController(AdminService service, CatalogueService catalogue) {
        this.catalogue = catalogue;
        this.service = service;
    }

    @GetMapping("/catalogue")
    public Map<String, Object> catalogue() {
        return catalogue.catalogue();
    }

    @GetMapping("/analytics")
    public Map<String, Object> analytics() {
        return catalogue.analytics();
    }

    @PutMapping("/levels/{code}")
    public void level(@PathVariable String code, @Valid @RequestBody AdminDtos.LevelInput input) {
        catalogue.updateLevel(code, input.title());
    }

    @PutMapping("/courses/{id}")
    public void course(@PathVariable long id, @Valid @RequestBody AdminDtos.CatalogueInput input) {
        catalogue.updateCourse(id, input);
    }

    @PostMapping("/units")
    public void addUnit(@Valid @RequestBody AdminDtos.NewUnit input) {
        catalogue.createUnit(input);
    }

    @PutMapping("/units/{id}")
    public void unit(@PathVariable long id, @Valid @RequestBody AdminDtos.CatalogueInput input) {
        catalogue.updateUnit(id, input);
    }

    @PostMapping("/vocabulary/{id}/audio")
    public void audio(@PathVariable long id, @RequestParam("file") MultipartFile file) throws IOException {
        service.saveAudio(id, file.getBytes());
    }

    @DeleteMapping("/vocabulary/{id}/audio")
    public void removeAudio(@PathVariable long id) {
        service.deleteAudio(id);
    }

    @GetMapping("/overview")
    public Map<String, Object> overview() {
        return service.overview();
    }

    @GetMapping("/lessons/{id}")
    public Map<String, Object> lesson(@PathVariable long id) {
        return service.lesson(id);
    }

    @PostMapping("/lessons")
    public Map<String, Long> create(@Valid @RequestBody NewLesson input) {
        return Map.of("id", service.createLesson(input));
    }

    @PutMapping("/lessons/{id}")
    public void update(@PathVariable long id, @Valid @RequestBody LessonUpdate input) {
        service.updateLesson(id, input);
    }

    @PostMapping("/lessons/{lesson}/sections")
    public void addSection(@PathVariable long lesson, @Valid @RequestBody SectionInput input) {
        service.saveSection(lesson, null, input);
    }

    @PutMapping("/lessons/{lesson}/sections/{id}")
    public void editSection(@PathVariable long lesson, @PathVariable long id, @Valid @RequestBody SectionInput input) {
        service.saveSection(lesson, id, input);
    }

    @DeleteMapping("/lessons/{lesson}/sections/{id}")
    public void deleteSection(@PathVariable long lesson, @PathVariable long id) {
        service.delete("lesson_sections", lesson, id);
    }

    @PostMapping("/lessons/{lesson}/vocabulary")
    public void addWord(@PathVariable long lesson, @Valid @RequestBody WordInput input) {
        service.saveWord(lesson, null, input);
    }

    @PutMapping("/lessons/{lesson}/vocabulary/{id}")
    public void editWord(@PathVariable long lesson, @PathVariable long id, @Valid @RequestBody WordInput input) {
        service.saveWord(lesson, id, input);
    }

    @DeleteMapping("/lessons/{lesson}/vocabulary/{id}")
    public void deleteWord(@PathVariable long lesson, @PathVariable long id) {
        service.delete("vocabulary", lesson, id);
    }

    @PostMapping("/lessons/{lesson}/exercises")
    public void addExercise(@PathVariable long lesson, @Valid @RequestBody ExerciseInput input) {
        service.saveExercise(lesson, null, input);
    }

    @PutMapping("/lessons/{lesson}/exercises/{id}")
    public void editExercise(@PathVariable long lesson, @PathVariable long id, @Valid @RequestBody ExerciseInput input) {
        service.saveExercise(lesson, id, input);
    }

    @DeleteMapping("/lessons/{lesson}/exercises/{id}")
    public void deleteExercise(@PathVariable long lesson, @PathVariable long id) {
        service.delete("lesson_exercises", lesson, id);
    }

    @PutMapping("/pricing/{region}")
    public void price(@PathVariable String region, @Valid @RequestBody PriceInput input) {
        service.updatePrice(region, input);
    }

    @PutMapping("/users/{id}/access")
    public void access(@PathVariable long id, @RequestBody AccessInput input) {
        service.setAccess(id, input.lifetime());
    }
}
