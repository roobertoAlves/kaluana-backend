package br.edu.ifsp.kaluana.professional;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record RegisterProfessionalRequestDTO(

        @NotBlank(message = "Informe o nome.")
        @Size(max = 150, message = "O nome pode ter até 150 caracteres.")
        String name,

        @NotBlank(message = "Informe o e-mail.")
        @Email(message = "Informe um e-mail válido.")
        String email,

        @NotBlank(message = "Informe a senha.")
        @Size(min = 8, message = "A senha precisa ter pelo menos 8 caracteres.")
        String password,

        @NotNull(message = "Informe a profissão.")
        Profession profession,

        @NotBlank(message = "Informe o número do conselho.")
        @Size(max = 20, message = "O número do conselho pode ter até 20 caracteres.")
        @Pattern(regexp = "^[0-9A-Za-z./-]+$", message = "O número do conselho só aceita letras, números, ponto, barra e hífen.")
        String councilNumber,

        @NotBlank(message = "Informe a UF do conselho.")
        @Pattern(regexp = "^(AC|AL|AP|AM|BA|CE|DF|ES|GO|MA|MT|MS|MG|PA|PB|PR|PE|PI|RJ|RN|RS|RO|RR|SC|SP|SE|TO)$",
                message = "Informe uma UF válida, por exemplo SP.")
        String councilUf
) {
}
