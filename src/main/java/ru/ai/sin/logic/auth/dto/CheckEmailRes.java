package ru.ai.sin.logic.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(name = "CheckEmailRes", description = "Занята ли почта")
public record CheckEmailRes(
        @Schema(description = "true, если почта уже есть у студента или работодателя")
        boolean taken
) {
}
