package com.czechpath.curriculum;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import java.util.List;
import java.util.Map;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/curriculum")
public class CurriculumController {
    private final CurriculumService service;

    public CurriculumController(CurriculumService service) {
        this.service = service;
    }

    @GetMapping("/courses")
    public List<CourseSummary> courses(
            @RequestParam(defaultValue = "en") @Pattern(regexp = "en|hi") String language,
            @RequestParam(required = false) String target,
            Authentication authentication) {
        return service.courses(language, target, authentication);
    }

    @GetMapping("/courses/{slug}")
    public CourseDetail course(
            @PathVariable String slug,
            @RequestParam(defaultValue = "en") @Pattern(regexp = "en|hi") String language,
            Authentication authentication) {
        return service.course(slug, language, authentication);
    }

    @GetMapping("/lessons/{slug}")
    public LessonDetail lesson(
            @PathVariable String slug,
            @RequestParam(defaultValue = "en") @Pattern(regexp = "en|hi") String language,
            Authentication authentication) {
        return service.lesson(slug, language, authentication);
    }

    @PostMapping("/lessons/{slug}/complete")
    public ProgressResponse complete(
            @PathVariable String slug,
            @Valid @RequestBody CompletionRequest request,
            Authentication authentication) {
        return service.complete(slug, authentication, request.answers());
    }

    @GetMapping("/dashboard")
    public DashboardResponse dashboard(@RequestParam(required = false) String target,
                                      Authentication authentication) {
        return service.dashboard(target, authentication);
    }

    @PostMapping("/exercises/{exerciseId}/submit")
    public ExerciseSubmissionResponse submitExercise(
            @PathVariable long exerciseId,
            @Valid @RequestBody ExerciseSubmissionRequest request,
            Authentication authentication) {
        return service.submitExercise(exerciseId, request.answer(), request.language(), authentication);
    }

    @GetMapping("/exercises/history")
    public List<ExerciseAttemptHistory> exerciseHistory(Authentication authentication) {
        return service.exerciseHistory(authentication);
    }

    public record CompletionRequest(List<ExerciseAnswer> answers) {
        public CompletionRequest {
            if (answers == null) {
                answers = List.of();
            }
        }
    }

    public record ExerciseAnswer(long exerciseId, @NotBlank String answer) {
    }

    public record ExerciseSubmissionRequest(@NotBlank String answer, String language) {
    }
}
