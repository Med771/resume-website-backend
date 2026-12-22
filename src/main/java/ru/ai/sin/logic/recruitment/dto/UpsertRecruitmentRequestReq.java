package ru.ai.sin.logic.recruitment.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import ru.ai.sin.models.enums.CooperationFormat;
import ru.ai.sin.models.enums.RecruitmentEngagement;
import ru.ai.sin.models.enums.RecruitmentPaperwork;
import ru.ai.sin.models.enums.RecruitmentPayPeriod;
import ru.ai.sin.models.enums.RecruitmentSalaryTax;
import ru.ai.sin.models.enums.RecruitmentWeeklyLoad;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Schema(name = "UpsertRecruitmentRequestReq", description = "Создание и правка заявки работодателя на студентов.")
public record UpsertRecruitmentRequestReq(
        @NotBlank
        @Size(max = 8000)
        @Schema(description = "Для каких задач нужны студенты")
        String tasks,
        @NotBlank
        @Size(max = 8000)
        @Schema(description = "Основные требования к квалификации")
        String qualificationRequirements,
        @NotBlank
        @Size(max = 8000)
        @Schema(description = "Условия работы")
        String workConditions,
        @NotNull
        @Min(1)
        @Schema(description = "Сколько студентов нужно, целое число от 1")
        Integer studentCount,
        @Schema(description = "Формат сотрудничества. Можно не передавать")
        CooperationFormat cooperationFormat,
        @Schema(description = "Готовы запросить студентов. Можно не передавать")
        Boolean readyToRequestStudents,
        @Size(max = 8000)
        @Schema(description = "Сроки самой работы. Можно не передавать")
        String scheduleNote,
        @Size(max = 8000)
        @Schema(description = "Прочая информация. Можно не передавать")
        String extraInfo,
        @Schema(description = "Начало окна публикации. Пусто — без нижней границы")
        LocalDateTime publishedFrom,
        @Schema(description = "Конец окна публикации. Пусто — без верхней границы")
        LocalDateTime publishedTo,
        @NotEmpty
        @Schema(description = "Специальности из справочника")
        List<@NotNull @Positive Long> specialityIds,
        @Schema(description = "Города из справочника. Можно не передавать, если cityDoesNotMatter")
        List<@NotNull @Positive Long> cityIds,
        @Deprecated
        @Size(max = 255)
        @Schema(deprecated = true, description = "Устарело. Название заявки. Новое имя — title. Обязательно, когда админ создаёт свою открытую заявку без recruiterId и не передал title.")
        String companyName,
        @Schema(description = "Навыки из справочника студента. Можно не передавать")
        List<@NotNull @Positive Long> skillIds,
        @Schema(description = "Оплачиваемая. Пусто значит false")
        Boolean paid,
        @Min(0)
        @Schema(description = "Зарплата в рублях. Хранится только при paid=true")
        Integer salary,
        @Schema(description = "Оформление: SELF_EMPLOYED, LABOR_CODE, OTHER")
        RecruitmentPaperwork paperwork,
        @Schema(description = "Формат занятости: FULL_TIME, PART_TIME, PROJECT_WORK, OTHER. Пусто значит любой")
        RecruitmentEngagement engagement,
        @Schema(description = "Нагрузка в неделю: UP_TO_10, H10_TO_19, H20_TO_39, H40_PLUS")
        RecruitmentWeeklyLoad weeklyLoad,
        @Schema(description = "Город не важен. Пусто значит false")
        Boolean cityDoesNotMatter,
        @Schema(description = "Период оплаты: HOUR, DAY, MONTH, PROJECT. Можно не передавать")
        RecruitmentPayPeriod payPeriod,
        @Schema(description = "GROSS или NET. Можно не передавать")
        RecruitmentSalaryTax salaryTax,
        @Schema(description = "Карточка работодателя. Админ может передать, чтобы создать заявку от его лица. Можно не передавать")
        UUID recruiterId,
        @Size(max = 255)
        @Schema(description = "Название заявки. Если пусто, берётся companyName. Можно не передавать")
        String title
) {
}
