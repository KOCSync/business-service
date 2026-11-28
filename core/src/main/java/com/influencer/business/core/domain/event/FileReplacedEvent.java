package com.influencer.business.core.domain.event;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Giấy chứng nhận đổi sang file mới trên upload-service → upload-service xoá file cũ
 * (topic {@code upload.file-replaced}, key = entityId). Ghi outbox cùng transaction với việc ghi đè fileId.
 */
public record FileReplacedEvent(UUID eventId, UUID oldFileId, UUID newFileId, String entityType,
                                UUID entityId, UUID ownerUserId, Instant occurredAt) {

    public static final String TYPE = "FILE_REPLACED";

    public FileReplacedEvent {
        Objects.requireNonNull(eventId, "eventId");
        Objects.requireNonNull(oldFileId, "oldFileId");
        Objects.requireNonNull(newFileId, "newFileId");
        Objects.requireNonNull(entityType, "entityType");
        Objects.requireNonNull(entityId, "entityId");
        Objects.requireNonNull(ownerUserId, "ownerUserId");
        Objects.requireNonNull(occurredAt, "occurredAt");
    }
}
