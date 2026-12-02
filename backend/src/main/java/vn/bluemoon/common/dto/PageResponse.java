package vn.bluemoon.common.dto;

import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import org.springframework.data.domain.Page;

/**
 * Paginated list payload using 0-based page indexing and max size 100.
 */
public record PageResponse<T>(
        List<T> items,
        int page,
        int size,
        long totalItems,
        int totalPages) {

    public static final int MAX_SIZE = 100;

    public PageResponse {
        if (page < 0) {
            throw new IllegalArgumentException("page must be >= 0");
        }
        if (size < 1 || size > MAX_SIZE) {
            throw new IllegalArgumentException("size must be between 1 and " + MAX_SIZE);
        }
        if (totalItems < 0) {
            throw new IllegalArgumentException("totalItems must be >= 0");
        }
        if (totalPages < 0) {
            throw new IllegalArgumentException("totalPages must be >= 0");
        }
        items = items == null ? List.of() : List.copyOf(items);
    }

    public static <T> PageResponse<T> from(Page<T> springPage) {
        Objects.requireNonNull(springPage, "springPage must not be null");
        return new PageResponse<>(
                springPage.getContent(),
                springPage.getNumber(),
                springPage.getSize(),
                springPage.getTotalElements(),
                springPage.getTotalPages());
    }

    public static <S, T> PageResponse<T> from(Page<S> springPage, Function<? super S, ? extends T> mapper) {
        Objects.requireNonNull(springPage, "springPage must not be null");
        Objects.requireNonNull(mapper, "mapper must not be null");
        List<T> mappedItems = springPage.getContent().stream().<T>map(mapper).toList();
        return new PageResponse<>(
                mappedItems,
                springPage.getNumber(),
                springPage.getSize(),
                springPage.getTotalElements(),
                springPage.getTotalPages());
    }
}
