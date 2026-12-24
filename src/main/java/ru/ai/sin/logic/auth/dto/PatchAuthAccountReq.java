package ru.ai.sin.logic.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;

@Schema(name = "PatchAuthAccountReq", description = "Почта и телефон учётной записи. Пустое поле не меняет уже записанное и не пишет карточку.")
public record PatchAuthAccountReq(
        @Size(max = 255)
        @Schema(description = "Новая почта учётки. Пусто — не менять")
        String email,
        @Size(max = 32)
        @Schema(description = "Телефон учётки: необязательный + и до 32 цифр. Пусто — не менять")
        String phoneNumber,
        @Size(max = 64)
        @Schema(description = "IANA-имя или смещение вида +3. Пусто — не менять")
        String timezone
) {
}
