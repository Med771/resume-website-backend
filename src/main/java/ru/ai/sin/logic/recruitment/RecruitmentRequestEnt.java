package ru.ai.sin.logic.recruitment;

import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.UuidGenerator;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;
import ru.ai.sin.models.embeddables.TimeStamped;
import ru.ai.sin.models.enums.CooperationFormat;
import ru.ai.sin.models.enums.RecruitmentEngagement;
import ru.ai.sin.models.enums.RecruitmentPaperwork;
import ru.ai.sin.models.enums.RecruitmentPayPeriod;
import ru.ai.sin.models.enums.RecruitmentSalaryTax;
import ru.ai.sin.models.enums.RecruitmentRequestStatus;
import ru.ai.sin.models.enums.RecruitmentWeeklyLoad;
import ru.ai.sin.models.enums.convertor.CooperationFormatConverter;
import ru.ai.sin.models.enums.convertor.RecruitmentEngagementConverter;
import ru.ai.sin.models.enums.convertor.RecruitmentPaperworkConverter;
import ru.ai.sin.models.enums.convertor.RecruitmentPayPeriodConverter;
import ru.ai.sin.models.enums.convertor.RecruitmentSalaryTaxConverter;
import ru.ai.sin.models.enums.convertor.RecruitmentRequestStatusConverter;
import ru.ai.sin.models.enums.convertor.RecruitmentWeeklyLoadConverter;

import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "recruitment_requests")
@EntityListeners(AuditingEntityListener.class)
@Getter
@Setter
@NoArgsConstructor
public class RecruitmentRequestEnt {

    @Id
    @UuidGenerator(style = UuidGenerator.Style.TIME)
    private UUID id;

    @Column(name = "recruiter_id")
    private UUID recruiterId;

    @Column(name = "company_name")
    private String companyName;

    @Column(columnDefinition = "TEXT")
    private String tasks;

    @Column(name = "qualification_requirements", columnDefinition = "TEXT")
    private String qualificationRequirements;

    @Column(name = "work_conditions", columnDefinition = "TEXT")
    private String workConditions;

    @Column(name = "student_count")
    private Integer studentCount;

    @Convert(converter = CooperationFormatConverter.class)
    @Column(name = "cooperation_format", length = 32)
    private CooperationFormat cooperationFormat;

    @Column(name = "ready_to_request_students")
    private Boolean readyToRequestStudents;

    @Column(name = "schedule_note", columnDefinition = "TEXT")
    private String scheduleNote;

    @Column(name = "extra_info", columnDefinition = "TEXT")
    private String extraInfo;

    @Column(name = "published_from")
    private LocalDateTime publishedFrom;

    @Column(name = "published_to")
    private LocalDateTime publishedTo;

    @Column(name = "city_does_not_matter", nullable = false)
    private boolean cityDoesNotMatter = false;

    @Column(nullable = false)
    private boolean paid = false;

    private Integer salary;

    @Convert(converter = RecruitmentPayPeriodConverter.class)
    @Column(name = "pay_period", length = 32)
    private RecruitmentPayPeriod payPeriod;

    @Convert(converter = RecruitmentSalaryTaxConverter.class)
    @Column(name = "salary_tax", length = 32)
    private RecruitmentSalaryTax salaryTax;

    @Convert(converter = RecruitmentPaperworkConverter.class)
    @Column(length = 32)
    private RecruitmentPaperwork paperwork;

    @Convert(converter = RecruitmentEngagementConverter.class)
    @Column(length = 32)
    private RecruitmentEngagement engagement;

    @Convert(converter = RecruitmentWeeklyLoadConverter.class)
    @Column(name = "weekly_load", length = 32)
    private RecruitmentWeeklyLoad weeklyLoad;

    @Convert(converter = RecruitmentRequestStatusConverter.class)
    @Column(nullable = false, length = 32)
    private RecruitmentRequestStatus status = RecruitmentRequestStatus.OPEN;

    @Embedded
    private TimeStamped timestamps = new TimeStamped();
}
