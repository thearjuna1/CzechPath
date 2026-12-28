package com.czechpath.auth;

import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin")
public class AdminAccessController {
    @GetMapping("/access")
    public Map<String, String> access() {
        return Map.of("access", "ROLE_ADMIN");
    }
}
