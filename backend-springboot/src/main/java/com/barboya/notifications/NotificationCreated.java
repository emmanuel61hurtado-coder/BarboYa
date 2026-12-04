package com.barboya.notifications;

import java.util.UUID;

public record NotificationCreated(UUID userId, String title, String body, String url, String tag) {
}
