package io.prouzal.notification.application;

public record NotificationDeliveryTask(
        String id, String claimToken, String recipientSubject, String channel, String templateKey,
        String payload, int attempts) {}
