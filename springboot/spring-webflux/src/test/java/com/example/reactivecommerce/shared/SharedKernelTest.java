package com.example.reactivecommerce.shared;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.example.reactivecommerce.platform.error.RequestValidationException;
import com.example.reactivecommerce.shared.paging.PageQuery;
import com.example.reactivecommerce.shared.paging.PageResponse;

import java.util.List;

class SharedKernelTest {

    @Test
    void moneyNormalisesScaleAndRejectsInvalidValues() {
        assertThat(Money.of("19.9", "EUR").amount()).isEqualByComparingTo("19.90").hasScaleOf(2);
        assertThat(Money.of("2.50", "EUR").multiply(3)).isEqualTo(Money.of("7.50", "EUR"));
        assertThatThrownBy(() -> Money.of("-1", "EUR")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Money.of("1.999", "EUR")).hasMessageContaining("2 decimal places");
        assertThatThrownBy(() -> Money.of("1", "XYZ")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Money.of("1", "EUR").add(Money.of("1", "USD"))).hasMessageContaining("currency mismatch");
        assertThat(new Money(new BigDecimal("1"), "USD")).isEqualTo(Money.of("1.00", "USD")); // equal after normalisation
    }

    @Test
    void pageQueryAppliesDefaultsAndParsesSort() {
        PageQuery q = PageQuery.of(null, null, null, Set.of("name"), "name");
        assertThat(q).isEqualTo(new PageQuery(0, PageQuery.DEFAULT_SIZE, "name", true));
        assertThat(PageQuery.of(2, 10, "name,DESC", Set.of("name"), "name").offset()).isEqualTo(20);
        assertThat(PageQuery.of(0, 10, "name,desc", Set.of("name"), "name").ascending()).isFalse();
    }

    @Test
    void pageQueryReportsEveryViolationAtOnce() {
        assertThatThrownBy(() -> PageQuery.of(-1, 1000, "password,sideways", Set.of("name"), "name"))
                .isInstanceOfSatisfying(RequestValidationException.class, e -> assertThat(e.violations())
                        .extracting(RequestValidationException.Violation::field)
                        .containsExactly("page", "size", "sort", "sort"));
    }

    @Test
    void pageResponseComputesTotalPages() {
        PageQuery q = new PageQuery(0, 10, "name", true);
        assertThat(PageResponse.of(List.of(), q, 0).totalPages()).isZero();
        assertThat(PageResponse.of(List.of(), q, 10).totalPages()).isEqualTo(1);
        assertThat(PageResponse.of(List.of(1), q, 11).map(String::valueOf).totalPages()).isEqualTo(2);
    }
}
