package com.czechpath.gamification;

import java.util.List;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/gamification")
public class GamificationController {
    private final GamificationService service;

    public GamificationController(GamificationService service) {
        this.service = service;
    }

    @GetMapping("/progress")
    public GamificationSnapshot progress(@RequestParam(required = false) String target,
                                         Authentication authentication) {
        return service.snapshot(authentication, target);
    }

    @GetMapping("/leaderboard")
    public LeaderboardResponse leaderboard(Authentication authentication) {
        return service.leaderboard(authentication);
    }

    @PutMapping("/privacy")
    public PrivacyUpdateRequest privacy(Authentication authentication,
                                        @RequestBody PrivacyUpdateRequest request) {
        service.updatePrivacy(authentication, request);
        return request;
    }

    @PutMapping("/notifications/{id}/read")
    public NotificationDto markRead(@PathVariable long id, Authentication authentication) {
        return service.markNotificationRead(authentication, id);
    }

    @GetMapping("/notifications")
    public List<NotificationDto> notifications(Authentication authentication) {
        return service.notifications(authentication);
    }
}
