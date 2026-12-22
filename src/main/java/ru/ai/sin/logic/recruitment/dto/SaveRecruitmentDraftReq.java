package ru.ai.sin.logic.recruitment.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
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

@Schema(name = "SaveRecruitmentDraftReq", description = "Черновик заявки и правка. Обязательные поля проверяются при публикации и при правке уже открытой заявки.")
public record SaveRecruitmentDraftReq(
        @Size(max = 8000)
        String tasks,
        @Size(max = 8000)
        String qualificationRequirements,
        @Size(max = 8000)
        String workConditions,
        @Min(1)
        Integer studentCount,
        CooperationFormat cooperationFormat,
        Boolean readyToRequestStudents,
        @Size(max = 8000)
        String scheduleNote,
        @Size(max = 8000)
        String extraInfo,
        LocalDateTime publishedFrom,
        LocalDateTime publishedTo,
        List<@Positive Long> specialityIds,
        List<@Positive Long> cityIds,
        @Deprecated
        @Size(max = 255)
        @Schema(deprecated = true, description = "Устарело. Название заявки. Новое имя — title.")
        String companyName,
        List<@Positive Long> skillIds,
        Boolean paid,
        @Min(0)
        Integer salary,
        RecruitmentPaperwork paperwork,
        RecruitmentEngagement engagement,
        RecruitmentWeeklyLoad weeklyLoad,
        Boolean cityDoesNotMatter,
        RecruitmentPayPeriod payPeriod,
        RecruitmentSalaryTax salaryTax,
        @Schema(description = "Карточка работодателя. Админ может передать при создании черновика от его лица. На правке не читается")
        UUID recruiterId,
        @Size(max = 255)
        @Schema(description = "Название заявки. Если пусто, берётся companyName. Можно не передавать")
        String title
) {
}
