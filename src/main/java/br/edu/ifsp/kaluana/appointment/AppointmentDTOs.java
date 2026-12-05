package br.edu.ifsp.kaluana.appointment;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public final class AppointmentDTOs {

    private AppointmentDTOs() {
    }

    public record AppointmentRequest(
            @NotBlank(message = "Dê um nome à consulta.")
            @Size(max = 120, message = "O nome pode ter até 120 caracteres.")
            String title,

            @Size(max = 120, message = "O nome do profissional pode ter até 120 caracteres.")
            String professionalName,

            @Size(max = 160, message = "O local pode ter até 160 caracteres.")
            String location,

            @NotNull(message = "Informe a data e a hora da consulta.")
            OffsetDateTime scheduledAt) {
    }

    public record ItemRequest(
            @NotBlank(message = "Escreva o item.")
            @Size(max = 200, message = "O item pode ter até 200 caracteres.")
            String text,

            boolean done) {
    }

    public record Agreement(
            @NotBlank(message = "Escreva o combinado.")
            @Size(max = 120, message = "O combinado pode ter até 120 caracteres.")
            String text,

            LocalDate dueDate) {
    }

    public record AgreementsRequest(
            @NotEmpty(message = "Informe ao menos um combinado.")
            @Size(max = 10, message = "Use até 10 combinados por vez.")
            List<@Valid Agreement> agreements) {
    }

    public record ItemResponse(UUID id, String text, ItemOrigin origin, boolean done) {
        static ItemResponse from(AppointmentItem item) {
            return new ItemResponse(item.getId(), item.getText(), item.getOrigin(), item.isDone());
        }
    }

    public record AppointmentResponse(
            UUID id,
            String title,
            String professionalName,
            String location,
            OffsetDateTime scheduledAt,
            long itemsTotal,
            long itemsDone,
            List<ItemResponse> items,
            String agendaText) {
    }

    public record AgendaRequest(
            @Size(max = 2000, message = "A pauta pode ter até 2000 caracteres.")
            String text) {
    }
}
