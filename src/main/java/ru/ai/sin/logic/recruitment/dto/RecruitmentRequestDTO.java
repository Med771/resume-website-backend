package ru.ai.sin.logic.recruitment.dto;

import ru.ai.sin.models.enums.CooperationFormat;
import ru.ai.sin.models.enums.RecruitmentEngagement;
import ru.ai.sin.models.enums.RecruitmentPaperwork;
import ru.ai.sin.models.enums.RecruitmentPayPeriod;
import ru.ai.sin.models.enums.RecruitmentRequestStatus;
import ru.ai.sin.models.enums.RecruitmentSalaryTax;
import ru.ai.sin.models.enums.RecruitmentWeeklyLoad;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

public record RecruitmentRequestDTO(
        UUID id,
        UUID recruiterId,
        String companyName,
        String tasks,
        String qualificationRequirements,
        String workConditions,
        Integer studentCount,
        CooperationFormat cooperationFormat,
        Boolean readyToRequestStudents,
        String scheduleNote,
        String extraInfo,
        LocalDateTime publishedFrom,
        LocalDateTime publishedTo,
        RecruitmentRequestStatus status,
        List<Long> specialityIds,
        List<Long> cityIds,
        List<Long> skillIds,
        boolean paid,
        Integer salary,
        RecruitmentPaperwork paperwork,
        RecruitmentEngagement engagement,
        RecruitmentWeeklyLoad weeklyLoad,
        boolean cityDoesNotMatter,
        RecruitmentPayPeriod payPeriod,
        RecruitmentSalaryTax salaryTax
) {
}
