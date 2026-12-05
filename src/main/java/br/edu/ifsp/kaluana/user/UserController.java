package br.edu.ifsp.kaluana.user;

import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;
import java.util.UUID;

@RestController
@RequestMapping("/api/users")
public class UserController {

    private final UserService userService;
    private final AvatarService avatarService;

    public UserController(UserService userService, AvatarService avatarService) {
        this.userService = userService;
        this.avatarService = avatarService;
    }

    @GetMapping("/me")
    public UserResponseDTO me(@AuthenticationPrincipal UUID userId) {
        return userService.me(userId);
    }

    @DeleteMapping("/me")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteAccount(@AuthenticationPrincipal UUID userId) {
        userService.deleteAccount(userId);
    }

    @PostMapping(value = "/me/avatar", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public UserResponseDTO uploadAvatar(@AuthenticationPrincipal UUID userId, @RequestParam("file") MultipartFile file) {
        return avatarService.replace(userId, file);
    }

    @DeleteMapping("/me/avatar")
    public UserResponseDTO removeAvatar(@AuthenticationPrincipal UUID userId) {
        return avatarService.remove(userId);
    }

    @GetMapping("/{id}/avatar")
    public ResponseEntity<byte[]> avatar(@AuthenticationPrincipal UUID viewerId, @PathVariable UUID id) {
        AvatarService.Stored stored = avatarService.read(viewerId, id);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(stored.contentType()))
                .cacheControl(CacheControl.maxAge(Duration.ofDays(1)).cachePrivate())
                .body(stored.bytes());
    }

    @PutMapping("/me/profile")
    public UserResponseDTO updateProfile(
            @AuthenticationPrincipal UUID userId,
            @Valid @RequestBody UpdateProfileRequestDTO request) {
        return userService.updateProfile(userId, request);
    }
}
