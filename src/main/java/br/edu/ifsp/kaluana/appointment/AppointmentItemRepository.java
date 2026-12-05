package br.edu.ifsp.kaluana.appointment;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AppointmentItemRepository extends JpaRepository<AppointmentItem, UUID> {

    List<AppointmentItem> findByAppointmentIdOrderByCreatedAtAsc(UUID appointmentId);

    Optional<AppointmentItem> findByIdAndAppointmentId(UUID id, UUID appointmentId);

    long countByAppointmentId(UUID appointmentId);

    @Query("select count(i) from AppointmentItem i where i.appointmentId = :id and i.done = false")
    long countOpenByAppointmentId(@Param("id") UUID appointmentId);

    interface Counts {
        UUID getAppointmentId();

        long getTotal();

        long getDone();
    }

    @Query("""
            select i.appointmentId as appointmentId, count(i) as total,
                   sum(case when i.done = true then 1 else 0 end) as done
            from AppointmentItem i where i.appointmentId in :ids group by i.appointmentId
            """)
    List<Counts> countsFor(@Param("ids") Collection<UUID> ids);
}
