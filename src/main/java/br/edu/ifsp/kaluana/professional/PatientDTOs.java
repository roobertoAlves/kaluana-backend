package br.edu.ifsp.kaluana.professional;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import br.edu.ifsp.kaluana.pairing.LinkPermissionsDTO;

public final class PatientDTOs {

    private PatientDTOs() {
    }

    /**
     * Alertas factuais, só com o que o paciente autorizou (campo não autorizado vem nulo).
     * blocked = menor de 12 anos sem consentimento do responsável legal: nenhum dado é mostrado.
     */
    public record PatientItem(
            UUID patientId,
            String name,
            String avatarUrl,
            boolean blocked,
            LinkPermissionsDTO permissions,
            LocalDate lastCheckInDay,
            Long daysWithoutCheckIn,
            Integer agendaItems,
            java.time.OffsetDateTime nextAppointment) {
    }

    public record PatientPage(List<PatientItem> items, int page, int size, long total) {
    }

    public record CheckInsSummary(long count) {
    }

    public record TasksSummary(long completed, long open, long postponed) {
    }

    public record UsageSummary(long focusDone, long focusCanceled, long relax, long sleep, long guideSessions,
            long dayReviews, long remindersActive) {
    }

    public record PatientSummary(
            String patientName,
            LocalDate from,
            LocalDate to,
            String disclaimer,
            CheckInsSummary checkIns,
            TasksSummary tasks,
            UsageSummary usage) {
    }
}
