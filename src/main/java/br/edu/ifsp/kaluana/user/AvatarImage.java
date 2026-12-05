package br.edu.ifsp.kaluana.user;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Iterator;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;

/** Confere o tipo da imagem pelos bytes iniciais (não pelo nome nem pelo Content-Type) e lê as dimensões. */
public record AvatarImage(String contentType, String extension, int width, int height) {

    public static final int MAX_SIDE = 4096;

    /** @return a imagem descrita pelos bytes, ou null se não for JPEG, PNG ou WebP válido. */
    public static AvatarImage inspect(byte[] data) {
        try {
            if (startsWith(data, 0xFF, 0xD8, 0xFF)) {
                return viaImageIo(data, "image/jpeg", "jpg");
            }
            if (startsWith(data, 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A)) {
                return viaImageIo(data, "image/png", "png");
            }
            if (data.length >= 30 && startsWith(data, 'R', 'I', 'F', 'F') && data[8] == 'W' && data[9] == 'E'
                    && data[10] == 'B' && data[11] == 'P') {
                return webp(data);
            }
        } catch (IOException | RuntimeException e) {
            return null;
        }
        return null;
    }

    private static AvatarImage viaImageIo(byte[] data, String contentType, String extension) throws IOException {
        try (ImageInputStream in = ImageIO.createImageInputStream(new ByteArrayInputStream(data))) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(in);
            if (!readers.hasNext()) {
                return null;
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(in, true, true);
                return new AvatarImage(contentType, extension, reader.getWidth(0), reader.getHeight(0));
            } finally {
                reader.dispose();
            }
        }
    }

    private static AvatarImage webp(byte[] b) {
        String chunk = new String(b, 12, 4, java.nio.charset.StandardCharsets.US_ASCII);
        int width;
        int height;
        switch (chunk) {
            case "VP8 " -> {
                width = (u(b, 26) | u(b, 27) << 8) & 0x3FFF;
                height = (u(b, 28) | u(b, 29) << 8) & 0x3FFF;
            }
            case "VP8L" -> {
                width = 1 + (((u(b, 22) & 0x3F) << 8) | u(b, 21));
                height = 1 + (((u(b, 24) & 0x0F) << 10) | (u(b, 23) << 2) | ((u(b, 22) & 0xC0) >> 6));
            }
            case "VP8X" -> {
                width = 1 + (u(b, 24) | u(b, 25) << 8 | u(b, 26) << 16);
                height = 1 + (u(b, 27) | u(b, 28) << 8 | u(b, 29) << 16);
            }
            default -> {
                return null;
            }
        }
        return new AvatarImage("image/webp", "webp", width, height);
    }

    private static int u(byte[] b, int i) {
        return b[i] & 0xFF;
    }

    private static boolean startsWith(byte[] data, int... prefix) {
        if (data.length < prefix.length) {
            return false;
        }
        for (int i = 0; i < prefix.length; i++) {
            if ((data[i] & 0xFF) != prefix[i]) {
                return false;
            }
        }
        return true;
    }
}
