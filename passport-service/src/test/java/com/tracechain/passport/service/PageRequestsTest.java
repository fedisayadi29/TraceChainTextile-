package com.tracechain.passport.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.tracechain.passport.exception.InvalidSortException;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

class PageRequestsTest {

    private static final Set<String> FIELDS = Set.of("id", "name", "createdAt");

    @Test
    void parsesFieldAndDirection() {
        Pageable pageable = PageRequests.of(2, 10, "createdAt,desc", FIELDS);

        assertThat(pageable.getPageNumber()).isEqualTo(2);
        assertThat(pageable.getPageSize()).isEqualTo(10);
        assertThat(pageable.getSort()).isEqualTo(Sort.by(Sort.Direction.DESC, "createdAt"));
    }

    @Test
    void directionDefaultsToAscending() {
        assertThat(PageRequests.of(0, 20, "name", FIELDS).getSort()).isEqualTo(Sort.by(Sort.Direction.ASC, "name"));
    }

    @Test
    void unknownSortFieldIsRejected() {
        assertThatThrownBy(() -> PageRequests.of(0, 20, "password,asc", FIELDS))
                .isInstanceOf(InvalidSortException.class)
                .hasMessageContaining("password");
    }
}
