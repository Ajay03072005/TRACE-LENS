package com.tracelens.commons.util;

import com.tracelens.commons.constants.ApiConstants;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

/**
 * Bounded pagination helpers to keep dataset queries safe and predictable.
 */
public final class PaginationUtils {

    private PaginationUtils() {
    }

    public static Pageable toPageable(Integer page, Integer size) {
        return toPageable(page, size, Sort.unsorted());
    }

    public static Pageable toPageable(Integer page, Integer size, Sort sort) {
        int safePage = page == null || page < 0 ? ApiConstants.DEFAULT_PAGE : page;
        int requestedSize = size == null || size <= 0 ? ApiConstants.DEFAULT_PAGE_SIZE : size;
        int safeSize = Math.min(requestedSize, ApiConstants.MAX_PAGE_SIZE);
        Sort safeSort = sort == null ? Sort.unsorted() : sort;
        return PageRequest.of(safePage, safeSize, safeSort);
    }
}
