package br.edu.ifsp.kaluana.user;

import java.time.OffsetDateTime;
import java.util.UUID;

import br.edu.ifsp.kaluana.auth.RefreshTokenRepository;
import br.edu.ifsp.kaluana.pairing.ResponsibleLink;
import br.edu.ifsp.kaluana.pairing.ResponsibleLinkRepository;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class UserService {

    private final UserRepository userRepository;
    private final ResponsibleLinkRepository responsibleLinkRepository;
    private final RefreshTokenRepository refreshTokenRepository;

    public UserService(
            UserRepository userRepository,
            ResponsibleLinkRepository responsibleLinkRepository,
            RefreshTokenRepository refreshTokenRepository) {
        this.userRepository = userRepository;
        this.responsibleLinkRepository = responsibleLinkRepository;
        this.refreshTokenRepository = refreshTokenRepository;
    }

    /** Exclusão lógica da conta: some do app, perde vínculos e sessões; a anonimização vem depois (job diário). */
    @Transactional
    public void deleteAccount(UUID userId) {
        User user = findUser(userId);
        responsibleLinkRepository.findAllInvolving(userId).forEach(ResponsibleLink::revoke);
        refreshTokenRepository.revokeAllOf(userId, OffsetDateTime.now());
        user.markDeleted();
    }

    @Transactional(readOnly = true)
    public UserResponseDTO me(UUID userId) {
        return UserResponseDTO.from(findUser(userId));
    }

    @Transactional
    public UserResponseDTO updateProfile(UUID userId, UpdateProfileRequestDTO request) {
        User user = findUser(userId);
        user.updateProfile(request.name().trim(), blankToNull(request.nickname()), request.avatarColor(), request.birthDate());
        return UserResponseDTO.from(user);
    }

    private User findUser(UUID userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Usuário não encontrado."));
    }

    private static String blankToNull(String text) {
        return text == null || text.isBlank() ? null : text.trim();
    }
}
