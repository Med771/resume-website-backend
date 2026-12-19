package ru.ai.sin.logic.recruitment.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import ru.ai.sin.models.enums.CooperationFormat;
import ru.ai.sin.models.enums.RecruitmentRequestStatus;

import java.util.List;

@Schema(name = "FilterRecruitmentRequestReq", description = "Фильтр списка заявок. Пустое поле ничего не отсекает.")
public record FilterRecruitmentRequestReq(
        @Schema(description = "OPEN, CLOSED или ARCHIVED. Пусто — без ограничения для админа и владельца")
        RecruitmentRequestStatus status,
        @Schema(description = "Хотя бы одна из специальностей. Пусто — без ограничения")
        List<Long> specialityIds,
        @Schema(description = "Хотя бы один из городов или cityDoesNotMatter. Пусто — без ограничения")
        List<Long> cityIds,
        @Schema(description = "Формат сотрудничества. Пусто — без ограничения")
        CooperationFormat cooperationFormat,
        @Schema(description = "Оплачиваемая. Пусто — без ограничения")
        Boolean paid
) {
}
