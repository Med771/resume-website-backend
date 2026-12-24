package ru.ai.sin.logic.student.version;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import ru.ai.sin.exception.models.BadRequestException;
import ru.ai.sin.exception.models.NotFoundException;
import ru.ai.sin.helper.SecurityHelper;
import ru.ai.sin.logic.city.CityCatalog;
import ru.ai.sin.logic.company.CompanyRepo;
import ru.ai.sin.logic.experience.ExperienceEnt;
import ru.ai.sin.logic.portfolio.PortfolioEnt;
import ru.ai.sin.logic.portfolio.dto.PortfolioDTO;
import ru.ai.sin.logic.student.dto.StudentProfileVersionItemDTO;
import ru.ai.sin.logic.education.EducationRepo;
import ru.ai.sin.logic.experience.ExperienceRepo;
import ru.ai.sin.logic.institution.InstitutionRepo;
import ru.ai.sin.logic.portfolio.PortfolioRepo;
import ru.ai.sin.logic.skill.SkillRepo;
import ru.ai.sin.logic.speciality.SpecialityRepo;
import ru.ai.sin.logic.student.StudentEnt;
import ru.ai.sin.logic.student.StudentRepo;
import ru.ai.sin.logic.student.dto.PatchStudentMeReq;
import ru.ai.sin.logic.student.dto.StudentDTO;
import ru.ai.sin.logic.user.UserEnt;
import ru.ai.sin.logic.user.UserRepo;
import ru.ai.sin.models.enums.AccountStatus;
import ru.ai.sin.models.enums.BusynessEnum;
import ru.ai.sin.models.enums.JobSearchStatus;
import ru.ai.sin.models.enums.RoleEnum;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class StudentProfileVersionServiceTest {

    private static final UUID STUDENT_ID = UUID.fromString("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb");
    private static final ZoneId ZONE = ZoneId.of("UTC");

    @Mock
    private StudentProfileVersionRepo versionRepo;
    @Mock
    private StudentRepo studentRepo;
    @Mock
    private UserRepo userRepo;
    @Mock
    private ExperienceRepo experienceRepo;
    @Mock
    private InstitutionRepo institutionRepo;
    @Mock
    private PortfolioRepo portfolioRepo;
    @Mock
    private SkillRepo skillRepo;
    @Mock
    private SpecialityRepo specialityRepo;
    @Mock
    private CompanyRepo companyRepo;
    @Mock
    private EducationRepo educationRepo;
    @Mock
    private SecurityHelper securityHelper;
    @Mock
    private CityCatalog cityCatalog;
    @Mock
    private ru.ai.sin.logic.account.AccountEmailService accountEmailService;

    private final List<StudentProfileVersionEnt> rows = new ArrayList<>();
    private Clock clock;
    private StudentProfileVersionService service;
    private StudentEnt student;
    private UserEnt user;

    @BeforeEach
    void setUp() {
        clock = Clock.fixed(Instant.parse("2026-11-08T12:00:00Z"), ZONE);
        lenient().doAnswer(invocation -> {
            StudentEnt target = invocation.getArgument(0);
            target.setCity(invocation.getArgument(1));
            return null;
        }).when(cityCatalog).restoreFromSnapshot(any(), nullable(String.class));
        ObjectMapper mapper = new ObjectMapper().registerModule(new JavaTimeModule());
        service = new StudentProfileVersionService(
                versionRepo, studentRepo, userRepo, experienceRepo, institutionRepo, portfolioRepo,
                skillRepo, specialityRepo, companyRepo, educationRepo, securityHelper, mapper, cityCatalog, clock,
                accountEmailService);
        student = new StudentEnt();
        student.setId(STUDENT_ID);
        student.setBio("old bio");
        student.setCatalogVisible(true);
        user = new UserEnt(RoleEnum.STUDENT, "s", "student", "hash");
        user.setStudent(student);
        user.setAccountStatus(AccountStatus.APPROVED);
        lenient().when(versionRepo.save(any())).thenAnswer(invocation -> {
            StudentProfileVersionEnt row = invocation.getArgument(0);
            if (row.getId() == null) {
                row.setId(UUID.randomUUID());
            }
            rows.removeIf(existing -> existing.getStudentId().equals(row.getStudentId())
                    && existing.getVersionNumber() == row.getVersionNumber());
            rows.add(row);
            return row;
        });
        lenient().when(versionRepo.findFirstByStudentIdOrderByVersionNumberDesc(any())).thenAnswer(invocation -> latest(invocation.getArgument(0)));
        lenient().when(versionRepo.findByStudentIdOrderByVersionNumberAsc(any())).thenAnswer(invocation -> rows.stream()
                .filter(row -> row.getStudentId().equals(invocation.getArgument(0)))
                .sorted(Comparator.comparingInt(StudentProfileVersionEnt::getVersionNumber))
                .toList());
        lenient().when(versionRepo.findByStudentIdAndVersionNumber(any(), anyInt())).thenAnswer(invocation -> rows.stream()
                .filter(row -> row.getStudentId().equals(invocation.getArgument(0))
                        && row.getVersionNumber() == invocation.getArgument(1, Integer.class))
                .findFirst());
        lenient().when(versionRepo.existsByStudentIdAndStatus(any(), any())).thenAnswer(invocation -> rows.stream()
                .anyMatch(row -> row.getStudentId().equals(invocation.getArgument(0))
                        && row.getStatus() == invocation.getArgument(1)));
        lenient().doAnswer(invocation -> {
            UUID studentId = invocation.getArgument(0);
            StudentProfileVersionStatus status = invocation.getArgument(1);
            rows.removeIf(row -> row.getStudentId().equals(studentId) && row.getStatus() == status);
            return null;
        }).when(versionRepo).deleteByStudentIdAndStatus(any(), any());
        lenient().when(experienceRepo.findAllByStudent_Id(any())).thenReturn(List.of());
        lenient().when(institutionRepo.findAllByStudent_Id(any())).thenReturn(List.of());
        lenient().when(portfolioRepo.findAllByStudent_Id(any())).thenReturn(List.of());
        lenient().when(userRepo.findByStudent_Id(STUDENT_ID)).thenReturn(Optional.of(user));
        lenient().when(userRepo.findByUsernameFetchingLinks("student")).thenReturn(Optional.of(user));
        lenient().when(securityHelper.getCurrentRoleOptional()).thenReturn(Optional.of("STUDENT"));
        lenient().when(securityHelper.getCurrentUsernameOptional()).thenReturn(Optional.of("student"));
        lenient().when(securityHelper.isCurrentUserAdmin()).thenReturn(false);
    }

    @Test
    void beforeFirstApproval_publishedIsMissing() {
        assertThat(service.hasPublishedVersion(STUDENT_ID)).isFalse();
        assertThatThrownBy(() -> service.publishedCard(student)).isInstanceOf(NotFoundException.class);
    }

    @Test
    void firstEditKeepsApprovedTextInCatalog() {
        service.publishOnApprove(student);

        boolean captured = service.captureCardPatch(STUDENT_ID, patch("new bio"));

        assertThat(captured).isTrue();
        assertThat(student.getBio()).isEqualTo("old bio");
        assertThat(user.getAccountStatus()).isEqualTo(AccountStatus.APPROVED);
        assertThat(service.draftCard(student).orElseThrow().bio()).isEqualTo("new bio");
        assertThat(service.publishedCard(student).bio()).isEqualTo("old bio");
    }

    @Test
    void preferenceEditDoesNotOpenDraft() {
        service.publishOnApprove(student);
        when(studentRepo.findById(STUDENT_ID)).thenReturn(Optional.of(student));
        int versions = rows.size();

        service.patchLivePreferences(STUDENT_ID, preferences(JobSearchStatus.LOOKING, BusynessEnum.FREE, BusynessEnum.PROJECT_WORK));

        assertThat(rows).hasSize(versions);
        assertThat(service.draftCard(student)).isEmpty();
        assertThat(user.getAccountStatus()).isEqualTo(AccountStatus.APPROVED);
        assertThat(student.getJobSearchStatus()).isEqualTo(JobSearchStatus.LOOKING);
        assertThat(student.getBusyness()).isEqualTo(BusynessEnum.FREE);
        assertThat(student.getDesiredBusyness()).isEqualTo(BusynessEnum.PROJECT_WORK);
    }

    @Test
    void preferenceEditUpdatesOpenDraftInPlace() {
        service.publishOnApprove(student);
        service.captureCardPatch(STUDENT_ID, patch("new bio"));
        int versions = rows.size();
        int number = rows.stream()
                .filter(row -> row.getStudentId().equals(STUDENT_ID))
                .mapToInt(StudentProfileVersionEnt::getVersionNumber)
                .max()
                .orElseThrow();
        when(studentRepo.findById(STUDENT_ID)).thenReturn(Optional.of(student));

        service.patchLivePreferences(STUDENT_ID, preferences(JobSearchStatus.CONSIDERING, null, null));

        assertThat(rows).hasSize(versions);
        assertThat(rows.stream()
                .filter(row -> row.getStudentId().equals(STUDENT_ID))
                .mapToInt(StudentProfileVersionEnt::getVersionNumber)
                .max()
                .orElseThrow()).isEqualTo(number);
        assertThat(user.getAccountStatus()).isEqualTo(AccountStatus.APPROVED);
        StudentDTO draft = service.draftCard(student).orElseThrow();
        assertThat(draft.bio()).isEqualTo("new bio");
        assertThat(draft.jobSearchStatus()).isEqualTo(JobSearchStatus.CONSIDERING);
    }

    @Test
    void secondEditKeepsTheDraft() {
        service.publishOnApprove(student);
        service.captureCardPatch(STUDENT_ID, patch("new bio"));

        service.captureCardPatch(STUDENT_ID, patch("newer bio"));

        assertThat(service.draftCard(student).orElseThrow().bio()).isEqualTo("newer bio");
    }

    @Test
    void revertWhileRevisingDeletesDraftAndRestoresApproval() {
        service.publishOnApprove(student);
        service.captureCardPatch(STUDENT_ID, patch("new bio"));
        user.setAccountStatus(AccountStatus.IN_REVISION);
        student.setCatalogVisible(false);

        service.revertDraft(STUDENT_ID);

        assertThat(service.draftCard(student)).isEmpty();
        assertThat(user.getAccountStatus()).isEqualTo(AccountStatus.APPROVED);
        assertThat(student.isCatalogVisible()).isTrue();
        assertThat(service.publishedCard(student).bio()).isEqualTo("old bio");
    }

    @Test
    void revertWithoutRevision_isBadRequest() {
        service.publishOnApprove(student);
        service.captureCardPatch(STUDENT_ID, patch("new bio"));

        assertThatThrownBy(() -> service.revertDraft(STUDENT_ID))
                .isInstanceOf(BadRequestException.class);
        assertThat(user.getAccountStatus()).isEqualTo(AccountStatus.APPROVED);
        assertThat(service.draftCard(student)).isPresent();
    }

    @Test
    void versionByNumberReturnsThatSnapshot() {
        service.publishOnApprove(student);
        service.captureCardPatch(STUDENT_ID, patch("new bio"));
        service.captureCardPatch(STUDENT_ID, patch("newer bio"));

        assertThat(service.ownVersion(student, 2).bio()).isEqualTo("new bio");
        assertThat(service.ownVersion(student, 3).bio()).isEqualTo("newer bio");
        assertThat(service.listOwn(STUDENT_ID)).extracting(StudentProfileVersionItemDTO::status)
                .contains("APPROVED", "DRAFT");
        assertThatThrownBy(() -> service.ownVersion(student, 99)).isInstanceOf(NotFoundException.class);
    }

    @Test
    void rejectKeepsPublishedAndMarksDraft() {
        service.publishOnApprove(student);
        service.captureCardPatch(STUDENT_ID, patch("new bio"));

        service.markLatestDraftRejected(STUDENT_ID);
        user.setAccountStatus(AccountStatus.REJECTED);

        assertThat(student.getBio()).isEqualTo("old bio");
        assertThat(service.publishedCard(student).bio()).isEqualTo("old bio");
        assertThat(service.draftCard(student).orElseThrow().bio()).isEqualTo("new bio");
        assertThat(service.listOwn(STUDENT_ID)).extracting(StudentProfileVersionItemDTO::status)
                .contains("APPROVED", "REJECTED");
    }

    @Test
    void editAfterRejectKeepsRejectedSnapshot() {
        service.publishOnApprove(student);
        service.captureCardPatch(STUDENT_ID, patch("rejected bio"));
        service.markLatestDraftRejected(STUDENT_ID);

        service.captureCardPatch(STUDENT_ID, patch("another bio"));

        assertThat(service.listOwn(STUDENT_ID)).extracting(StudentProfileVersionItemDTO::status)
                .contains("REJECTED", "DRAFT");
    }

    @Test
    void approveCopiesDraftIntoLiveRow() {
        service.publishOnApprove(student);
        service.captureCardPatch(STUDENT_ID, patch("new bio that is definitely long enough"));
        when(studentRepo.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        service.publishOnApprove(student);

        assertThat(student.getBio()).isEqualTo("new bio that is definitely long enough");
        assertThat(service.hasPublishedVersion(STUDENT_ID)).isTrue();
    }

    @Test
    void publishedSnapshot_missingStudent_notFound() {
        when(studentRepo.findById(STUDENT_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.publishedSnapshotForAdmin(STUDENT_ID))
                .isInstanceOf(NotFoundException.class)
                .hasMessageContaining("Студент не найден");
    }

    @Test
    void publishedSnapshot_withoutApprovedVersion_notFound() {
        when(studentRepo.findById(STUDENT_ID)).thenReturn(Optional.of(student));

        assertThatThrownBy(() -> service.publishedSnapshotForAdmin(STUDENT_ID))
                .isInstanceOf(NotFoundException.class)
                .hasMessageContaining("Одобренной анкеты ещё нет");
    }

    @Test
    void publishedSnapshot_returnsLatestApprovedLists() {
        ExperienceEnt experience = new ExperienceEnt();
        experience.setId(7L);
        experience.setPosition("Dev");
        PortfolioEnt portfolio = new PortfolioEnt();
        portfolio.setId(3L);
        portfolio.setName("Site");
        portfolio.setLink("https://example.com");
        when(experienceRepo.findAllByStudent_Id(STUDENT_ID)).thenReturn(List.of(experience));
        when(portfolioRepo.findAllByStudent_Id(STUDENT_ID)).thenReturn(List.of(portfolio));
        student.setBio("published bio");
        service.publishOnApprove(student);
        student.setBio("draft bio");
        when(studentRepo.findById(STUDENT_ID)).thenReturn(Optional.of(student));

        var snapshot = service.publishedSnapshotForAdmin(STUDENT_ID);

        assertThat(snapshot.card().bio()).isEqualTo("published bio");
        assertThat(snapshot.experience()).extracting(row -> row.experience().position()).containsExactly("Dev");
        assertThat(snapshot.portfolio()).extracting(PortfolioDTO::name).containsExactly("Site");
        assertThat(snapshot.education()).isEmpty();
    }

    @Test
    void otherStudentCannotOpenVersion() {
        service.publishOnApprove(student);
        when(securityHelper.getCurrentUsernameOptional()).thenReturn(Optional.of("other"));
        UserEnt other = new UserEnt(RoleEnum.STUDENT, "o", "other", "hash");
        StudentEnt otherStudent = new StudentEnt();
        otherStudent.setId(UUID.randomUUID());
        other.setStudent(otherStudent);
        when(userRepo.findByUsernameFetchingLinks("other")).thenReturn(Optional.of(other));

        assertThatThrownBy(() -> service.listOwn(STUDENT_ID)).isInstanceOf(NotFoundException.class);
    }

    private StudentProfileVersionService rebuild() {
        ObjectMapper mapper = new ObjectMapper().registerModule(new JavaTimeModule());
        return new StudentProfileVersionService(
                versionRepo, studentRepo, userRepo, experienceRepo, institutionRepo, portfolioRepo,
                skillRepo, specialityRepo, companyRepo, educationRepo, securityHelper, mapper, cityCatalog, clock,
                accountEmailService);
    }

    private Optional<StudentProfileVersionEnt> latest(UUID studentId) {
        return rows.stream()
                .filter(row -> row.getStudentId().equals(studentId))
                .max(Comparator.comparingInt(StudentProfileVersionEnt::getVersionNumber));
    }

    private static PatchStudentMeReq patch(String bio) {
        return new PatchStudentMeReq(
                null, null, null, bio, null, null, null, null,
                null, null, null, null, null, null, null, null,
                null, null, null, null);
    }

    private static PatchStudentMeReq preferences(
            JobSearchStatus status,
            BusynessEnum busyness,
            BusynessEnum desired
    ) {
        return new PatchStudentMeReq(
                null, null, null, null, null, busyness, desired, status,
                null, null, null, null, null, null, null, null,
                null, null, null, null);
    }
}
