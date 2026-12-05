package br.edu.ifsp.kaluana.appointment;

import java.time.Clock;
import java.time.OffsetDateTime;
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
import br.edu.ifsp.kaluana.appointment.AppointmentDTOs.Agreement;
import br.edu.ifsp.kaluana.appointment.AppointmentDTOs.AgreementsRequest;
import br.edu.ifsp.kaluana.appointment.AppointmentDTOs.AppointmentRequest;
import br.edu.ifsp.kaluana.appointment.AppointmentDTOs.AppointmentResponse;
import br.edu.ifsp.kaluana.appointment.AppointmentDTOs.ItemRequest;
import br.edu.ifsp.kaluana.appointment.AppointmentDTOs.ItemResponse;
import br.edu.ifsp.kaluana.pairing.PairingService;
import br.edu.ifsp.kaluana.pairing.ResponsibleLink;
import br.edu.ifsp.kaluana.task.Task;
import br.edu.ifsp.kaluana.task.TaskPriority;
import br.edu.ifsp.kaluana.task.TaskRepository;
import br.edu.ifsp.kaluana.task.TaskResponseDTO;

@Service
public class AppointmentService {

    public static final int MAX_ITEMS = 100;

    private final AppointmentRepository appointments;
    private final AppointmentItemRepository items;
    private final TaskRepository tasks;
    private final PairingService pairingService;
    private final AccessLogService accessLog;
    private final Clock clock;

    public AppointmentService(AppointmentRepository appointments, AppointmentItemRepository items, TaskRepository tasks,
            PairingService pairingService, AccessLogService accessLog, Clock clock) {
        this.appointments = appointments;
        this.items = items;
        this.tasks = tasks;
        this.pairingService = pairingService;
        this.accessLog = accessLog;
        this.clock = clock;
    }

    /** Consultas de hoje em diante (o app mostra as passadas pelo histórico de combinados). */
    @Transactional(readOnly = true)
    public List<AppointmentResponse> upcoming(UUID userId) {
        OffsetDateTime from = OffsetDateTime.now(clock).minusDays(30);
        return summarize(appointments.findTop200ByUserIdAndScheduledAtGreaterThanEqualOrderByScheduledAtAsc(userId, from));
    }

    @Transactional(readOnly = true)
    public AppointmentResponse get(UUID userId, UUID appointmentId) {
        Appointment appointment = findOwned(userId, appointmentId);
        return withItems(appointment, items.findByAppointmentIdOrderByCreatedAtAsc(appointmentId));
    }

    @Transactional
    public AppointmentResponse create(UUID userId, AppointmentRequest request) {
        Appointment appointment = new Appointment(userId);
        describe(appointment, request);
        return summarize(List.of(appointments.save(appointment))).get(0);
    }

    @Transactional
    public AppointmentResponse update(UUID userId, UUID appointmentId, AppointmentRequest request) {
        Appointment appointment = findOwned(userId, appointmentId);
        describe(appointment, request);
        return summarize(List.of(appointment)).get(0);
    }

    @Transactional
    public void delete(UUID userId, UUID appointmentId) {
        Appointment appointment = findOwned(userId, appointmentId);
        items.findByAppointmentIdOrderByCreatedAtAsc(appointmentId).forEach(AppointmentItem::markDeleted);
        appointment.markDeleted();
    }

    /** A pauta fica salva na consulta; quem a pessoa autorizou (permissão "consultas") passa a vê-la. Texto vazio apaga. */
    @Transactional
    public AppointmentResponse shareAgenda(UUID userId, UUID appointmentId, String text) {
        Appointment appointment = findOwned(userId, appointmentId);
        appointment.shareAgenda(blankToNull(text));
        return withItems(appointment, items.findByAppointmentIdOrderByCreatedAtAsc(appointmentId));
    }

    @Transactional
    public ItemResponse addItem(UUID userId, UUID appointmentId, ItemRequest request) {
        return addItem(userId, appointmentId, request.text(), ItemOrigin.USER, request.done());
    }

