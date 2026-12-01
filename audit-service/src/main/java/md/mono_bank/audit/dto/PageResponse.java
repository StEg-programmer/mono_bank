package md.mono_bank.audit.dto;

import java.util.List;

/** Одна страница результатов. */
public record PageResponse<T>(List<T> content, int page, int size, long totalElements) {
}
