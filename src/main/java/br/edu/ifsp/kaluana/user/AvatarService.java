package br.edu.ifsp.kaluana.user;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import br.edu.ifsp.kaluana.pairing.ResponsibleLinkRepository;

/** Foto de perfil: valida, grava com nome aleatório no volume de uploads e controla quem pode ver. */
@Service
public class AvatarService {

    private final UserRepository userRepository;
    private final ResponsibleLinkRepository linkRepository;
    private final Path directory;
    private final long maxBytes;

    public AvatarService(
            UserRepository userRepository,
            ResponsibleLinkRepository linkRepository,
            @Value("${UPLOADS_DIR:./uploads}") String uploadsDir,
            @Value("${AVATAR_MAX_BYTES:2097152}") long maxBytes) {
        this.userRepository = userRepository;
        this.linkRepository = linkRepository;
        this.directory = Path.of(uploadsDir, "avatars").toAbsolutePath().normalize();
        this.maxBytes = maxBytes;
    }

    public record Stored(byte[] bytes, String contentType) {}

    @Transactional
    public UserResponseDTO replace(UUID userId, MultipartFile file) {
        byte[] data = readAndValidate(file);
        AvatarImage image = AvatarImage.inspect(data);
        if (image == null) {
            throw badRequest("Formato inválido. Envie uma foto JPEG, PNG ou WebP.");
        }
        if (image.width() < 1 || image.height() < 1 || image.width() > AvatarImage.MAX_SIDE
                || image.height() > AvatarImage.MAX_SIDE) {
            throw badRequest("A foto deve ter no máximo " + AvatarImage.MAX_SIDE + " px de largura e de altura.");
        }
        User user = findUser(userId);
        String name = UUID.randomUUID() + "." + image.extension();
        write(name, data);
        String old = user.getAvatarPath();
        user.changeAvatar(name);
        deleteQuietly(old);
        return UserResponseDTO.from(user);
    }

    @Transactional
    public UserResponseDTO remove(UUID userId) {
        User user = findUser(userId);
        String old = user.getAvatarPath();
        user.removeAvatar();
        deleteQuietly(old);
        return UserResponseDTO.from(user);
    }

    /** Só o dono ou quem tem vínculo ativo com ele vê a foto. */
    @Transactional(readOnly = true)
    public Stored read(UUID viewerId, UUID ownerId) {
        if (!viewerId.equals(ownerId) && !linkRepository.existsBetween(viewerId, ownerId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Você não tem permissão para ver esta foto.");
        }
        User owner = userRepository.findById(ownerId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Foto não encontrada."));
        String name = owner.getAvatarPath();
        if (name == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Foto não encontrada.");
        }
        try {
            Path path = resolve(name);
            return new Stored(Files.readAllBytes(path), contentTypeOf(name));
        } catch (IOException | RuntimeException e) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Foto não encontrada.");
        }
    }

    private byte[] readAndValidate(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw badRequest("Escolha uma foto.");
        }
        if (file.getSize() > maxBytes) {
            throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE,
                    "A foto é grande demais. O limite é " + (maxBytes / (1024 * 1024)) + " MB.");
        }
        try {
            return file.getBytes();
        } catch (IOException e) {
            throw badRequest("Não foi possível ler a foto.");
        }
    }

    private void write(String name, byte[] data) {
        try {
            Files.createDirectories(directory);
            Path target = resolve(name);
            Path temp = Files.createTempFile(directory, "upload-", ".tmp");
            Files.write(temp, data);
            Files.move(temp, target, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Não foi possível salvar a foto.");
        }
    }

    /** Apaga o arquivo da foto (usado também na anonimização da conta). */
    public void purge(String name) {
        deleteQuietly(name);
    }

    private void deleteQuietly(String name) {
        if (name == null) {
            return;
        }
        try {
            Files.deleteIfExists(resolve(name));
        } catch (IOException | RuntimeException ignored) {
            // arquivo órfão não afeta o app; o backup do volume é por conta do deploy
        }
    }

    private Path resolve(String name) {
        Path path = directory.resolve(name).normalize();
        if (!path.startsWith(directory)) {
            throw new IllegalArgumentException("Caminho inválido.");
        }
        return path;
    }

    private static String contentTypeOf(String name) {
        if (name.endsWith(".png")) {
            return "image/png";
        }
        if (name.endsWith(".webp")) {
            return "image/webp";
        }
        return "image/jpeg";
    }

    private User findUser(UUID userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Usuário não encontrado."));
    }

    private static ResponseStatusException badRequest(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}
