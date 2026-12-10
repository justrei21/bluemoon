package vn.bluemoon.audit;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.persistence.EntityManager;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import vn.bluemoon.audit.entity.AuditLog;
import vn.bluemoon.audit.repository.AuditLogRepository;
import vn.bluemoon.audit.service.AuditLogService;
import vn.bluemoon.support.AbstractIntegrationTest;
import vn.bluemoon.user.entity.User;
import vn.bluemoon.user.entity.UserRole;
import vn.bluemoon.user.entity.UserStatus;
import vn.bluemoon.user.repository.UserRepository;

@Transactional
class AuditLogServiceIT extends AbstractIntegrationTest {

        @Autowired
        private EntityManager entityManager;
        @Autowired
        private JdbcTemplate jdbcTemplate;
        @Autowired
        private UserRepository userRepository;
        @Autowired
        private AuditLogRepository auditLogRepository;
        @Autowired
        private AuditLogService auditLogService;

        @Test
        void log_withActorAndNestedSecrets_persistsActorAndStripsSensitiveValuesInDbJson() {
                User actor = new User();
                actor.setUsername("TST-audit-actor");
                actor.setPasswordHash("$2a$10$dummyhashfortestingonly000000000000000000000000000000");
                actor.setFullName("TST Audit Admin");
                actor.setEmail("tst-audit-actor@bluemoon.local");
                actor.setPhone("0900000055");
                actor.setRole(UserRole.ADMIN);
                actor.setStatus(UserStatus.ACTIVE);
                actor.setTokenVersion(0);
                actor = userRepository.save(actor);
                entityManager.flush();
                entityManager.clear();

                Map<String, Object> nested = new LinkedHashMap<>();
                nested.put("unitPrice", 10000);
                nested.put("PASSWORD", "NestedRawSecret-1");
                nested.put("access_token", "NestedAccessSecret-2");

                Map<String, Object> listEntry = new LinkedHashMap<>();
                listEntry.put("code", "TST-06-01");
                listEntry.put("refreshToken", "ListRefreshSecret-3");

                List<Object> items = new ArrayList<>();
                items.add(listEntry);
                items.add(null);

                Map<String, Object> detail = new LinkedHashMap<>();
                detail.put("reason", "TST fee update");
                detail.put("optionalNote", null);
                detail.put("password", "TopRawSecret-4");
                detail.put("passwordHash", "$2a$10$HashSecret-5");
                detail.put("token", "TopTokenSecret-6");
                detail.put("accessToken", "TopAccessSecret-7");
                detail.put("refreshToken", "TopRefreshSecret-8");
                detail.put("secret", "TopSecretVal-9");
                detail.put("Authorization", "Bearer AuthHeaderSecret-10");
                detail.put("nested", nested);
                detail.put("items", items);

                Long auditId = auditLogService.log(
                                actor.getId(), "TST_UPDATE_FEE_RATE", "FEE_RATE", 77L, detail);
                entityManager.flush();
                entityManager.clear();

                Map<String, Object> row = jdbcTemplate.queryForMap(
                                "SELECT actor_user_id, action, entity_type, entity_id, CAST(detail AS CHAR) AS detail_json "
                                                + "FROM audit_logs WHERE id = ?",
                                auditId);

                assertThat(((Number) row.get("actor_user_id")).longValue()).isEqualTo(actor.getId());
                assertThat(row.get("action")).isEqualTo("TST_UPDATE_FEE_RATE");
                assertThat(row.get("entity_type")).isEqualTo("FEE_RATE");
                assertThat(((Number) row.get("entity_id")).longValue()).isEqualTo(77L);

                String rawJson = (String) row.get("detail_json");
                assertThat(rawJson)
                                .isNotBlank()
                                .contains("TST fee update")
                                .contains("TST-06-01")
                                .contains("unitPrice")
                                .doesNotContain("Secret-")
                                .doesNotContain("password")
                                .doesNotContain("PASSWORD")
                                .doesNotContain("passwordHash")
                                .doesNotContain("accessToken")
                                .doesNotContain("access_token")
                                .doesNotContain("refreshToken")
                                .doesNotContain("Authorization")
                                .doesNotContain("Bearer");

                AuditLog reloaded = auditLogRepository.findById(auditId).orElseThrow();
                assertThat(reloaded.getDetail())
                                .containsOnlyKeys("reason", "optionalNote", "nested", "items")
                                .containsEntry("reason", "TST fee update")
                                .containsEntry("optionalNote", null);
        }

        @Test
        void log_withNullActorAndNullDetail_persistsNullColumnsInDb() {
                Long auditId = auditLogService.log((Long) null, "TST_SYSTEM_JOB", "COLLECTION_PERIOD", 12L, null);
                entityManager.flush();
                entityManager.clear();

                Map<String, Object> row = jdbcTemplate.queryForMap(
                                "SELECT actor_user_id, action, entity_type, entity_id, detail FROM audit_logs WHERE id = ?",
                                auditId);

                assertThat(row.get("actor_user_id")).isNull();
                assertThat(row.get("action")).isEqualTo("TST_SYSTEM_JOB");
                assertThat(row.get("entity_type")).isEqualTo("COLLECTION_PERIOD");
                assertThat(((Number) row.get("entity_id")).longValue()).isEqualTo(12L);
                assertThat(row.get("detail")).isNull();

                AuditLog reloaded = auditLogRepository.findById(auditId).orElseThrow();
                assertThat(reloaded.getActorUser()).isNull();
                assertThat(reloaded.getDetail()).isNull();
        }
}
