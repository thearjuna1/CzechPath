package com.czechpath.auth;

import jakarta.validation.Valid;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/users/me")
public class UserProfileController {
    private final AuthService authService;

    private final AccountDeletionService deletion;

    public UserProfileController(AuthService authService, AccountDeletionService deletion) {
        this.authService = authService;
        this.deletion = deletion;
    }

    public record DeleteRequest(@jakarta.validation.constraints.NotBlank String password) {
    }

    /** A POST so that the password travels in the body, protected by CSRF like any other change. */
    @PostMapping("/delete")
    @org.springframework.web.bind.annotation.ResponseStatus(org.springframework.http.HttpStatus.NO_CONTENT)
    public void delete(Authentication authentication, @Valid @RequestBody DeleteRequest request,
                       jakarta.servlet.http.HttpServletRequest servletRequest) throws jakarta.servlet.ServletException {
        deletion.delete(authentication.getName(), request.password());
        servletRequest.logout();
    }

    @GetMapping
    public AccountResponse get(Authentication authentication) {
        return authService.account(authentication.getName());
    }

    @PutMapping
    public AccountResponse update(Authentication authentication,
                                  @Valid @RequestBody ProfileUpdateRequest update) {
        return authService.updateAccount(authentication.getName(), update);
    }

    @PostMapping(value = "/avatar", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public AccountResponse uploadAvatar(Authentication authentication,
                                        @RequestParam("file") MultipartFile file) {
        return authService.uploadAvatar(authentication.getName(), file);
    }

    @GetMapping(value = "/avatar", produces = MediaType.IMAGE_PNG_VALUE)
    public ResponseEntity<byte[]> avatar(Authentication authentication) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .contentType(MediaType.IMAGE_PNG)
                .body(authService.avatar(authentication.getName()));
    }
}
