package com.example.reactivecommerce.shared.paging;

import java.util.List;
import java.util.function.Function;

/**
 * The page envelope returned by list endpoints. It is a plain record, not Spring Data's
 * {@code Page}, so the JSON contract does not change when the framework does.
 */
public record PageResponse<T>(List<T> content, int page, int size, long totalElements, int totalPages) {

    public static <T> PageResponse<T> of(List<T> content, PageQuery query, long totalElements) {
        int totalPages = (int) ((totalElements + query.size() - 1) / query.size());
        return new PageResponse<>(List.copyOf(content), query.page(), query.size(), totalElements, totalPages);
    }

    public <R> PageResponse<R> map(Function<? super T, ? extends R> mapper) {
        return new PageResponse<>(content.stream().<R>map(mapper).toList(), page, size, totalElements, totalPages);
    }
}
