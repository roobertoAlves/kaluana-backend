package br.edu.ifsp.kaluana.professional;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import jakarta.validation.Validation;
import jakarta.validation.Validator;

class RegisterProfessionalRequestDTOTest {

    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    @Test
    void cadastroValidoNaoTemViolacoes() {
        var dto = new RegisterProfessionalRequestDTO("Dra. Ana", "ana@clinica.local", "senha-12345",
                Profession.PSICOLOGO, "06/123456", "SP");
        assertThat(validator.validate(dto)).isEmpty();
    }

    @Test
    void camposObrigatoriosEUfInvalidaSaoRejeitados() {
        var dto = new RegisterProfessionalRequestDTO("Dra. Ana", "ana@clinica.local", "senha-12345", null, "", "XX");
        assertThat(validator.validate(dto)).extracting(v -> v.getPropertyPath().toString())
                .contains("profession", "councilNumber", "councilUf");
    }
}
