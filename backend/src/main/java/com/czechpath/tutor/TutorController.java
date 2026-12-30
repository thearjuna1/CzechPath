package com.czechpath.tutor;

import com.czechpath.tutor.TutorDtos.ChatRequest;
import com.czechpath.tutor.TutorDtos.ChatResponse;
import com.czechpath.tutor.TutorDtos.Conversation;
import com.czechpath.tutor.TutorDtos.Message;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/tutor")
public class TutorController {
    private final TutorService service;

    public TutorController(TutorService service) {
        this.service = service;
    }

    @GetMapping("/scenarios")
    public List<TutorScenarios.Scenario> scenarios() {
        return TutorScenarios.ALL;
    }

    @GetMapping("/usage")
    public TutorDtos.Usage usage(@RequestParam(required = false) String target,
                                 Authentication authentication) {
        return service.usage(authentication, target);
    }

    @GetMapping("/conversations")
    public List<Conversation> conversations(@RequestParam(required = false) String target,
                                            Authentication authentication) {
        return service.conversations(authentication, target);
    }

    @GetMapping("/conversations/{id}/messages")
    public List<Message> messages(@PathVariable long id, Authentication authentication) {
        return service.messages(authentication, id);
    }

    @PostMapping("/chat")
    public ChatResponse chat(@Valid @RequestBody ChatRequest request, Authentication authentication) {
        if (request.teachingLanguage() != null
                && !List.of("en", "hi").contains(request.teachingLanguage())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Teaching language must be en or hi.");
        }
        return service.chat(authentication, request);
    }

    @DeleteMapping("/conversations/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteConversation(@PathVariable long id, Authentication authentication) {
        service.deleteConversation(authentication, id);
    }
}
