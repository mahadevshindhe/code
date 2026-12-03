package com.example.reactivecommerce.notification;

import java.time.Duration;

import org.springframework.http.MediaType;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.example.reactivecommerce.notification.NotificationService.Notification;
import com.example.reactivecommerce.platform.security.CurrentUser;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import reactor.core.publisher.Flux;

/** A customer only ever sees their own notifications: the id comes from the token, never from the request. */
@RestController
@RequestMapping("/api/v1/notifications")
class NotificationController {

    private final NotificationService notifications;

    NotificationController(NotificationService notifications) {
        this.notifications = notifications;
    }

    @GetMapping
    Flux<Notification> mine(@RequestParam(defaultValue = "20") @Min(1) @Max(100) int limit, @AuthenticationPrincipal Jwt jwt) {
        return notifications.latest(CurrentUser.customerId(jwt), limit);
    }

    @GetMapping(path = "/live", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    Flux<ServerSentEvent<Notification>> live(@AuthenticationPrincipal Jwt jwt) {
        return Flux.merge(
                notifications.live(CurrentUser.customerId(jwt))
                        .map(n -> ServerSentEvent.builder(n).event(n.type()).id(n.eventId().toString()).build()),
                Flux.interval(Duration.ofSeconds(15)).map(_ -> ServerSentEvent.<Notification>builder().comment("heartbeat").build()));
    }
}
