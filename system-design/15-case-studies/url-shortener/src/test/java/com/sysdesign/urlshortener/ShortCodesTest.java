package com.sysdesign.urlshortener;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ShortCodesTest {

    private final ShortCodes codes = new ShortCodes("test-secret");

    @Test
    void differentIdsGiveDifferentSevenCharacterCodes() {
        Set<String> seen = new HashSet<>();
        for (long id = 0; id < 50_000; id++) {
            String code = codes.encode(id);
            assertThat(code).matches("[0-9A-Za-z]{7}");
            assertThat(seen.add(code)).as("duplicate for id %d", id).isTrue();
        }
    }

    @Test
    void codesDependOnTheSecret() {
        assertThat(codes.encode(1)).isEqualTo(codes.encode(1))
                .isNotEqualTo(new ShortCodes("other-secret").encode(1));
    }

    @Test
    void coversTheWholeRangeAndRejectsIdsOutsideIt() {
        assertThat(ShortCodes.CAPACITY).isEqualTo((long) Math.pow(62, ShortCodes.LENGTH));
        assertThat(codes.encode(ShortCodes.CAPACITY - 1)).hasSize(7);
        assertThatThrownBy(() -> codes.encode(ShortCodes.CAPACITY)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> codes.encode(-1)).isInstanceOf(IllegalArgumentException.class);
    }
}
