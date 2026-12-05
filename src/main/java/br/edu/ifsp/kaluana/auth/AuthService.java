package br.edu.ifsp.kaluana.auth;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import br.edu.ifsp.kaluana.pairing.PairingService;
import br.edu.ifsp.kaluana.security.JwtService;
import br.edu.ifsp.kaluana.professional.ProfessionalProfile;
import br.edu.ifsp.kaluana.professional.ProfessionalProfileRepository;
import br.edu.ifsp.kaluana.professional.RegisterProfessionalRequestDTO;
import br.edu.ifsp.kaluana.user.User;
import br.edu.ifsp.kaluana.user.UserRepository;
import br.edu.ifsp.kaluana.user.UserResponseDTO;
import br.edu.ifsp.kaluana.user.UserRole;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final PairingService pairingService;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final RefreshTokenService refreshTokenService;
    private final EmailVerificationService emailVerificationService;
    private final ProfessionalProfileRepository professionalProfileRepository;
    private volatile String hashFicticio;

    public AuthService(
            UserRepository userRepository,
            PairingService pairingService,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            RefreshTokenService refreshTokenService,
            EmailVerificationService emailVerificationService,
            ProfessionalProfileRepository professionalProfileRepository) {
        this.userRepository = userRepository;
        this.pairingService = pairingService;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.refreshTokenService = refreshTokenService;
        this.emailVerificationService = emailVerificationService;
        this.professionalProfileRepository = professionalProfileRepository;
    }

    @Transactional
    public AuthResponseDTO registerPrimary(RegisterPrimaryRequestDTO request) {
        garantirEmailDisponivel(request.email());

        User user = new User(
                request.name().trim(),
                request.email().trim().toLowerCase(),
                passwordEncoder.encode(request.password()),
                UserRole.PRIMARY);

        userRepository.save(user);
        return respostaDoCadastro(user);
    }

    @Transactional
    public AuthResponseDTO registerResponsible(RegisterResponsibleRequestDTO request) {
        garantirEmailDisponivel(request.email());

        UUID primaryUserId = pairingService.consumeCode(request.code());

        User user = new User(
                request.name().trim(),
                request.email().trim().toLowerCase(),
                passwordEncoder.encode(request.password()),
                UserRole.RESPONSIBLE);

        userRepository.save(user);
        pairingService.createLink(user.getId(), primaryUserId);

        return respostaDoCadastro(user);
    }

    @Transactional
    public AuthResponseDTO registerProfessional(RegisterProfessionalRequestDTO request) {
        garantirEmailDisponivel(request.email());

        User user = new User(
                request.name().trim(),
                request.email().trim().toLowerCase(),
                passwordEncoder.encode(request.password()),
                UserRole.PROFESSIONAL);

        userRepository.save(user);
        professionalProfileRepository.save(new ProfessionalProfile(
                user.getId(), request.profession(), request.councilNumber().trim(), request.councilUf()));
        return respostaDoCadastro(user);
    }

    @Transactional
    public AuthResponseDTO login(LoginRequestDTO request) {
        User user = userRepository.findByEmailIgnoreCase(request.email().trim()).orElse(null);

        String hash = user != null ? user.getHashPassword() : hashFicticio();
        if (!passwordEncoder.matches(request.password(), hash) || user == null) {
            throw credenciaisInvalidas();
        }
        if (!user.isEmailVerified()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Confirme seu e-mail para entrar. Enviamos um link para " + user.getEmail() + ".");
        }

        return gerarResposta(user);
    }

    @Transactional
    public AuthResponseDTO refresh(RefreshRequestDTO request) {
        RefreshTokenService.Rotated rotated = refreshTokenService.rotate(request.refreshToken());
        User user = userRepository.findById(rotated.userId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, RefreshTokenService.SESSION_EXPIRED));
        return gerarResposta(user, rotated.refreshToken());
    }

    @Transactional
    public void logout(RefreshRequestDTO request) {
        refreshTokenService.revoke(request.refreshToken());
    }

    private String hashFicticio() {
        if (hashFicticio == null) {
            hashFicticio = passwordEncoder.encode("kaluana-usuario-inexistente");
        }
        return hashFicticio;
    }

    private void garantirEmailDisponivel(String email) {
        if (userRepository.existsByEmailIgnoreCase(email.trim())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Este e-mail já está cadastrado.");
        }
    }

    private ResponseStatusException credenciaisInvalidas() {
        return new ResponseStatusException(HttpStatus.UNAUTHORIZED, "E-mail ou senha inválidos.");
    }

    
    private AuthResponseDTO respostaDoCadastro(User user) {
        if (!emailVerificationService.confirmationRequired()) {
            user.markEmailVerified();
            return gerarResposta(user);
        }
        emailVerificationService.sendConfirmation(user);
        return new AuthResponseDTO(null, null, UserResponseDTO.from(user));
    }

    private AuthResponseDTO gerarResposta(User user) {
        return gerarResposta(user, refreshTokenService.issue(user.getId()));
    }

    private AuthResponseDTO gerarResposta(User user, String refreshToken) {
        String token = jwtService.generateAccessToken(user.getId(), user.getRole().name());
        return new AuthResponseDTO(token, refreshToken, UserResponseDTO.from(user));
    }
}
