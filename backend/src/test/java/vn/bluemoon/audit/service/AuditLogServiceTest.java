package vn.bluemoon.audit.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class AuditLogServiceTest {

    @Test
    void sanitizeDetail_stripsSensitiveKeysRecursivelyAndPreservesNullValuesWithoutMutatingInput() {
        Map<String, Object> deepNested = new LinkedHashMap<>();
        deepNested.put("safeFlag", true);
        deepNested.put("Refresh_Token", "secret-deep-refresh");
        deepNested.put("jwtSecret", "secret-jwt");

        Map<String, Object> nested = new LinkedHashMap<>();
        nested.put("code", "TST-06-01");
        nested.put("nullableField", null);
        nested.put("PASSWORD", "secret-nested-pw");
        nested.put("Authorization", "Bearer secret-auth");
        nested.put("deep", deepNested);

        Map<String, Object> listItem = new LinkedHashMap<>();
        listItem.put("label", "ok");
        listItem.put("accessToken", "secret-list-access");

        List<Object> items = new ArrayList<>();
        items.add(listItem);
        items.add(null);

        Map<String, Object> input = new LinkedHashMap<>();
        input.put("reason", "TST test");
        input.put("optionalNote", null);
        input.put("password", "secret-pw");
        input.put("passwordHash", "$2a$10$secret-hash");
        input.put("token", "secret-tok");
        input.put("accessToken", "secret-acc");
        input.put("refreshToken", "secret-ref");
        input.put("secret", "secret-val");
        input.put("authorization", "Bearer secret-header");
        input.put("nested", nested);
        input.put("items", items);

        Map<String, Object> sanitized = AuditLogService.sanitizeDetail(input);

        assertThat(input).containsKey("password");
        assertThat(sanitized)
                .containsOnlyKeys("reason", "optionalNote", "nested", "items")
                .containsEntry("reason", "TST test")
                .containsEntry("optionalNote", null);

        @SuppressWarnings("unchecked")
        Map<String, Object> sanitizedNested = (Map<String, Object>) sanitized.get("nested");
        assertThat(sanitizedNested)
                .containsOnlyKeys("code", "nullableField", "deep")
                .containsEntry("code", "TST-06-01")
                .containsEntry("nullableField", null);

        @SuppressWarnings("unchecked")
        Map<String, Object> sanitizedDeep = (Map<String, Object>) sanitizedNested.get("deep");
        assertThat(sanitizedDeep).containsOnlyKeys("safeFlag").containsEntry("safeFlag", true);

        @SuppressWarnings("unchecked")
        List<Object> sanitizedItems = (List<Object>) sanitized.get("items");
        assertThat(sanitizedItems).hasSize(2);
        assertThat(sanitizedItems.get(1)).isNull();
        @SuppressWarnings("unchecked")
        Map<String, Object> sanitizedListItem = (Map<String, Object>) sanitizedItems.get(0);
        assertThat(sanitizedListItem).containsOnlyKeys("label").containsEntry("label", "ok");
    }

    @Test
    void sanitizeDetail_returnsNullWhenInputIsNull() {
        assertThat(AuditLogService.sanitizeDetail(null)).isNull();
    }

    @Test
    void log_rejectsBlankActionOrEntityType() {
        AuditLogService service = new AuditLogService(null, null);

        assertThatThrownBy(() -> service.log(1L, " ", "HOUSEHOLD", 1L, null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("action");

        assertThatThrownBy(() -> service.log(1L, "CREATE", "", 1L, null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("entityType");
    }
}
