package br.edu.ifsp.kaluana.pairing;

import java.security.SecureRandom;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import br.edu.ifsp.kaluana.access.AccessSettingsService;
import br.edu.ifsp.kaluana.guardian.MinorConsentService;
import br.edu.ifsp.kaluana.user.User;
import br.edu.ifsp.kaluana.user.UserRole;
import br.edu.ifsp.kaluana.user.UserRepository;

@Service
public class PairingService {

    private static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final int CODE_LENGTH = 6;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final PairingCodeRepository pairingCodeRepository;
    private final ResponsibleLinkRepository responsibleLinkRepository;
    private final UserRepository userRepository;
    private final AccessSettingsService accessSettingsService;
    private final MinorConsentService minorConsentService;
    private final long codeExpirationMinutes;

    public PairingService(
            PairingCodeRepository pairingCodeRepository,
            ResponsibleLinkRepository responsibleLinkRepository,
            UserRepository userRepository,
            AccessSettingsService accessSettingsService,
            MinorConsentService minorConsentService,
            PairingProperties properties) {
        this.pairingCodeRepository = pairingCodeRepository;
        this.responsibleLinkRepository = responsibleLinkRepository;
        this.userRepository = userRepository;
        this.accessSettingsService = accessSettingsService;
        this.minorConsentService = minorConsentService;
        this.codeExpirationMinutes = properties.codeExpirationMinutes();
    }

    @Transactional
    public GenerateCodeResponseDTO generateCode(UUID primaryUserId) {
        String code = generateUniqueCode();
        OffsetDateTime expiresAt = OffsetDateTime.now().plusMinutes(codeExpirationMinutes);
        pairingCodeRepository.save(new PairingCode(code, primaryUserId, expiresAt));
        return new GenerateCodeResponseDTO(code, expiresAt);
    }

    @Transactional(readOnly = true)
    public ValidateCodeResponseDTO validateCode(String code) {
        PairingCode pairingCode = findValidCode(code);
        User primaryUser = findUser(pairingCode.getPrimaryUserId());
        return new ValidateCodeResponseDTO(true, primaryUser.getName());
    }


    @Transactional
    public UUID consumeCode(String code) {
        PairingCode pairingCode = findValidCode(code);
        pairingCode.markAsUsed();
        pairingCodeRepository.save(pairingCode);
        return pairingCode.getPrimaryUserId();
    }

    @Transactional
    public void createLink(UUID responsibleId, UUID primaryUserId) {
        if (!responsibleLinkRepository.existsByResponsibleIdAndPrimaryUserId(responsibleId, primaryUserId)) {
            responsibleLinkRepository.save(ResponsibleLink.withDefaults(
                    responsibleId, primaryUserId, accessSettingsService.find(primaryUserId)));
        }
    }

    @Transactional(readOnly = true)
    public List<LinkedUserResponseDTO> listLinks(UUID userId) {
        List<ResponsibleLink> links = responsibleLinkRepository.findAllInvolving(userId);
        Map<UUID, User> others = userRepository
                .findAllById(links.stream().map(link -> link.otherSideOf(userId)).toList())
                .stream()
                .collect(Collectors.toMap(User::getId, Function.identity()));

        return links.stream()
                .filter(link -> others.containsKey(link.otherSideOf(userId)))
                .map(link -> {
                    User other = others.get(link.otherSideOf(userId));
                    return new LinkedUserResponseDTO(other.getId(), other.getName(), other.getRole().name(),
                            link.getCreatedAt(), LinkPermissionsDTO.from(link));
                })
                .toList();
    }

    @Transactional
    public void unlink(UUID userId, UUID otherUserId) {
        ResponsibleLink link = responsibleLinkRepository.findAllInvolving(userId).stream()
                .filter(l -> l.otherSideOf(userId).equals(otherUserId))
                .findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Vínculo não encontrado."));
        link.revoke();
    }

    @Transactional
    public LinkPermissionsDTO updatePermissions(UUID primaryUserId, UUID responsibleId, LinkPermissionsDTO permissions) {
        ResponsibleLink link = findLink(responsibleId, primaryUserId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Vínculo não encontrado."));
        link.updatePermissions(permissions);
        return LinkPermissionsDTO.from(link);
    }

    @Transactional(readOnly = true)
    public Optional<ResponsibleLink> findLink(UUID responsibleId, UUID primaryUserId) {
        return responsibleLinkRepository.findByResponsibleIdAndPrimaryUserId(responsibleId, primaryUserId);
    }

    /**
     * Vínculo para ler dados da pessoa: além de existir, o titular não pode ser menor de 12 anos sem consentimento
     * de um responsável legal.
     */
    @Transactional(readOnly = true)
    public Optional<ResponsibleLink> findSharingLink(UUID viewerId, UUID primaryUserId) {
        Optional<ResponsibleLink> link = findLink(viewerId, primaryUserId);
        if (link.isPresent() && !minorConsentService.sharingAllowed(primaryUserId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, MinorConsentService.BLOCKED_MESSAGE);
        }
        return link;
    }

    /** Responsável ou profissional já cadastrado se vincula a uma pessoa pelo código que ela gerou. */
    @Transactional
    public LinkedUserResponseDTO linkByCode(UUID viewerId, UserRole viewerRole, String code) {
        UUID primaryUserId = consumeCode(code);
        if (primaryUserId.equals(viewerId)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Você não pode se vincular à própria conta.");
        }
        if (isLinked(viewerId, primaryUserId)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Você já está vinculado a esta pessoa.");
        }
        ResponsibleLink link = ResponsibleLink.withDefaults(viewerId, primaryUserId, accessSettingsService.find(primaryUserId));
        if (viewerRole == UserRole.PROFESSIONAL) {
            link.useRelationship(LinkRelationship.HEALTH_PROFESSIONAL);
        }
        responsibleLinkRepository.save(link);
        User primary = findUser(primaryUserId);
        return new LinkedUserResponseDTO(primary.getId(), primary.getName(), primary.getRole().name(),
                OffsetDateTime.now(), LinkPermissionsDTO.from(link));
    }

    @Transactional(readOnly = true)
    public boolean isLinked(UUID responsibleId, UUID primaryUserId) {
        return responsibleLinkRepository.existsByResponsibleIdAndPrimaryUserId(responsibleId, primaryUserId);
    }

    private PairingCode findValidCode(String code) {
        return pairingCodeRepository
                .findByCodeAndUsedFalseAndExpiresAtAfter(code, OffsetDateTime.now())
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.GONE,
                        "Código inválido ou expirado. Peça um novo à pessoa principal."));
    }

    private User findUser(UUID id) {
        return userRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Usuário não encontrado."));
    }

    private String generateUniqueCode() {
        String code;
        OffsetDateTime now = OffsetDateTime.now();
        do {
            code = generateRandomCode();
        } while (pairingCodeRepository.findByCodeAndUsedFalseAndExpiresAtAfter(code, now).isPresent());
        return code;
    }

    private String generateRandomCode() {
        StringBuilder builder = new StringBuilder(CODE_LENGTH);
        for (int i = 0; i < CODE_LENGTH; i++) {
            builder.append(ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length())));
        }
        return builder.toString();
    }
}
