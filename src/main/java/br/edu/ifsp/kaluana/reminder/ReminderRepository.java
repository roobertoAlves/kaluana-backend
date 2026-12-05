package br.edu.ifsp.kaluana.reminder;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ReminderRepository extends JpaRepository<Reminder, UUID> {

    List<Reminder> findByUserIdOrderByTimeAsc(UUID userId);

    long countByUserIdAndEnabledTrue(UUID userId);

    Optional<Reminder> findByIdAndUserId(UUID id, UUID userId);
}
