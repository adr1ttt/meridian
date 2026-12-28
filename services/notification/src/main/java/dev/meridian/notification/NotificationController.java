package dev.meridian.notification;

import dev.meridian.common.web.CurrentUser;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/notifications")
class NotificationController {

    private final NotificationStore notifications;

    NotificationController(NotificationStore notifications) {
        this.notifications = notifications;
    }

    @GetMapping
    List<NotificationStore.Notification> latest(@AuthenticationPrincipal Jwt jwt) {
        return notifications.latest(CurrentUser.from(jwt).id());
    }

    @PostMapping("/read")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void markAllRead(@AuthenticationPrincipal Jwt jwt) {
        notifications.markAllRead(CurrentUser.from(jwt).id());
    }
}
