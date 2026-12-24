package ru.ai.sin.logic.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

@Schema(name = "CheckEmailReq", description = "Проверка, занята ли почта студента или работодателя")
public record CheckEmailReq(
        @NotBlank
        @Email(message = "Email should be valid")
        @Schema(description = "Почта для проверки")
        String email
) {
}
