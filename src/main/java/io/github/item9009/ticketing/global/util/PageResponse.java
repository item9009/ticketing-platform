package io.github.item9009.ticketing.global.util;

import java.util.List;

import org.springframework.data.domain.Page;

/** 목록 응답 공통 형식 (api-spec 1.6). Spring의 Page를 그대로 직렬화하지 않습니다. */
public record PageResponse<T>(
        List<T> content, int page, int size, long totalElements, int totalPages, boolean hasNext) {

    public static <T> PageResponse<T> of(Page<?> page, List<T> content) {
        return new PageResponse<>(content, page.getNumber(), page.getSize(),
                page.getTotalElements(), page.getTotalPages(), page.hasNext());
    }
}
