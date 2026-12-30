package com.czechpath.flashcards;

import com.czechpath.flashcards.FlashcardDtos.Flashcard;
import com.czechpath.flashcards.FlashcardDtos.FlashcardStats;
import com.czechpath.flashcards.FlashcardDtos.ReviewRequest;
import com.czechpath.flashcards.FlashcardDtos.ReviewResponse;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/flashcards")
public class FlashcardController {
    private final FlashcardService service;

    public FlashcardController(FlashcardService service) {
        this.service = service;
    }

    @GetMapping("/due")
    public List<Flashcard> due(
            @RequestParam(defaultValue = "20") int limit,
            @RequestParam(required = false) String language,
            @RequestParam(defaultValue = "due") String view,
            @RequestParam(required = false) String target,
            Authentication authentication) {
        return service.cards(authentication, limit, language, view, target);
    }

    @GetMapping("/stats")
    public FlashcardStats stats(@RequestParam(required = false) String target,
                                Authentication authentication) {
        return service.stats(authentication, target);
    }

    @PostMapping("/{vocabularyId}/review")
    public ReviewResponse review(
            @PathVariable long vocabularyId,
            @Valid @RequestBody ReviewRequest request,
            Authentication authentication) {
        return service.review(authentication, vocabularyId, request);
    }
}
