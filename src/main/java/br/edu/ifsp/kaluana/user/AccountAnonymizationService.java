package br.edu.ifsp.kaluana.user;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Anonimiza as contas excluídas há mais de N dias (ANONYMIZE_AFTER_DAYS, padrão 30):
 * apaga nome, e-mail, apelido e foto e troca os textos livres por um marcador.
 * As linhas continuam no banco, sem dado pessoal, para manter a integridade e as estatísticas.
 */
@Service
public class AccountAnonymizationService {

    static final String REMOVED = "[removido]";
    private static final Logger log = LoggerFactory.getLogger(AccountAnonymizationService.class);

    private final JdbcTemplate jdbc;
    private final Clock clock;
    private final int afterDays;
    private final AvatarService avatarService;

    public AccountAnonymizationService(
            JdbcTemplate jdbc,
            Clock clock,
            @Value("${ANONYMIZE_AFTER_DAYS:30}") int afterDays,
            AvatarService avatarService) {
        this.jdbc = jdbc;
        this.clock = clock;
        this.avatarService = avatarService;
        this.afterDays = afterDays;
    }

    @Scheduled(cron = "${ANONYMIZE_CRON:0 30 3 * * *}")
    public void runDaily() {
        int total = anonymizeDue();
        if (total > 0) {
            log.info("Contas anonimizadas: {}", total);
        }
    }

    @Transactional
    public int anonymizeDue() {
        OffsetDateTime now = OffsetDateTime.now(clock);
        List<UUID> ids = jdbc.queryForList(
                "SELECT id FROM users WHERE deleted_at IS NOT NULL AND anonymized_at IS NULL AND deleted_at < ?",
                UUID.class, now.minusDays(afterDays));
        ids.forEach(id -> anonymize(id, now));
        return ids.size();
    }

    private void anonymize(UUID userId, OffsetDateTime now) {
        List<String> avatars = jdbc.queryForList("SELECT avatar_path FROM users WHERE id = ? AND avatar_path IS NOT NULL",
                String.class, userId);
        jdbc.update("""
                UPDATE users SET name = 'Conta excluída', email = id || '@anonimizado.invalid',
                       nickname = NULL, avatar_color = NULL, avatar_path = NULL, avatar_updated_at = NULL,
                       birth_date = NULL, hash_password = '!', anonymized_at = ?
                WHERE id = ?""", now, userId);
        avatars.forEach(avatarService::purge);
        jdbc.update("UPDATE task_steps SET text = ? WHERE task_id IN (SELECT id FROM tasks WHERE user_id = ?)", REMOVED, userId);
        jdbc.update("UPDATE tasks SET title = ? WHERE user_id = ?", REMOVED, userId);
        jdbc.update("UPDATE life_events SET note = NULL WHERE user_id = ?", userId);
        jdbc.update("UPDATE reminders SET title = ? WHERE user_id = ?", REMOVED, userId);
        jdbc.update("UPDATE trusted_contacts SET name = ?, contact_value = ? WHERE user_id = ?", REMOVED, REMOVED, userId);
        jdbc.update("UPDATE appointment_items SET text = ? WHERE appointment_id IN (SELECT id FROM appointments WHERE user_id = ?)", REMOVED, userId);
        jdbc.update("UPDATE appointments SET title = ?, professional_name = NULL, location = NULL WHERE user_id = ?", REMOVED, userId);
        jdbc.update("UPDATE timer_sessions SET task = ? WHERE user_id = ?", REMOVED, userId);
        jdbc.update("UPDATE day_plans SET note = NULL WHERE user_id = ?", userId);
        jdbc.update("UPDATE day_plan_blocks SET title = ? WHERE plan_id IN (SELECT id FROM day_plans WHERE user_id = ?)", REMOVED, userId);
        jdbc.update("UPDATE day_plan_unscheduled SET title = ? WHERE plan_id IN (SELECT id FROM day_plans WHERE user_id = ?)", REMOVED, userId);
    }
}
