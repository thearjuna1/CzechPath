package com.czechpath.language;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.util.List;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/languages")
public class LanguageController {
    private final LanguageService service;

    public LanguageController(LanguageService service) {
        this.service = service;
    }

    @GetMapping
    public List<LearningLanguage> published() {
        return service.all(true);
    }

    @GetMapping("/me")
    public Mine mine(Authentication authentication) {
        long userId = service.requireUser(authentication);
        String current = service.resolve(authentication, null).code();
        return new Mine(current, service.enrolledCodes(userId));
    }

    @PutMapping("/me")
    public Mine choose(@Valid @RequestBody Choice choice, Authentication authentication) {
        service.switchTo(authentication, choice.code());
        return mine(authentication);
    }

    public record Choice(@NotBlank String code) {
    }

    public record Mine(String current, List<String> enrolled) {
    }
}
