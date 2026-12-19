package ru.ai.sin.logic.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.UUID;

@Schema(name = "AuthMeDTO", description = "Текущая сессия (роль, логин, id для WS inbox).")
public record AuthMeDTO(
        @Schema(description = "UUID учётной записи (`users.id`); для подписки `/topic/users/{id}/inbox`")
        UUID id,

        @Schema(description = "Логин пользователя")
        String username,
        @Schema(description = "Роль: STUDENT, RECRUITER, ADMIN")
        String role,
        @Schema(description = "Статус аккаунта: REGISTRATION, IN_REVISION, PENDING_APPROVAL, APPROVED, REJECTED")
        String accountStatus,
        @Schema(description = "Почта подтверждена кодом после регистрации (для студентов после нового флоу)")
        boolean emailVerified,
        @Schema(description = "Подсказки при создании резюме/вакансий отключены")
        boolean hintsDisabled,

        @Schema(description = "Код причины отказа. Только у студента со статусом REJECTED")
        String rejectionReason,

        @Schema(description = "Комментарий администратора к отказу. Только у студента со статусом REJECTED")
        String rejectionComment,

        @Schema(description = "Поле сессии остаётся и всегда пустое")
        java.time.LocalDateTime draftGraceEndsAt,

        @Schema(description = "Почта учётной записи. Пусто, если в users.registration_email ничего нет. Почта карточки сюда не подставляется")
        String email,

        @Schema(description = "Телефон учётной записи. Пусто, если в users.registration_phone ничего нет")
        String phoneNumber,
        @Schema(description = "Таймзона: IANA-имя или смещение вида +3, как прислал клиент. Пусто, пока не передали")
        String timezone
) {
}