    /** Usado também pela IA, depois que o usuário aceita a sugestão. */
    @Transactional
    public ItemResponse addItem(UUID userId, UUID appointmentId, String text, ItemOrigin origin, boolean done) {
        findOwned(userId, appointmentId);
        if (items.countByAppointmentId(appointmentId) >= MAX_ITEMS) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Uma consulta pode ter até " + MAX_ITEMS + " itens.");
        }
        AppointmentItem item = new AppointmentItem(appointmentId, text.trim(), origin);
        item.update(text.trim(), done);
        return ItemResponse.from(items.save(item));
    }

    @Transactional
    public ItemResponse updateItem(UUID userId, UUID appointmentId, UUID itemId, ItemRequest request) {
        findOwned(userId, appointmentId);
        AppointmentItem item = findItem(appointmentId, itemId);
        item.update(request.text().trim(), request.done());
        return ItemResponse.from(item);
    }

    @Transactional
    public void deleteItem(UUID userId, UUID appointmentId, UUID itemId) {
        findOwned(userId, appointmentId);
        findItem(appointmentId, itemId).markDeleted();
    }

    /** Cada combinado vira uma tarefa ligada à consulta. */
    @Transactional
    public List<TaskResponseDTO> createAgreements(UUID userId, UUID appointmentId, AgreementsRequest request) {
        findOwned(userId, appointmentId);
        return request.agreements().stream()
                .map(agreement -> toTask(userId, appointmentId, agreement))
                .map(TaskResponseDTO::from)
                .toList();
    }

    /** Consultas de uma pessoa vinculada, só se ela liberou "consultas" (e o titular não for menor sem consentimento). */
    @Transactional
    public List<AppointmentResponse> linked(UUID viewerId, UUID primaryUserId) {
        ResponsibleLink link = pairingService.findSharingLink(viewerId, primaryUserId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN, "Você não tem acesso a esta pessoa."));
        if (!link.isShareAppointments()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "A pessoa ainda não liberou as consultas para você.");
        }
        accessLog.record(primaryUserId, viewerId, AccessAction.VIEW_APPOINTMENTS, 1);
        OffsetDateTime from = OffsetDateTime.now(clock).minusDays(30);
        return appointments.findTop200ByUserIdAndScheduledAtGreaterThanEqualOrderByScheduledAtAsc(primaryUserId, from).stream()
                .map(a -> withItems(a, items.findByAppointmentIdOrderByCreatedAtAsc(a.getId())))
                .toList();
    }

    private Task toTask(UUID userId, UUID appointmentId, Agreement agreement) {
        Task task = Task.fromAppointment(userId, appointmentId);
        task.describe(agreement.text().trim(), TaskPriority.MEDIUM, null, agreement.dueDate());
        return tasks.save(task);
    }

    private void describe(Appointment appointment, AppointmentRequest request) {
        appointment.describe(request.title().trim(), blankToNull(request.professionalName()),
                blankToNull(request.location()), request.scheduledAt());
    }

    private List<AppointmentResponse> summarize(List<Appointment> list) {
        Map<UUID, AppointmentItemRepository.Counts> counts = list.isEmpty() ? Map.of()
                : items.countsFor(list.stream().map(Appointment::getId).toList()).stream()
                        .collect(Collectors.toMap(AppointmentItemRepository.Counts::getAppointmentId, Function.identity()));
        return list.stream().map(a -> {
            var c = counts.get(a.getId());
            return new AppointmentResponse(a.getId(), a.getTitle(), a.getProfessionalName(), a.getLocation(),
                    a.getScheduledAt(), c == null ? 0 : c.getTotal(), c == null ? 0 : c.getDone(), null, a.getAgendaText());
        }).toList();
    }

    private AppointmentResponse withItems(Appointment a, List<AppointmentItem> list) {
        List<ItemResponse> responses = list.stream().map(ItemResponse::from).toList();
        return new AppointmentResponse(a.getId(), a.getTitle(), a.getProfessionalName(), a.getLocation(), a.getScheduledAt(),
                responses.size(), responses.stream().filter(ItemResponse::done).count(), responses, a.getAgendaText());
    }

    private Appointment findOwned(UUID userId, UUID appointmentId) {
        return appointments.findByIdAndUserId(appointmentId, userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Consulta não encontrada."));
    }

    private AppointmentItem findItem(UUID appointmentId, UUID itemId) {
        return items.findByIdAndAppointmentId(itemId, appointmentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Item não encontrado."));
    }

    private static String blankToNull(String text) {
        return text == null || text.isBlank() ? null : text.trim();
    }
}
