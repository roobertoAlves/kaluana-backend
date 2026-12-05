package br.edu.ifsp.kaluana.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.UUID;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.server.ResponseStatusException;

import br.edu.ifsp.kaluana.pairing.ResponsibleLinkRepository;

class AvatarServiceTest {

    @TempDir Path dir;

    UserRepository users = mock(UserRepository.class);
    ResponsibleLinkRepository links = mock(ResponsibleLinkRepository.class);
    AvatarService service;
    User user = new User("Ana", "ana@teste.local", "x", UserRole.PRIMARY);
    UUID userId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new AvatarService(users, links, dir.toString(), 2 * 1024 * 1024);
        when(users.findById(any())).thenReturn(Optional.of(user));
    }

    private static byte[] image(String format, int w, int h) throws Exception {
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(img, format, out);
        return out.toByteArray();
    }

    private static ResponseStatusException thrown(Runnable r) {
        try {
            r.run();
        } catch (ResponseStatusException e) {
            return e;
        }
        throw new AssertionError("esperava ResponseStatusException");
    }

    @Test
    void aceitaJpegEPngPelosBytesIniciais() throws Exception {
        for (String format : new String[] {"jpg", "png"}) {
            byte[] data = image(format, 64, 48);
            AvatarImage info = AvatarImage.inspect(data);
            assertThat(info).isNotNull();
            assertThat(info.width()).isEqualTo(64);
            assertThat(info.height()).isEqualTo(48);
        }
    }

    @Test
    void reconheceWebpPeloCabecalho() {
        byte[] webp = new byte[40];
        System.arraycopy("RIFF".getBytes(), 0, webp, 0, 4);
        System.arraycopy("WEBP".getBytes(), 0, webp, 8, 4);
        System.arraycopy("VP8X".getBytes(), 0, webp, 12, 4);
        webp[24] = (byte) 255; // largura 256
        webp[27] = (byte) 127; // altura 128

        AvatarImage info = AvatarImage.inspect(webp);

        assertThat(info.contentType()).isEqualTo("image/webp");
        assertThat(info.width()).isEqualTo(256);
        assertThat(info.height()).isEqualTo(128);
    }

    @Test
    void gravaAFotoENomeAleatorio() throws Exception {
        var file = new MockMultipartFile("file", "minha-foto.png", "image/png", image("png", 32, 32));

        UserResponseDTO dto = service.replace(userId, file);

        assertThat(dto.avatarUrl()).contains("/avatar?v=");
        assertThat(user.getAvatarPath()).endsWith(".png").doesNotContain("minha-foto");
        assertThat(Files.exists(dir.resolve("avatars").resolve(user.getAvatarPath()))).isTrue();
    }

    @Test
    void rejeitaExecutavelRenomeadoParaJpg() {
        byte[] exe = new byte[] {'M', 'Z', (byte) 0x90, 0, 3, 0, 0, 0, 4, 0, 0, 0};
        var file = new MockMultipartFile("file", "foto.jpg", "image/jpeg", exe);

        ResponseStatusException e = thrown(() -> service.replace(userId, file));

        assertThat(e.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(user.getAvatarPath()).isNull();
    }

    @Test
    void rejeitaArquivoMaiorQue2Mb() {
        var file = new MockMultipartFile("file", "foto.jpg", "image/jpeg", new byte[2 * 1024 * 1024 + 1]);

        assertThat(thrown(() -> service.replace(userId, file)).getStatusCode()).isEqualTo(HttpStatus.PAYLOAD_TOO_LARGE);
    }

    @Test
    void trocarAFotoApagaOArquivoAntigo() throws Exception {
        service.replace(userId, new MockMultipartFile("file", "a.png", "image/png", image("png", 8, 8)));
        Path first = dir.resolve("avatars").resolve(user.getAvatarPath());

        service.replace(userId, new MockMultipartFile("file", "b.png", "image/png", image("png", 8, 8)));

        assertThat(Files.exists(first)).isFalse();
        assertThat(Files.list(dir.resolve("avatars")).count()).isEqualTo(1);
    }

    @Test
    void removerVoltaParaSemFoto() throws Exception {
        service.replace(userId, new MockMultipartFile("file", "a.png", "image/png", image("png", 8, 8)));

        UserResponseDTO dto = service.remove(userId);

        assertThat(dto.avatarUrl()).isNull();
        assertThat(Files.list(dir.resolve("avatars")).count()).isZero();
    }

    @Test
    void usuarioSemVinculoNaoVeAFotoDeOutro() throws Exception {
        service.replace(userId, new MockMultipartFile("file", "a.png", "image/png", image("png", 8, 8)));
        UUID stranger = UUID.randomUUID();
        when(links.existsBetween(stranger, userId)).thenReturn(false);

        assertThat(thrown(() -> service.read(stranger, userId)).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    void donoEVinculadoVeemAFoto() throws Exception {
        service.replace(userId, new MockMultipartFile("file", "a.png", "image/png", image("png", 8, 8)));
        UUID linked = UUID.randomUUID();
        when(links.existsBetween(linked, userId)).thenReturn(true);

        assertThat(service.read(userId, userId).contentType()).isEqualTo("image/png");
        assertThat(service.read(linked, userId).bytes()).isNotEmpty();
    }
}
