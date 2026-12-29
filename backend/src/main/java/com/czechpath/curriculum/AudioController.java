package com.czechpath.curriculum;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class AudioController {
    private final CurriculumService service;
    private final AudioStorage storage;

    public AudioController(CurriculumService service, AudioStorage storage) {
        this.service = service;
        this.storage = storage;
    }

    @GetMapping("/api/curriculum/audio/{word}")
    public ResponseEntity<byte[]> audio(@PathVariable long word, Authentication authentication) {
        CurriculumService.AudioFile file = service.audio(word, authentication);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_TYPE, file.contentType())
                .header("X-Content-Type-Options", "nosniff")
                .cacheControl(CacheControl.noCache().cachePrivate())
                .body(storage.read(file.fileName()));
    }
}
