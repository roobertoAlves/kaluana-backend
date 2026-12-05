package br.edu.ifsp.kaluana.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.servlet.MultipartConfigFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.util.unit.DataSize;

import jakarta.servlet.MultipartConfigElement;

/** O limite de upload acompanha AVATAR_MAX_BYTES (com folga para o cabeçalho do multipart). */
@Configuration
public class UploadConfig {

    @Bean
    public MultipartConfigElement multipartConfigElement(@Value("${AVATAR_MAX_BYTES:2097152}") long avatarMaxBytes) {
        MultipartConfigFactory factory = new MultipartConfigFactory();
        factory.setMaxFileSize(DataSize.ofBytes(avatarMaxBytes + 1024 * 1024));
        factory.setMaxRequestSize(DataSize.ofBytes(avatarMaxBytes + 1024 * 1024));
        return factory.createMultipartConfig();
    }
}
