package br.edu.ifsp.kaluana.responsible;

import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.edu.ifsp.kaluana.access.AccessAction;
import br.edu.ifsp.kaluana.access.AccessLogService;
import br.edu.ifsp.kaluana.checkin.CheckInRepository;
import br.edu.ifsp.kaluana.guardian.MinorConsentService;
import br.edu.ifsp.kaluana.pairing.LinkPermissionsDTO;
import br.edu.ifsp.kaluana.pairing.ResponsibleLink;
import br.edu.ifsp.kaluana.pairing.ResponsibleLinkRepository;
import br.edu.ifsp.kaluana.task.TaskRepository;
import br.edu.ifsp.kaluana.task.TaskStatus;
import br.edu.ifsp.kaluana.timer.TimerSessionRepository;
import br.edu.ifsp.kaluana.timer.TimerSessionStatus;
import br.edu.ifsp.kaluana.user.User;
import br.edu.ifsp.kaluana.user.UserRepository;

/** Resumo de hoje por dependente, só com os campos que cada um autorizou. */
@Service
public class DependentsService {

    public record Today(Short checkInLevel, Long tasksDone, Long tasksOpen, Long focusSessions) {
    }

    public record Dependent(UUID id, String name, String avatarUrl, boolean blocked, LinkPermissionsDTO permissions, Today today) {
    }

    private final ResponsibleLinkRepository links;
    private final UserRepository users;
    private final MinorConsentService minorConsent;
    private final AccessLogService accessLog;
    private final CheckInRepository checkIns;
    private final TaskRepository tasks;
    private final TimerSessionRepository timers;
    private final Clock clock;

    public DependentsService(ResponsibleLinkRepository links, UserRepository users, MinorConsentService minorConsent,
            AccessLogService accessLog, CheckInRepository checkIns, TaskRepository tasks, TimerSessionRepository timers, Clock clock) {
        this.links = links;
        this.users = users;
        this.minorConsent = minorConsent;
        this.accessLog = accessLog;
        this.checkIns = checkIns;
        this.tasks = tasks;
        this.timers = timers;
        this.clock = clock;
    }

    @Transactional
    public List<Dependent> list(UUID responsibleId) {
        List<ResponsibleLink> mine = links.findAllInvolving(responsibleId).stream()
                .filter(link -> link.getResponsibleId().equals(responsibleId))
                .toList();
        Map<UUID, User> dependents = users.findAllById(mine.stream().map(ResponsibleLink::getPrimaryUserId).toList()).stream()
                .collect(Collectors.toMap(User::getId, Function.identity()));
        LocalDate today = LocalDate.now(clock);
        ZoneId zone = clock.getZone();
        OffsetDateTime start = today.atStartOfDay(zone).toOffsetDateTime();
        OffsetDateTime end = today.plusDays(1).atStartOfDay(zone).toOffsetDateTime();

        return mine.stream()
                .filter(link -> dependents.containsKey(link.getPrimaryUserId()))
                .sorted(Comparator.comparing(link -> dependents.get(link.getPrimaryUserId()).getName(), String.CASE_INSENSITIVE_ORDER))
                .map(link -> {
                    User person = dependents.get(link.getPrimaryUserId());
                    accessLog.record(person.getId(), responsibleId, AccessAction.VIEW_DEPENDENTS, 1);
                    String avatarUrl = person.getAvatarPath() == null ? null
                            : "/api/users/" + person.getId() + "/avatar?v=" + person.getAvatarUpdatedAt().toInstant().toEpochMilli();
                    LinkPermissionsDTO permissions = LinkPermissionsDTO.from(link);
                    if (!minorConsent.sharingAllowed(person)) {
                        return new Dependent(person.getId(), person.getName(), avatarUrl, true, permissions, null);
                    }
                    UUID id = person.getId();
                    Short level = link.isShareCheckIns()
                            ? checkIns.findByUserIdAndDay(id, today).map(c -> (short) c.getLevel()).orElse(null) : null;
                    Long done = link.isShareTasks()
                            ? tasks.countByUserIdAndStatusAndCompletedAtGreaterThanEqualAndCompletedAtLessThan(id, TaskStatus.DONE, start, end) : null;
                    Long open = link.isShareTasks() ? tasks.countByUserIdAndStatus(id, TaskStatus.TODO) : null;
                    Long focus = link.isShareUsage()
                            ? timers.countByUserIdAndStatusAndFinishedAtGreaterThanEqualAndFinishedAtLessThan(id, TimerSessionStatus.DONE, start, end) : null;
                    return new Dependent(id, person.getName(), avatarUrl, false, permissions, new Today(level, done, open, focus));
                })
                .toList();
    }
}
