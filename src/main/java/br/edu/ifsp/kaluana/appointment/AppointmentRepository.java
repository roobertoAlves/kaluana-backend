package br.edu.ifsp.kaluana.appointment;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface AppointmentRepository extends JpaRepository<Appointment, UUID> {

    Optional<Appointment> findByIdAndUserId(UUID id, UUID userId);

    List<Appointment> findTop200ByUserIdAndScheduledAtGreaterThanEqualOrderByScheduledAtAsc(UUID userId, OffsetDateTime from);

    Optional<Appointment> findFirstByUserIdAndScheduledAtGreaterThanEqualOrderByScheduledAtAsc(UUID userId, OffsetDateTime from);
}
