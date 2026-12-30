package com.czechpath.voice;

import com.czechpath.voice.VoicePracticeDtos.AttemptRequest;
import com.czechpath.voice.VoicePracticeDtos.AttemptResponse;
import com.czechpath.voice.VoicePracticeDtos.Prompt;
import com.czechpath.voice.VoicePracticeDtos.Stats;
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
@RequestMapping("/api/voice")
public class VoicePracticeController {
    private final VoicePracticeService service;

    public VoicePracticeController(VoicePracticeService service) {
        this.service = service;
    }

    @GetMapping("/prompts")
    public List<Prompt> prompts(
            @RequestParam(required = false) String language,
            @RequestParam(defaultValue = "50") int limit,
            @RequestParam(required = false) String level,
            @RequestParam(required = false) String target,
            Authentication authentication) {
        return service.prompts(authentication, language, limit, level, target);
    }

    @GetMapping("/stats")
    public Stats stats(@RequestParam(required = false) String target, Authentication authentication) {
        return service.stats(authentication, target);
    }

    @PostMapping("/practice/{vocabularyId}")
    public AttemptResponse practice(
            @PathVariable long vocabularyId,
            @Valid @RequestBody AttemptRequest request,
            Authentication authentication) {
        return service.practice(authentication, vocabularyId, request);
    }
}
