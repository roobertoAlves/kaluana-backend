package br.edu.ifsp.kaluana.professional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import br.edu.ifsp.kaluana.access.AccessAction;
import br.edu.ifsp.kaluana.access.AccessLogService;
import br.edu.ifsp.kaluana.ambient.AmbientMode;
import br.edu.ifsp.kaluana.ambient.AmbientSessionRepository;
import br.edu.ifsp.kaluana.checkin.CheckInRepository;
import br.edu.ifsp.kaluana.guardian.MinorConsentService;
import br.edu.ifsp.kaluana.guide.GuideSessionRepository;
import br.edu.ifsp.kaluana.pairing.LinkPermissionsDTO;
import br.edu.ifsp.kaluana.pairing.ResponsibleLink;
import br.edu.ifsp.kaluana.pairing.ResponsibleLinkRepository;
import br.edu.ifsp.kaluana.professional.PatientDTOs.CheckInsSummary;
import br.edu.ifsp.kaluana.professional.PatientDTOs.PatientItem;
import br.edu.ifsp.kaluana.professional.PatientDTOs.PatientPage;
import br.edu.ifsp.kaluana.professional.PatientDTOs.PatientSummary;
import br.edu.ifsp.kaluana.professional.PatientDTOs.TasksSummary;
import br.edu.ifsp.kaluana.professional.PatientDTOs.UsageSummary;
import br.edu.ifsp.kaluana.reminder.ReminderRepository;
import br.edu.ifsp.kaluana.report.ReportService;
import br.edu.ifsp.kaluana.review.DayReviewRepository;
import br.edu.ifsp.kaluana.task.TaskRepository;
import br.edu.ifsp.kaluana.task.TaskStatus;
import br.edu.ifsp.kaluana.timer.TimerSessionRepository;
import br.edu.ifsp.kaluana.timer.TimerSessionStatus;
import br.edu.ifsp.kaluana.user.User;
import br.edu.ifsp.kaluana.user.UserRepository;
import br.edu.ifsp.kaluana.pairing.PairingService;

@Service
public class ProfessionalService {

    public static final int MAX_PAGE_SIZE = 50;
    private static final int MAX_PERIOD_DAYS = 366;

    private final ResponsibleLinkRepository links;
    private final PairingService pairingService;
    private final UserRepository users;
    private final MinorConsentService minorConsent;
    private final AccessLogService accessLog;
    private final CheckInRepository checkIns;
    private final TaskRepository tasks;
    private final TimerSessionRepository timers;
    private final AmbientSessionRepository ambient;
    private final GuideSessionRepository guides;
    private final DayReviewRepository reviews;
    private final ReminderRepository reminders;
    private final br.edu.ifsp.kaluana.appointment.AppointmentRepository appointments;
    private final br.edu.ifsp.kaluana.appointment.AppointmentItemRepository appointmentItems;
    private final Clock clock;

    public ProfessionalService(
            ResponsibleLinkRepository links,
            PairingService pairingService,
            UserRepository users,
            MinorConsentService minorConsent,
            AccessLogService accessLog,
            CheckInRepository checkIns,
            TaskRepository tasks,
            TimerSessionRepository timers,
            AmbientSessionRepository ambient,
            GuideSessionRepository guides,
            DayReviewRepository reviews,
            ReminderRepository reminders,
            br.edu.ifsp.kaluana.appointment.AppointmentRepository appointments,
            br.edu.ifsp.kaluana.appointment.AppointmentItemRepository appointmentItems,
            Clock clock) {
        this.links = links;
        this.pairingService = pairingService;
        this.users = users;
        this.minorConsent = minorConsent;
        this.accessLog = accessLog;
        this.checkIns = checkIns;
        this.tasks = tasks;
        this.timers = timers;
        this.ambient = ambient;
        this.guides = guides;
        this.reviews = reviews;
        this.reminders = reminders;
        this.appointments = appointments;
        this.appointmentItems = appointmentItems;
        this.clock = clock;
    }

    @Transactional
    public PatientPage patients(UUID professionalId, int page, int size) {
        if (page < 0 || size < 1 || size > MAX_PAGE_SIZE) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Use página a partir de 0 e tamanho de 1 a " + MAX_PAGE_SIZE + ".");
        }
        List<ResponsibleLink> mine = links.findAllInvolving(professionalId).stream()
                .filter(link -> link.getResponsibleId().equals(professionalId))
                .toList();
        Map<UUID, User> patients = users.findAllById(mine.stream().map(ResponsibleLink::getPrimaryUserId).toList()).stream()
                .collect(Collectors.toMap(User::getId, Function.identity()));

