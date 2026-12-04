package com.barboya.notifications;

import com.barboya.config.PushProperties;
import com.barboya.notifications.NotificationService.Inbox;
import com.barboya.security.AuthUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/notifications")
public class NotificationController {

    public record PushSetup(boolean enabled, String publicKey) {
    }

    public record Subscribe(
            @NotBlank @Size(max = 700) String endpoint,
            @NotBlank @Size(max = 100) String p256dh,
            @NotBlank @Size(max = 40) String auth) {

        @Override
        public String toString() {
            return "Subscribe[]";
        }
    }

    public record Unsubscribe(@NotBlank @Size(max = 700) String endpoint) {
    }

    private final NotificationService notifications;
    private final PushProperties push;

    public NotificationController(NotificationService notifications, PushProperties push) {
        this.notifications = notifications;
        this.push = push;
    }

    @GetMapping
    public Inbox inbox(@AuthenticationPrincipal AuthUser user) {
        return notifications.inbox(user.id());
    }

    @PostMapping("/read")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void read(@AuthenticationPrincipal AuthUser user) {
        notifications.markAllRead(user.id());
    }

    @GetMapping("/push")
    public PushSetup setup() {
        return new PushSetup(push.enabled(), push.enabled() ? push.publicKey() : "");
    }

    @PutMapping("/push")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void subscribe(@AuthenticationPrincipal AuthUser user, @Valid @RequestBody Subscribe body) {
        notifications.subscribe(user.id(), user.sessionId(), body.endpoint(), body.p256dh(), body.auth());
    }

    @DeleteMapping("/push")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void unsubscribe(@AuthenticationPrincipal AuthUser user, @Valid @RequestBody Unsubscribe body) {
        notifications.unsubscribe(user.id(), body.endpoint());
    }
}
