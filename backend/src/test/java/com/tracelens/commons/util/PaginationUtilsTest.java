package com.tracelens.commons.util;

import com.tracelens.commons.constants.ApiConstants;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import static org.assertj.core.api.Assertions.assertThat;

class PaginationUtilsTest {

    @Test
    void appliesDefaultsWhenNullOrNegative() {
        Pageable pageable = PaginationUtils.toPageable(-1, 0);

        assertThat(pageable.getPageNumber()).isEqualTo(ApiConstants.DEFAULT_PAGE);
        assertThat(pageable.getPageSize()).isEqualTo(ApiConstants.DEFAULT_PAGE_SIZE);
    }

    @Test
    void clampsPageSizeToMaximum() {
        Pageable pageable = PaginationUtils.toPageable(2, 500, Sort.by("createdAt").descending());

        assertThat(pageable.getPageNumber()).isEqualTo(2);
        assertThat(pageable.getPageSize()).isEqualTo(ApiConstants.MAX_PAGE_SIZE);
        assertThat(pageable.getSort().getOrderFor("createdAt")).isNotNull();
    }
}
