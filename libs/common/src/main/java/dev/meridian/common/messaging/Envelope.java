package dev.meridian.common.messaging;

import java.time.Instant;
import java.util.UUID;

/** Wire format. {@code id} stays the same across redeliveries, which is what the inbox dedupes on. */
public record Envelope<T>(UUID id, Instant occurredAt, T payload) {
}
