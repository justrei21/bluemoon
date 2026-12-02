package vn.bluemoon.common.dto;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

class PageResponseTest {

    @Test
    void fromSpringPage_mapsFieldsAndMakesItemsImmutable() {
        Page<String> springPage = new PageImpl<>(
                List.of("T06-01", "T06-02"),
                PageRequest.of(1, 20),
                42L);

        PageResponse<String> response = PageResponse.from(springPage);

        assertThat(response.items()).containsExactly("T06-01", "T06-02");
        assertThat(response.page()).isEqualTo(1);
        assertThat(response.size()).isEqualTo(20);
        assertThat(response.totalItems()).isEqualTo(42L);
        assertThat(response.totalPages()).isEqualTo(3);
        assertThatThrownBy(() -> response.items().add("T06-03"))
                .isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void fromSpringPageWithMapper_transformsItems() {
        Page<Integer> springPage = new PageImpl<>(
                List.of(1, 2),
                PageRequest.of(0, 10),
                2L);

        PageResponse<String> response = PageResponse.from(springPage, n -> "Floor-" + n);

        assertThat(response.items()).containsExactly("Floor-1", "Floor-2");
        assertThat(response.page()).isZero();
        assertThat(response.size()).isEqualTo(10);
        assertThat(response.totalItems()).isEqualTo(2L);
        assertThat(response.totalPages()).isEqualTo(1);
    }

    @Test
    void compactConstructor_normalizesNullItemsAndAcceptsSizeBoundaries() {
        PageResponse<String> minSize = new PageResponse<>(null, 0, 1, 0L, 0);
        PageResponse<String> maxSize = new PageResponse<>(List.of("ok"), 0, 100, 1L, 1);

        assertThat(minSize.items()).isEmpty();
        assertThat(minSize.size()).isEqualTo(1);
        assertThat(maxSize.size()).isEqualTo(100);
    }

    @Test
    void compactConstructor_rejectsInvalidBounds() {
        assertThatThrownBy(() -> new PageResponse<>(List.of(), -1, 20, 0L, 0))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("page");

        assertThatThrownBy(() -> new PageResponse<>(List.of(), 0, 0, 0L, 0))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("size");

        assertThatThrownBy(() -> new PageResponse<>(List.of(), 0, 101, 0L, 0))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("size");

        assertThatThrownBy(() -> new PageResponse<>(List.of(), 0, 20, -1L, 0))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("totalItems");

        assertThatThrownBy(() -> new PageResponse<>(List.of(), 0, 20, 0L, -1))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("totalPages");
    }

    @Test
    void apiEnvelopes_enforceContractDefaults() {
        ApiResponse<String> ok = ApiResponse.ok("payload", "done");
        ApiErrorResponse forcedFalse = new ApiErrorResponse(
                true,
                new ErrorBody("BAD_REQUEST", "bad", null),
                Instant.parse("2026-12-01T00:00:00Z"));

        assertThat(ok.success()).isTrue();
        assertThat(ok.data()).isEqualTo("payload");
        assertThat(ok.message()).isEqualTo("done");
        assertThat(forcedFalse.success()).isFalse();
        assertThat(forcedFalse.error().fields()).isEmpty();
    }
}
