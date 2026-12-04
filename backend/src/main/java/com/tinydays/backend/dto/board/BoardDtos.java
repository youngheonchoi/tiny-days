package com.tinydays.backend.dto.board;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class BoardDtos {
    private BoardDtos() {
    }

    public enum Category {
        NOTICE("공지사항"), EVENT("이벤트"), UPDATE("업데이트"), GENERAL("일반");
        private final String label;

        Category(String label) {
            this.label = label;
        }

        public String getLabel() {
            return label;
        }
    }

    public record Post(UUID id, Category category, String title, String content, boolean published, long version,
                       Instant createdAt, Instant updatedAt, long views) {
    }

    public record Summary(UUID id, Category category, String title, boolean published, Instant createdAt) {
    }

    public record PostPage(List<Summary> items, int page, int totalPages, long totalElements) {
    }
}