        List<ResponsibleLink> ordered = mine.stream()
                .filter(link -> patients.containsKey(link.getPrimaryUserId()))
                .sorted(Comparator.comparing(link -> patients.get(link.getPrimaryUserId()).getName(), String.CASE_INSENSITIVE_ORDER))
                .toList();
        List<PatientItem> items = ordered.stream()
                .skip((long) page * size)
                .limit(size)
                .map(link -> item(professionalId, link, patients.get(link.getPrimaryUserId())))
                .toList();
        return new PatientPage(items, page, size, ordered.size());
    }

    @Transactional
    public PatientSummary summary(UUID professionalId, UUID patientId, LocalDate from, LocalDate to) {
        validateRange(from, to);
        ResponsibleLink link = pairingService.findSharingLink(professionalId, patientId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN, "Você não tem acesso a este paciente."));
        if (!link.isShareReports()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "A pessoa ainda não liberou relatórios para você.");
        }
        User patient = users.findById(patientId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Paciente não encontrado."));

        ZoneId zone = clock.getZone();
        OffsetDateTime start = from.atStartOfDay(zone).toOffsetDateTime();
        OffsetDateTime end = to.plusDays(1).atStartOfDay(zone).toOffsetDateTime();

        CheckInsSummary checkInsSummary = link.isShareCheckIns()
                ? new CheckInsSummary(checkIns.countByUserIdAndDayBetween(patientId, from, to)) : null;
        TasksSummary tasksSummary = link.isShareTasks()
                ? new TasksSummary(
                        tasks.countByUserIdAndStatusAndCompletedAtGreaterThanEqualAndCompletedAtLessThan(patientId, TaskStatus.DONE, start, end),
                        tasks.countByUserIdAndStatus(patientId, TaskStatus.TODO),
                        reviews.sumMovedTomorrow(patientId, from, to))
                : null;
        UsageSummary usageSummary = link.isShareUsage()
                ? new UsageSummary(
                        timers.countByUserIdAndStatusAndFinishedAtGreaterThanEqualAndFinishedAtLessThan(patientId, TimerSessionStatus.DONE, start, end),
                        timers.countByUserIdAndStatusAndFinishedAtGreaterThanEqualAndFinishedAtLessThan(patientId, TimerSessionStatus.CANCELED, start, end),
                        ambient.countByUserIdAndModeAndFinishedAtGreaterThanEqualAndFinishedAtLessThan(patientId, AmbientMode.RELAX, start, end),
                        ambient.countByUserIdAndModeAndFinishedAtGreaterThanEqualAndFinishedAtLessThan(patientId, AmbientMode.SLEEP, start, end),
                        guides.countByUserIdAndFinishedAtGreaterThanEqualAndFinishedAtLessThan(patientId, start, end),
                        reviews.countByUserIdAndReviewDateBetween(patientId, from, to),
                        reminders.countByUserIdAndEnabledTrue(patientId))
                : null;

        accessLog.record(patientId, professionalId, AccessAction.VIEW_SUMMARY, (int) (to.toEpochDay() - from.toEpochDay() + 1));
        return new PatientSummary(patient.getName(), from, to, ReportService.DISCLAIMER, checkInsSummary, tasksSummary, usageSummary);
    }

    private PatientItem item(UUID professionalId, ResponsibleLink link, User patient) {
        accessLog.record(patient.getId(), professionalId, AccessAction.VIEW_PATIENTS, 1);
        LinkPermissionsDTO permissions = LinkPermissionsDTO.from(link);
        String avatarUrl = patient.getAvatarPath() == null ? null
                : "/api/users/" + patient.getId() + "/avatar?v=" + patient.getAvatarUpdatedAt().toInstant().toEpochMilli();
        if (!minorConsent.sharingAllowed(patient)) {
            return new PatientItem(patient.getId(), patient.getName(), avatarUrl, true, permissions, null, null, null, null);
        }
        var last = link.isShareCheckIns() ? checkIns.findFirstByUserIdOrderByDayDesc(patient.getId()).orElse(null) : null;
        LocalDate today = LocalDate.now(clock);
        Long daysWithout = !link.isShareCheckIns() ? null
                : last == null ? null : ChronoUnit.DAYS.between(last.getDay(), today);
        OffsetDateTime nextAt = null;
        Integer agendaItems = null;
        if (link.isShareAppointments()) {
            var next = appointments.findFirstByUserIdAndScheduledAtGreaterThanEqualOrderByScheduledAtAsc(
                    patient.getId(), OffsetDateTime.now(clock)).orElse(null);
            if (next != null) {
                nextAt = next.getScheduledAt();
                agendaItems = (int) appointmentItems.countByAppointmentId(next.getId());
            }
        }
        return new PatientItem(patient.getId(), patient.getName(), avatarUrl, false, permissions,
                last == null ? null : last.getDay(), daysWithout, agendaItems, nextAt);
    }

    private static void validateRange(LocalDate from, LocalDate to) {
        if (from == null || to == null || to.isBefore(from)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Informe o período: a data final não pode ser antes da inicial.");
        }
        if (to.toEpochDay() - from.toEpochDay() + 1 > MAX_PERIOD_DAYS) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "O período pode ter no máximo 366 dias.");
        }
    }
}
