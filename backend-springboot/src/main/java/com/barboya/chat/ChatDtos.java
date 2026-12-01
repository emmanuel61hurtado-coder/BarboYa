package com.barboya.chat;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class ChatDtos {

    private ChatDtos() {
    }

    public record NewMessage(@NotNull Party to, @NotBlank @Size(max = 500) String body) {

        @Override
        public String toString() {
            return "NewMessage[to=" + to + "]";
        }
    }

    public record ReadRequest(@NotNull Party from) {
    }

    public record Message(UUID id, boolean mine, String body, Instant at) {
    }

    public record Conversation(Party party, String name, boolean open, long unread, List<Message> messages) {
    }

    public record UnreadOrder(UUID orderId, long count) {
    }

    /** Un mensaje visto por el equipo. */
    public record Transcript(Party from, String sender, Party to, String body, Instant at) {
    }
}
