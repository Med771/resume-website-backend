package ru.ai.sin.logic.recruitment;

import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import ru.ai.sin.exception.models.BadRequestException;
import ru.ai.sin.exception.models.ConflictException;
import ru.ai.sin.exception.models.ForbiddenException;
import ru.ai.sin.exception.models.NotFoundException;
import ru.ai.sin.logic.city.CityEnt;
import ru.ai.sin.logic.recruitment.dto.FilterRecruitmentRequestReq;
import ru.ai.sin.logic.recruitment.dto.RecruitmentRequestDTO;
import ru.ai.sin.logic.recruitment.dto.RecruitmentResponseDTO;
import ru.ai.sin.logic.recruitment.dto.SaveRecruitmentDraftReq;
import ru.ai.sin.logic.recruitment.dto.UpsertRecruitmentRequestReq;
import ru.ai.sin.logic.skill.SkillRepo;
import ru.ai.sin.logic.city.CityRepo;
import ru.ai.sin.logic.speciality.SpecialityEnt;
import ru.ai.sin.logic.recruiter.RecruiterEnt;
import ru.ai.sin.logic.recruiter.RecruiterRepo;
import ru.ai.sin.logic.speciality.SpecialityRepo;
import ru.ai.sin.logic.student.StudentEnt;
import ru.ai.sin.logic.student.StudentRepo;
import ru.ai.sin.logic.student.version.StudentProfileVersionService;
import ru.ai.sin.logic.user.UserEnt;
import ru.ai.sin.logic.user.UserRepo;
import ru.ai.sin.models.PageResponse;
import ru.ai.sin.models.enums.AccountStatus;
import ru.ai.sin.models.enums.CooperationFormat;
import ru.ai.sin.models.enums.RecruitmentEngagement;
import ru.ai.sin.models.enums.RecruitmentPayPeriod;
import ru.ai.sin.models.enums.RecruitmentRequestStatus;
import ru.ai.sin.models.enums.RecruitmentResponseStatus;
import ru.ai.sin.models.enums.RecruitmentSalaryTax;
import ru.ai.sin.models.enums.RoleEnum;
import ru.ai.sin.tools.UserTools;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RecruitmentRequestServiceTest {

    @Mock
    private RecruitmentRequestRepo requestRepo;
    @Mock
    private RecruitmentRequestSpecialityRepo specialityLinkRepo;
    @Mock
    private RecruitmentRequestCityRepo cityLinkRepo;
    @Mock
    private RecruitmentRequestSkillRepo skillLinkRepo;
    @Mock
    private RecruitmentResponseRepo responseRepo;
    @Mock
    private SpecialityRepo specialityRepo;
    @Mock
    private CityRepo cityRepo;
    @Mock
    private SkillRepo skillRepo;
    @Mock
    private RecruiterRepo recruiterRepo;
    @Mock
    private StudentRepo studentRepo;
    @Mock
    private UserRepo userRepo;
    @Mock
    private UserTools userTools;
    @Mock
    private StudentProfileVersionService profileVersions;

    private RecruitmentRequestService service;

    private final UUID requestId = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
    private final UUID recruiterId = UUID.fromString("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb");
    private final UUID otherRecruiterId = UUID.fromString("cccccccc-cccc-cccc-cccc-cccccccccccc");
    private final UUID studentId = UUID.fromString("dddddddd-dddd-dddd-dddd-dddddddddddd");
    private final UUID responseId = UUID.fromString("eeeeeeee-eeee-eeee-eeee-eeeeeeeeeeee");
    private Predicate openWindow;
    private Predicate closedForResponder;

    @BeforeEach
    void setUp() {
        service = new RecruitmentRequestService(
                requestRepo, specialityLinkRepo, cityLinkRepo, skillLinkRepo, responseRepo,
                specialityRepo, cityRepo, skillRepo, recruiterRepo, studentRepo, userRepo, userTools, profileVersions);
    }

    @Test
    void create_recruiterTitle_returnedInsteadOfProfileCompany() {
        when(userTools.findCurrentUserFetchingLinks()).thenReturn(Optional.of(recruiter(AccountStatus.APPROVED, recruiterId)));
        when(requestRepo.save(any())).thenAnswer(invocation -> {
            RecruitmentRequestEnt saved = invocation.getArgument(0);
            saved.setId(requestId);
            return saved;
        });
        stubPlaces();
        profileCompany("Контур");

        RecruitmentRequestDTO dto = service.create(requestWithTitle("Career Track"));

        assertThat(savedRequest().getCompanyName()).isEqualTo("Career Track");
        assertThat(dto.companyName()).isEqualTo("Career Track");
        assertThat(dto.title()).isEqualTo("Career Track");
        assertThat(dto.recruiterCompanyName()).isEqualTo("Контур");
    }

    @Test
    void create_recruiterTitleField_savedWhenCompanyNameEmpty() {
        when(userTools.findCurrentUserFetchingLinks()).thenReturn(Optional.of(recruiter(AccountStatus.APPROVED, recruiterId)));
        stubSave();
        stubPlaces();
        profileCompany("Контур");

        RecruitmentRequestDTO dto = service.create(requestWithExplicitTitle("Career Track"));

        assertThat(savedRequest().getCompanyName()).isEqualTo("Career Track");
        assertThat(dto.companyName()).isEqualTo("Career Track");
        assertThat(dto.title()).isEqualTo("Career Track");
        assertThat(dto.recruiterCompanyName()).isEqualTo("Контур");
    }

    @Test
    void saveDraft_recruiterTitle_returnedInsteadOfProfileCompany() {
        when(userTools.findCurrentUserFetchingLinks()).thenReturn(Optional.of(recruiter(AccountStatus.APPROVED, recruiterId)));
        when(requestRepo.save(any())).thenAnswer(invocation -> {
            RecruitmentRequestEnt saved = invocation.getArgument(0);
            saved.setId(requestId);
            return saved;
        });
        stubPlaces();
        profileCompany("Контур");

        RecruitmentRequestDTO dto = service.saveDraft(draftWithTitle("Career Track"));

        assertThat(savedRequest().getCompanyName()).isEqualTo("Career Track");
        assertThat(dto.companyName()).isEqualTo("Career Track");
    }

    @Test
    void update_recruiterTitle_returnedInsteadOfProfileCompany() {
        when(userTools.findCurrentUserFetchingLinks()).thenReturn(Optional.of(recruiter(AccountStatus.APPROVED, recruiterId)));
        RecruitmentRequestEnt request = openRequest();
        when(requestRepo.findById(requestId)).thenReturn(Optional.of(request));
        when(requestRepo.save(request)).thenReturn(request);
        stubPlaces();
        profileCompany("Контур");

        RecruitmentRequestDTO dto = service.update(requestId, draftWithTitle("  Career Track  "));

        assertThat(request.getCompanyName()).isEqualTo("Career Track");
        assertThat(dto.companyName()).isEqualTo("Career Track");
    }

    @Test
    void saveDraft_blankTitle_fallsBackToProfileCompany() {
        when(userTools.findCurrentUserFetchingLinks()).thenReturn(Optional.of(recruiter(AccountStatus.APPROVED, recruiterId)));
        when(requestRepo.save(any())).thenAnswer(invocation -> {
            RecruitmentRequestEnt saved = invocation.getArgument(0);
            saved.setId(requestId);
            return saved;
        });
        stubPlaces();
        profileCompany("Контур");

        RecruitmentRequestDTO dto = service.saveDraft(draftWithTitle("  "));

        assertThat(savedRequest().getCompanyName()).isNull();
        assertThat(dto.companyName()).isEqualTo("Контур");
        assertThat(dto.title()).isEqualTo("Контур");
        assertThat(dto.recruiterCompanyName()).isEqualTo("Контур");
    }

    @Test
    void publish_adminWithoutTitle_badRequest() {
        UserEnt admin = new UserEnt();
        admin.setRole(RoleEnum.ADMIN);
        when(userTools.findCurrentUserFetchingLinks()).thenReturn(Optional.of(admin));
        RecruitmentRequestEnt request = openRequest();
        request.setRecruiterId(null);
        request.setCompanyName(" ");
        request.setStatus(RecruitmentRequestStatus.DRAFT);
        when(requestRepo.findById(requestId)).thenReturn(Optional.of(request));

        assertThatThrownBy(() -> service.publish(requestId))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("компани");
        verify(requestRepo, never()).save(any());
    }

    @Test
    void create_unapprovedRecruiter_forbidden() {
        when(userTools.findCurrentUserFetchingLinks()).thenReturn(Optional.of(recruiter(AccountStatus.PENDING_APPROVAL, recruiterId)));

        assertThatThrownBy(() -> service.create(sampleReq()))
                .isInstanceOf(ForbiddenException.class);
        verify(requestRepo, never()).save(any());
    }

    @Test
    void create_adminWithoutRecruiterAndCompany_badRequest() {
        when(userTools.findCurrentUserFetchingLinks()).thenReturn(Optional.of(admin()));

        assertThatThrownBy(() -> service.create(sampleReq()))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("компани");
        verify(requestRepo, never()).save(any());
    }

    @Test
    void create_adminWithoutRecruiter_ownRequest() {
        when(userTools.findCurrentUserFetchingLinks()).thenReturn(Optional.of(admin()));
        stubSave();
        stubPlaces();

        RecruitmentRequestDTO dto = service.create(requestWithTitle("Карьерный центр"));

        assertThat(savedRequest().getRecruiterId()).isNull();
        assertThat(dto.recruiterId()).isNull();
        assertThat(dto.companyName()).isEqualTo("Карьерный центр");
        assertThat(dto.title()).isEqualTo("Карьерный центр");
        assertThat(dto.recruiterCompanyName()).isNull();
    }

    @Test
    void create_adminForApprovedRecruiter_withoutCompany_usesProfile() {
        when(userTools.findCurrentUserFetchingLinks()).thenReturn(Optional.of(admin()));
        stubApprovedRecruiterCard();
        stubSave();
        stubPlaces();
        profileCompany("Контур");

        RecruitmentRequestDTO dto = service.create(requestForRecruiter(recruiterId, null));

        assertThat(savedRequest().getRecruiterId()).isEqualTo(recruiterId);
        assertThat(dto.recruiterId()).isEqualTo(recruiterId);
        assertThat(dto.companyName()).isEqualTo("Контур");
        assertThat(dto.title()).isEqualTo("Контур");
        assertThat(dto.recruiterCompanyName()).isEqualTo("Контур");
    }

    @Test
    void saveDraft_adminForApprovedRecruiter_withoutCompany() {
        when(userTools.findCurrentUserFetchingLinks()).thenReturn(Optional.of(admin()));
        stubApprovedRecruiterCard();
        stubSave();
        profileCompany("Контур");

        RecruitmentRequestDTO dto = service.saveDraft(draftForRecruiter(recruiterId));

        assertThat(savedRequest().getRecruiterId()).isEqualTo(recruiterId);
        assertThat(dto.status()).isEqualTo(RecruitmentRequestStatus.DRAFT);
        assertThat(dto.companyName()).isEqualTo("Контур");
    }

    @Test
    void create_adminUnknownRecruiter_notFound() {
        when(userTools.findCurrentUserFetchingLinks()).thenReturn(Optional.of(admin()));
        when(recruiterRepo.existsById(recruiterId)).thenReturn(false);

        assertThatThrownBy(() -> service.create(requestForRecruiter(recruiterId, null)))
                .isInstanceOf(NotFoundException.class)
                .hasMessage("Работодатель не найден");
        verify(requestRepo, never()).save(any());
    }

    @Test
    void create_adminUnapprovedRecruiter_badRequest() {
        when(userTools.findCurrentUserFetchingLinks()).thenReturn(Optional.of(admin()));
        when(recruiterRepo.existsById(recruiterId)).thenReturn(true);
        when(userRepo.findByRecruiter_Id(recruiterId))
                .thenReturn(Optional.of(recruiter(AccountStatus.PENDING_APPROVAL, recruiterId)));

        assertThatThrownBy(() -> service.create(requestForRecruiter(recruiterId, null)))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("Работодатель ещё не одобрен");
        verify(requestRepo, never()).save(any());
    }

    @Test
    void create_recruiterIgnoresForeignRecruiterId() {
        when(userTools.findCurrentUserFetchingLinks()).thenReturn(Optional.of(recruiter(AccountStatus.APPROVED, recruiterId)));
        stubSave();
        stubPlaces();

        RecruitmentRequestDTO dto = service.create(requestForRecruiter(otherRecruiterId, "Career Track"));

        assertThat(savedRequest().getRecruiterId()).isEqualTo(recruiterId);
        assertThat(dto.recruiterId()).isEqualTo(recruiterId);
    }

    @Test
    void getById_recruiterSeesRequestCreatedByAdmin() {
        when(userTools.findCurrentUserFetchingLinks()).thenReturn(Optional.of(recruiter(AccountStatus.APPROVED, recruiterId)));
        when(requestRepo.findById(requestId)).thenReturn(Optional.of(openRequest()));

        assertThat(service.getById(requestId).recruiterId()).isEqualTo(recruiterId);
    }

    @Test
    void publish_adminCreatedRecruiterDraft_withoutCompany() {
        when(userTools.findCurrentUserFetchingLinks()).thenReturn(Optional.of(admin()));
        RecruitmentRequestEnt request = openRequest();
        request.setStatus(RecruitmentRequestStatus.DRAFT);
        request.setCompanyName(null);
        when(requestRepo.findById(requestId)).thenReturn(Optional.of(request));
        RecruitmentRequestSpecialityEnt speciality = new RecruitmentRequestSpecialityEnt();
        speciality.setSpecialityId(1L);
        RecruitmentRequestCityEnt city = new RecruitmentRequestCityEnt();
        city.setCityId(1L);
        when(specialityLinkRepo.findByRecruitmentRequestId(requestId)).thenReturn(List.of(speciality));
        when(cityLinkRepo.findByRecruitmentRequestId(requestId)).thenReturn(List.of(city));
        when(requestRepo.save(request)).thenReturn(request);
        profileCompany("Контур");

        RecruitmentRequestDTO dto = service.publish(requestId);

        assertThat(dto.status()).isEqualTo(RecruitmentRequestStatus.OPEN);
        assertThat(dto.recruiterId()).isEqualTo(recruiterId);
        assertThat(dto.companyName()).isEqualTo("Контур");
    }

    @Test
    void update_adminRecruiterRequest_withoutCompany() {
        when(userTools.findCurrentUserFetchingLinks()).thenReturn(Optional.of(admin()));
        RecruitmentRequestEnt request = openRequest();
        when(requestRepo.findById(requestId)).thenReturn(Optional.of(request));
        when(requestRepo.save(request)).thenReturn(request);
        stubPlaces();
        profileCompany("Контур");

        RecruitmentRequestDTO dto = service.update(requestId, draftWithTitle(null));

        assertThat(request.getRecruiterId()).isEqualTo(recruiterId);
        assertThat(request.getCompanyName()).isNull();
        assertThat(dto.companyName()).isEqualTo("Контур");
    }

    @Test
    void saveDraft_withoutTasks_persistsDraft() {
        when(userTools.findCurrentUserFetchingLinks()).thenReturn(Optional.of(recruiter(AccountStatus.APPROVED, recruiterId)));
        when(requestRepo.save(any())).thenAnswer(invocation -> {
            RecruitmentRequestEnt saved = invocation.getArgument(0);
            saved.setId(requestId);
            return saved;
        });

        RecruitmentRequestDTO dto = service.saveDraft(new SaveRecruitmentDraftReq(
                null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null));

        assertThat(dto.status()).isEqualTo(RecruitmentRequestStatus.DRAFT);
        assertThat(dto.tasks()).isNull();
        assertThat(dto.paid()).isFalse();
    }

    @Test
    void getById_draft_notFoundForStudent() {
        when(userTools.findCurrentUserFetchingLinks()).thenReturn(Optional.of(student(AccountStatus.APPROVED)));
        RecruitmentRequestEnt request = openRequest();
        request.setStatus(RecruitmentRequestStatus.DRAFT);
        when(requestRepo.findById(requestId)).thenReturn(Optional.of(request));

        assertThatThrownBy(() -> service.getById(requestId))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void publish_withoutSpecialities_badRequest() {
        when(userTools.findCurrentUserFetchingLinks()).thenReturn(Optional.of(recruiter(AccountStatus.APPROVED, recruiterId)));
        RecruitmentRequestEnt request = openRequest();
        request.setStatus(RecruitmentRequestStatus.DRAFT);
        when(requestRepo.findById(requestId)).thenReturn(Optional.of(request));

        assertThatThrownBy(() -> service.publish(requestId))
                .isInstanceOf(BadRequestException.class);
        verify(requestRepo, never()).save(any());
    }

    @Test
    void publish_setsPublishedFromWhenMissing() {
        when(userTools.findCurrentUserFetchingLinks()).thenReturn(Optional.of(recruiter(AccountStatus.APPROVED, recruiterId)));
        RecruitmentRequestEnt request = openRequest();
        request.setStatus(RecruitmentRequestStatus.DRAFT);
        request.setPublishedFrom(null);
        when(requestRepo.findById(requestId)).thenReturn(Optional.of(request));
        RecruitmentRequestSpecialityEnt speciality = new RecruitmentRequestSpecialityEnt();
        speciality.setSpecialityId(1L);
        RecruitmentRequestCityEnt city = new RecruitmentRequestCityEnt();
        city.setCityId(1L);
        when(specialityLinkRepo.findByRecruitmentRequestId(requestId)).thenReturn(java.util.List.of(speciality));
        when(cityLinkRepo.findByRecruitmentRequestId(requestId)).thenReturn(java.util.List.of(city));
        when(requestRepo.save(request)).thenReturn(request);

        RecruitmentRequestDTO dto = service.publish(requestId);

        assertThat(dto.status()).isEqualTo(RecruitmentRequestStatus.OPEN);
        assertThat(dto.publishedFrom()).isNotNull();
        assertThat(dto.publishedTo()).isNull();
    }

    @Test
    void publish_cityDoesNotMatter_withoutCities() {
        when(userTools.findCurrentUserFetchingLinks()).thenReturn(Optional.of(recruiter(AccountStatus.APPROVED, recruiterId)));
        RecruitmentRequestEnt request = openRequest();
        request.setStatus(RecruitmentRequestStatus.DRAFT);
        request.setCityDoesNotMatter(true);
        when(requestRepo.findById(requestId)).thenReturn(Optional.of(request));
        RecruitmentRequestSpecialityEnt speciality = new RecruitmentRequestSpecialityEnt();
        speciality.setSpecialityId(1L);
        when(specialityLinkRepo.findByRecruitmentRequestId(requestId)).thenReturn(List.of(speciality));
        when(cityLinkRepo.findByRecruitmentRequestId(requestId)).thenReturn(List.of());
        when(requestRepo.save(request)).thenReturn(request);

        RecruitmentRequestDTO dto = service.publish(requestId);

        assertThat(dto.status()).isEqualTo(RecruitmentRequestStatus.OPEN);
        assertThat(dto.cityDoesNotMatter()).isTrue();
    }

    @Test
    void saveDraft_cityDoesNotMatter_isStored() {
        when(userTools.findCurrentUserFetchingLinks()).thenReturn(Optional.of(recruiter(AccountStatus.APPROVED, recruiterId)));
        when(requestRepo.save(any())).thenAnswer(invocation -> {
            RecruitmentRequestEnt saved = invocation.getArgument(0);
            saved.setId(requestId);
            return saved;
        });

        RecruitmentRequestDTO dto = service.saveDraft(new SaveRecruitmentDraftReq(
                null, null, null, null, null, null, null, null, null, null, null, null, null, null,
                null, null, null, null, null, true, null, null, null, null));

        assertThat(savedRequest().isCityDoesNotMatter()).isTrue();
        assertThat(dto.cityDoesNotMatter()).isTrue();
    }

    @Test
    void filter_student_ordersMatchesFirst() {
        UserEnt user = student(AccountStatus.APPROVED);
        CityEnt city = new CityEnt();
        city.setId(7L);
        SpecialityEnt speciality = new SpecialityEnt();
        speciality.setId(3L);
        user.getStudent().setCityCatalog(city);
        user.getStudent().setSpeciality(speciality);
        when(userTools.findCurrentUserFetchingLinks()).thenReturn(Optional.of(user));
        when(requestRepo.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(openRequest())));

        service.filter(PageRequest.of(0, 20), null);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Specification<RecruitmentRequestEnt>> captor = ArgumentCaptor.forClass(Specification.class);
        ArgumentCaptor<Pageable> page = ArgumentCaptor.forClass(Pageable.class);
        verify(requestRepo).findAll(captor.capture(), page.capture());
        assertThat(page.getValue().getSort().isUnsorted()).isTrue();
        assertThat(captor.getValue()).isNotNull();
    }

    @Test
    void filter_recruiter_keepsCreatedAtOrder() {
        when(userTools.findCurrentUserFetchingLinks()).thenReturn(Optional.of(recruiter(AccountStatus.APPROVED, recruiterId)));
        when(requestRepo.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of()));

        service.filter(PageRequest.of(0, 20), null);

        ArgumentCaptor<Pageable> page = ArgumentCaptor.forClass(Pageable.class);
        verify(requestRepo).findAll(any(Specification.class), page.capture());
        assertThat(page.getValue().getSort().getOrderFor("timestamps.createdAt").isDescending()).isTrue();
    }

    @Test
    void saveDraft_paidFalse_clearsSalary() {
        when(userTools.findCurrentUserFetchingLinks()).thenReturn(Optional.of(recruiter(AccountStatus.APPROVED, recruiterId)));
        when(requestRepo.save(any())).thenAnswer(invocation -> {
            RecruitmentRequestEnt saved = invocation.getArgument(0);
            saved.setId(requestId);
            return saved;
        });

        RecruitmentRequestDTO dto = service.saveDraft(new SaveRecruitmentDraftReq(
                null, null, null, null, null, null, null, null, null, null, null, null, null, null,
                false, 100000, null, null, null, null, null, null, null, null));

        assertThat(dto.paid()).isFalse();
        assertThat(dto.salary()).isNull();
    }

    @Test
    void saveDraft_paidSalaryOnly_leavesPayFieldsNull() {
        stubDraftSave();

        RecruitmentRequestDTO dto = service.saveDraft(paidDraft(50000, null, null, null, null));

        assertThat(dto.salary()).isEqualTo(50000);
        assertThat(dto.payPeriod()).isNull();
        assertThat(dto.salaryTax()).isNull();
    }

    @Test
    void saveDraft_payPeriodAndTax_areStored() {
        stubDraftSave();

        RecruitmentRequestDTO hour = service.saveDraft(paidDraft(1000, RecruitmentPayPeriod.HOUR, RecruitmentSalaryTax.GROSS, null, null));
        RecruitmentRequestDTO day = service.saveDraft(paidDraft(3000, RecruitmentPayPeriod.DAY, RecruitmentSalaryTax.NET, null, null));
        RecruitmentRequestDTO month = service.saveDraft(paidDraft(80000, RecruitmentPayPeriod.MONTH, RecruitmentSalaryTax.GROSS, null, null));

        assertThat(hour.payPeriod()).isEqualTo(RecruitmentPayPeriod.HOUR);
        assertThat(hour.salaryTax()).isEqualTo(RecruitmentSalaryTax.GROSS);
        assertThat(day.payPeriod()).isEqualTo(RecruitmentPayPeriod.DAY);
        assertThat(day.salaryTax()).isEqualTo(RecruitmentSalaryTax.NET);
        assertThat(month.payPeriod()).isEqualTo(RecruitmentPayPeriod.MONTH);
    }

    @Test
    void saveDraft_projectPay_requiresProjectRequest() {
        stubDraftSave();

        assertThatThrownBy(() -> service.saveDraft(paidDraft(
                50000, RecruitmentPayPeriod.PROJECT, RecruitmentSalaryTax.NET,
                CooperationFormat.INTERNSHIP, RecruitmentEngagement.FULL_TIME)))
                .isInstanceOf(BadRequestException.class);

        RecruitmentRequestDTO byEngagement = service.saveDraft(paidDraft(
                50000, RecruitmentPayPeriod.PROJECT, RecruitmentSalaryTax.NET,
                CooperationFormat.INTERNSHIP, RecruitmentEngagement.PROJECT_WORK));
        RecruitmentRequestDTO byFormat = service.saveDraft(paidDraft(
                50000, RecruitmentPayPeriod.PROJECT, RecruitmentSalaryTax.GROSS,
                CooperationFormat.SEMESTER_PROJECT, RecruitmentEngagement.FULL_TIME));

        assertThat(byEngagement.payPeriod()).isEqualTo(RecruitmentPayPeriod.PROJECT);
        assertThat(byFormat.payPeriod()).isEqualTo(RecruitmentPayPeriod.PROJECT);
    }

    @Test
    void saveDraft_unpaid_clearsPayFields() {
        stubDraftSave();

        RecruitmentRequestDTO dto = service.saveDraft(new SaveRecruitmentDraftReq(
                null, null, null, null, null, null, null, null, null, null, null, null, null, null,
                false, 100000, null, null, null, null, RecruitmentPayPeriod.HOUR, RecruitmentSalaryTax.GROSS, null, null));

        assertThat(dto.salary()).isNull();
        assertThat(dto.payPeriod()).isNull();
        assertThat(dto.salaryTax()).isNull();
    }

    @Test
    void getById_foreignRequest_notFoundForRecruiter() {
        when(userTools.findCurrentUserFetchingLinks()).thenReturn(Optional.of(recruiter(AccountStatus.APPROVED, recruiterId)));
        RecruitmentRequestEnt request = openRequest();
        request.setRecruiterId(otherRecruiterId);
        when(requestRepo.findById(requestId)).thenReturn(Optional.of(request));

        assertThatThrownBy(() -> service.getById(requestId))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void getById_studentWithoutPublishedVersion_returnsOpenRequest() {
        when(userTools.findCurrentUserFetchingLinks()).thenReturn(Optional.of(student(AccountStatus.PENDING_APPROVAL)));
        when(requestRepo.findById(requestId)).thenReturn(Optional.of(openRequest()));

        assertThat(service.getById(requestId).status()).isEqualTo(RecruitmentRequestStatus.OPEN);
        verify(profileVersions, never()).hasPublishedVersion(any());
    }

    @Test
    void filter_studentWithoutPublishedVersion_seesOpenRequests() {
        when(userTools.findCurrentUserFetchingLinks()).thenReturn(Optional.of(student(AccountStatus.PENDING_APPROVAL)));
        when(requestRepo.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(openRequest())));

        PageResponse<RecruitmentRequestDTO> page = service.filter(PageRequest.of(0, 20), null);

        assertThat(page.data()).extracting(RecruitmentRequestDTO::id).containsExactly(requestId);
        verify(profileVersions, never()).hasPublishedVersion(any());
    }

    @Test
    void filter_studentWithoutStatus_keepsOpenWindow() {
        when(userTools.findCurrentUserFetchingLinks()).thenReturn(Optional.of(student(AccountStatus.APPROVED)));
        when(requestRepo.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(openRequest())));

        service.filter(PageRequest.of(0, 20), null);

        assertThat(capturedStudentSpec().toPredicate(requestRoot(), mock(CriteriaQuery.class), openWindowCriteria()))
                .isSameAs(openWindow);
    }

    @Test
    void filter_studentClosed_onlyRequestsTheyRespondedTo() {
        when(userTools.findCurrentUserFetchingLinks()).thenReturn(Optional.of(student(AccountStatus.APPROVED)));
        RecruitmentRequestEnt closed = openRequest();
        closed.setStatus(RecruitmentRequestStatus.CLOSED);
        when(requestRepo.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(closed)));

        PageResponse<RecruitmentRequestDTO> page = service.filter(
                PageRequest.of(0, 20), closedFilter());

        assertThat(page.data()).extracting(RecruitmentRequestDTO::status)
                .containsExactly(RecruitmentRequestStatus.CLOSED);
        assertThat(capturedStudentSpec().toPredicate(requestRoot(), closedQuery(), closedCriteria()))
                .isSameAs(closedForResponder);
    }

    @Test
    void getById_closedWithResponse_returnsCardAndOwnResponse() {
        when(userTools.findCurrentUserFetchingLinks()).thenReturn(Optional.of(student(AccountStatus.APPROVED)));
        RecruitmentRequestEnt closed = openRequest();
        closed.setStatus(RecruitmentRequestStatus.CLOSED);
        when(requestRepo.findById(requestId)).thenReturn(Optional.of(closed));
        when(responseRepo.existsByRecruitmentRequestIdAndStudentId(requestId, studentId)).thenReturn(true);
        RecruitmentResponseEnt own = response(responseId);
        own.getTimestamps().setCreatedAt(LocalDateTime.of(2026, 12, 10, 12, 0));
        when(responseRepo.findByRecruitmentRequestIdAndStudentId(requestId, studentId)).thenReturn(Optional.of(own));

        assertThat(service.getById(requestId).status()).isEqualTo(RecruitmentRequestStatus.CLOSED);
        assertThat(service.listResponses(requestId)).extracting(RecruitmentResponseDTO::createdAt)
                .containsExactly(own.getTimestamps().getCreatedAt());
    }

    @Test
    void getById_closedWithoutResponse_notFoundAndAbsentFromClosedList() {
        when(userTools.findCurrentUserFetchingLinks()).thenReturn(Optional.of(student(AccountStatus.APPROVED)));
        RecruitmentRequestEnt closed = openRequest();
        closed.setStatus(RecruitmentRequestStatus.CLOSED);
        when(requestRepo.findById(requestId)).thenReturn(Optional.of(closed));
        when(responseRepo.existsByRecruitmentRequestIdAndStudentId(requestId, studentId)).thenReturn(false);
        when(requestRepo.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of()));

        assertThatThrownBy(() -> service.getById(requestId)).isInstanceOf(NotFoundException.class);
        assertThat(service.filter(PageRequest.of(0, 20), closedFilter()).data())
                .isEmpty();
        assertThat(capturedStudentSpec().toPredicate(requestRoot(), closedQuery(), closedCriteria()))
                .isSameAs(closedForResponder);
    }

    @Test
    void respond_closed_notFound() {
        when(userTools.findCurrentUserFetchingLinks()).thenReturn(Optional.of(student(AccountStatus.APPROVED)));
        when(profileVersions.hasPublishedVersion(studentId)).thenReturn(true);
        RecruitmentRequestEnt closed = openRequest();
        closed.setStatus(RecruitmentRequestStatus.CLOSED);
        when(requestRepo.findById(requestId)).thenReturn(Optional.of(closed));

        assertThatThrownBy(() -> service.respond(requestId)).isInstanceOf(NotFoundException.class);
        verify(responseRepo, never()).save(any());
    }

    @Test
    void delete_ownerMarksDeletedAndHidesIt() {
        when(userTools.findCurrentUserFetchingLinks()).thenReturn(Optional.of(recruiter(AccountStatus.APPROVED, recruiterId)));
        RecruitmentRequestEnt request = openRequest();
        when(requestRepo.findById(requestId)).thenReturn(Optional.of(request));
        when(requestRepo.save(request)).thenReturn(request);

        service.delete(requestId);

        assertThat(request.getStatus()).isEqualTo(RecruitmentRequestStatus.DELETED);
        assertThatThrownBy(() -> service.getById(requestId)).isInstanceOf(NotFoundException.class);

        when(userTools.findCurrentUserFetchingLinks()).thenReturn(Optional.of(student(AccountStatus.APPROVED)));
        assertThatThrownBy(() -> service.getById(requestId)).isInstanceOf(NotFoundException.class);
    }

    @Test
    void filter_recruiterOmitsDeleted() {
        when(userTools.findCurrentUserFetchingLinks()).thenReturn(Optional.of(recruiter(AccountStatus.APPROVED, recruiterId)));
        when(requestRepo.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of()));

        assertThat(service.filter(PageRequest.of(0, 20), null).data()).isEmpty();
        assertThat(service.filter(PageRequest.of(0, 20), new FilterRecruitmentRequestReq(RecruitmentRequestStatus.DELETED, null, null, null, null)).data())
                .isEmpty();

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Specification<RecruitmentRequestEnt>> captor = ArgumentCaptor.forClass(Specification.class);
        verify(requestRepo, times(2)).findAll(captor.capture(), any(Pageable.class));

        @SuppressWarnings("unchecked")
        Root<RecruitmentRequestEnt> root = mock(Root.class);
        @SuppressWarnings("unchecked")
        Path<Object> status = mock(Path.class);
        @SuppressWarnings("unchecked")
        Path<Object> owner = mock(Path.class);
        when(root.get("status")).thenReturn(status);
        when(root.get("recruiterId")).thenReturn(owner);
        CriteriaBuilder criteria = mock(CriteriaBuilder.class);
        Predicate own = mock(Predicate.class);
        Predicate notDeleted = mock(Predicate.class);
        Predicate visible = mock(Predicate.class);
        Predicate nothing = mock(Predicate.class);
        when(criteria.equal(owner, recruiterId)).thenReturn(own);
        when(criteria.notEqual(status, RecruitmentRequestStatus.DELETED)).thenReturn(notDeleted);
        when(criteria.and(own, notDeleted)).thenReturn(visible);
        when(criteria.disjunction()).thenReturn(nothing);
        CriteriaQuery<?> query = mock(CriteriaQuery.class);

        assertThat(captor.getAllValues().get(0).toPredicate(root, query, criteria)).isSameAs(visible);
        assertThat(captor.getAllValues().get(1).toPredicate(root, query, criteria)).isSameAs(nothing);
    }

    @Test
    void getById_adminSeesDeleted() {
        UserEnt admin = new UserEnt();
        admin.setRole(RoleEnum.ADMIN);
        when(userTools.findCurrentUserFetchingLinks()).thenReturn(Optional.of(admin));
        RecruitmentRequestEnt request = openRequest();
        request.setStatus(RecruitmentRequestStatus.DELETED);
        when(requestRepo.findById(requestId)).thenReturn(Optional.of(request));
        when(requestRepo.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(request)));

        assertThat(service.getById(requestId).status()).isEqualTo(RecruitmentRequestStatus.DELETED);
        assertThat(service.filter(PageRequest.of(0, 20), null).data())
                .extracting(RecruitmentRequestDTO::status)
                .containsExactly(RecruitmentRequestStatus.DELETED);
    }

    @Test
    void deleteAgainAndArchive_deletedStaysHidden() {
        UserEnt admin = new UserEnt();
        admin.setRole(RoleEnum.ADMIN);
        when(userTools.findCurrentUserFetchingLinks()).thenReturn(Optional.of(admin));
        RecruitmentRequestEnt request = openRequest();
        request.setStatus(RecruitmentRequestStatus.DELETED);
        when(requestRepo.findById(requestId)).thenReturn(Optional.of(request));

        assertThatThrownBy(() -> service.delete(requestId))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("Заявка уже удалена");
        assertThatThrownBy(() -> service.archive(requestId))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("Удалённую заявку нельзя менять");
        assertThat(request.getStatus()).isEqualTo(RecruitmentRequestStatus.DELETED);
        verify(requestRepo, never()).save(any());

        when(userTools.findCurrentUserFetchingLinks()).thenReturn(Optional.of(recruiter(AccountStatus.APPROVED, recruiterId)));
        assertThatThrownBy(() -> service.getById(requestId)).isInstanceOf(NotFoundException.class);
    }

    @Test
    void respond_withoutPublishedVersion_forbidden() {
        when(userTools.findCurrentUserFetchingLinks()).thenReturn(Optional.of(student(AccountStatus.PENDING_APPROVAL)));
        when(profileVersions.hasPublishedVersion(studentId)).thenReturn(false);

        assertThatThrownBy(() -> service.respond(requestId))
                .isInstanceOf(ForbiddenException.class)
                .hasMessage("Отклик доступен после одобрения анкеты");
        verify(responseRepo, never()).save(any());
    }

    @Test
    void getById_studentInRevision_allowedWhenApprovedVersionExists() {
        when(userTools.findCurrentUserFetchingLinks()).thenReturn(Optional.of(student(AccountStatus.IN_REVISION)));
        when(requestRepo.findById(requestId)).thenReturn(Optional.of(openRequest()));

        assertThat(service.getById(requestId).status()).isEqualTo(RecruitmentRequestStatus.OPEN);
    }

    @Test
    void getById_outsidePublicationWindow_notFoundForStudent() {
        when(userTools.findCurrentUserFetchingLinks()).thenReturn(Optional.of(student(AccountStatus.APPROVED)));
        RecruitmentRequestEnt request = openRequest();
        request.setPublishedTo(LocalDateTime.now().minusMinutes(1));
        when(requestRepo.findById(requestId)).thenReturn(Optional.of(request));

        assertThatThrownBy(() -> service.getById(requestId))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void respond_returnsCreatedAt() {
        LocalDateTime createdAt = LocalDateTime.of(2026, 12, 10, 11, 15);
        when(userTools.findCurrentUserFetchingLinks()).thenReturn(Optional.of(student(AccountStatus.APPROVED)));
        when(requestRepo.findById(requestId)).thenReturn(Optional.of(openRequest()));
        when(profileVersions.hasPublishedVersion(studentId)).thenReturn(true);
        when(responseRepo.existsByRecruitmentRequestIdAndStudentId(requestId, studentId)).thenReturn(false);
        when(responseRepo.save(any())).thenAnswer(invocation -> {
            RecruitmentResponseEnt saved = invocation.getArgument(0);
            saved.setId(responseId);
            saved.getTimestamps().setCreatedAt(createdAt);
            return saved;
        });

        assertThat(service.respond(requestId).createdAt()).isEqualTo(createdAt);
    }

    @Test
    void saveDraft_startYesterday_badRequest() {
        when(userTools.findCurrentUserFetchingLinks()).thenReturn(Optional.of(recruiter(AccountStatus.APPROVED, recruiterId)));

        assertThatThrownBy(() -> service.saveDraft(draftWithWindow(LocalDate.now().minusDays(1).atStartOfDay(), null)))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("Дата начала публикации не может быть раньше текущего дня");
        verify(requestRepo, never()).save(any());
    }

    @Test
    void saveDraft_startTodayAndInOneYear_persists() {
        when(userTools.findCurrentUserFetchingLinks()).thenReturn(Optional.of(recruiter(AccountStatus.APPROVED, recruiterId)));
        when(requestRepo.save(any())).thenAnswer(invocation -> {
            RecruitmentRequestEnt saved = invocation.getArgument(0);
            saved.setId(requestId);
            return saved;
        });
        LocalDateTime today = LocalDate.now().atStartOfDay();
        LocalDateTime inOneYear = LocalDate.now().plusYears(1).atTime(23, 59);

        assertThat(service.saveDraft(draftWithWindow(today, null)).publishedFrom()).isEqualTo(today);
        assertThat(service.saveDraft(draftWithWindow(inOneYear, null)).publishedFrom()).isEqualTo(inOneYear);
    }

    @Test
    void saveDraft_startDayAfterOneYear_badRequest() {
        when(userTools.findCurrentUserFetchingLinks()).thenReturn(Optional.of(recruiter(AccountStatus.APPROVED, recruiterId)));
        LocalDateTime tooLate = LocalDate.now().plusYears(1).plusDays(1).atStartOfDay();

        assertThatThrownBy(() -> service.saveDraft(draftWithWindow(tooLate, null)))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("Дата начала публикации не может быть позже чем через год");
        verify(requestRepo, never()).save(any());
    }

    @Test
    void saveDraft_endNotAfterStart_badRequest() {
        when(userTools.findCurrentUserFetchingLinks()).thenReturn(Optional.of(recruiter(AccountStatus.APPROVED, recruiterId)));
        LocalDateTime start = LocalDate.now().atTime(12, 0);

        assertThatThrownBy(() -> service.saveDraft(draftWithWindow(start, start)))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("Конец публикации должен быть позже начала");
        verify(requestRepo, never()).save(any());
    }

    @Test
    void update_unchangedPastStart_keepsIt() {
        when(userTools.findCurrentUserFetchingLinks()).thenReturn(Optional.of(recruiter(AccountStatus.APPROVED, recruiterId)));
        LocalDateTime past = LocalDate.now().minusDays(2).atTime(10, 0);
        RecruitmentRequestEnt request = openRequest();
        request.setPublishedFrom(past);
        when(requestRepo.findById(requestId)).thenReturn(Optional.of(request));
        when(requestRepo.save(request)).thenReturn(request);
        stubPlaces();

        service.update(requestId, new SaveRecruitmentDraftReq(
                "задачи", "требования", "условия", 2, null, null, null, null,
                past, null,
                List.of(1L), List.of(1L), null, null, null, null, null, null, null, null, null, null, null, null));

        assertThat(request.getPublishedFrom()).isEqualTo(past);
    }

    @Test
    void respond_duplicate_conflict() {
        when(userTools.findCurrentUserFetchingLinks()).thenReturn(Optional.of(student(AccountStatus.APPROVED)));
        when(requestRepo.findById(requestId)).thenReturn(Optional.of(openRequest()));
        when(profileVersions.hasPublishedVersion(studentId)).thenReturn(true);
        when(responseRepo.existsByRecruitmentRequestIdAndStudentId(requestId, studentId)).thenReturn(true);

        assertThatThrownBy(() -> service.respond(requestId))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void respond_closedRequest_notFound() {
        when(userTools.findCurrentUserFetchingLinks()).thenReturn(Optional.of(student(AccountStatus.APPROVED)));
        RecruitmentRequestEnt request = openRequest();
        request.setStatus(RecruitmentRequestStatus.CLOSED);
        when(requestRepo.findById(requestId)).thenReturn(Optional.of(request));
        when(profileVersions.hasPublishedVersion(studentId)).thenReturn(true);

        assertThatThrownBy(() -> service.respond(requestId))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void accept_doesNotCloseRequest() {
        when(userTools.findCurrentUserFetchingLinks()).thenReturn(Optional.of(recruiter(AccountStatus.APPROVED, recruiterId)));
        RecruitmentRequestEnt request = openRequest();
        when(requestRepo.findById(requestId)).thenReturn(Optional.of(request));
        RecruitmentResponseEnt accepted = response(responseId);
        RecruitmentResponseEnt waiting = response(UUID.randomUUID());
        waiting.setStatus(RecruitmentResponseStatus.PENDING);
        when(responseRepo.findByIdAndRecruitmentRequestId(responseId, requestId)).thenReturn(Optional.of(accepted));
        when(responseRepo.save(accepted)).thenReturn(accepted);

        service.accept(requestId, responseId);

        assertThat(request.getStatus()).isEqualTo(RecruitmentRequestStatus.OPEN);
        assertThat(accepted.getStatus()).isEqualTo(RecruitmentResponseStatus.ACCEPTED);
        assertThat(waiting.getStatus()).isEqualTo(RecruitmentResponseStatus.PENDING);
        verify(requestRepo, never()).save(any());
    }

    private Specification<RecruitmentRequestEnt> capturedStudentSpec() {
        @SuppressWarnings("unchecked")
        ArgumentCaptor<Specification<RecruitmentRequestEnt>> captor = ArgumentCaptor.forClass(Specification.class);
        verify(requestRepo).findAll(captor.capture(), any(Pageable.class));
        return captor.getValue();
    }

    @SuppressWarnings("unchecked")
    private Root<RecruitmentRequestEnt> requestRoot() {
        Root<RecruitmentRequestEnt> root = mock(Root.class);
        when(root.get(any(String.class))).thenAnswer(invocation -> mock(Path.class));
        return root;
    }

    @SuppressWarnings("unchecked")
    private CriteriaBuilder openWindowCriteria() {
        CriteriaBuilder criteria = mock(CriteriaBuilder.class);
        Predicate open = mock(Predicate.class);
        openWindow = mock(Predicate.class);
        when(criteria.equal(any(), eq(RecruitmentRequestStatus.OPEN))).thenReturn(open);
        when(criteria.isNull(any())).thenReturn(mock(Predicate.class));
        when(criteria.or(any(), any())).thenReturn(mock(Predicate.class));
        when(criteria.lessThanOrEqualTo(any(), any(LocalDateTime.class))).thenReturn(mock(Predicate.class));
        when(criteria.greaterThanOrEqualTo(any(), any(LocalDateTime.class))).thenReturn(mock(Predicate.class));
        when(criteria.and(any(), any(), any())).thenReturn(openWindow);
        return criteria;
    }

    @SuppressWarnings("unchecked")
    private CriteriaQuery<Integer> closedQuery() {
        CriteriaQuery<Integer> query = mock(CriteriaQuery.class);
        Subquery<Integer> responses = mock(Subquery.class);
        Root<RecruitmentResponseEnt> response = mock(Root.class);
        when(query.subquery(Integer.class)).thenReturn(responses);
        when(responses.from(RecruitmentResponseEnt.class)).thenReturn(response);
        when(response.get(any(String.class))).thenAnswer(invocation -> mock(Path.class));
        return query;
    }

    @SuppressWarnings("unchecked")
    private CriteriaBuilder closedCriteria() {
        CriteriaBuilder criteria = mock(CriteriaBuilder.class);
        Predicate closed = mock(Predicate.class);
        Predicate exists = mock(Predicate.class);
        closedForResponder = mock(Predicate.class);
        lenient().doReturn(mock(jakarta.persistence.criteria.Expression.class)).when(criteria).literal(1);
        lenient().doReturn(mock(Predicate.class)).when(criteria).equal(any(), any());
        lenient().doReturn(closed).when(criteria).equal(any(), eq(RecruitmentRequestStatus.CLOSED));
        lenient().doReturn(exists).when(criteria).exists(any());
        lenient().doReturn(closedForResponder).when(criteria).and(closed, exists);
        return criteria;
    }

    private void stubPlaces() {
        lenient().when(specialityRepo.findAllById(any())).thenReturn(List.of(mock(SpecialityEnt.class)));
        lenient().when(cityRepo.findAllById(any())).thenReturn(List.of(mock(CityEnt.class)));
    }

    private void profileCompany(String name) {
        RecruiterEnt card = new RecruiterEnt();
        card.setCompanyName(name);
        lenient().when(recruiterRepo.findById(recruiterId)).thenReturn(Optional.of(card));
    }

    private RecruitmentRequestEnt savedRequest() {
        ArgumentCaptor<RecruitmentRequestEnt> captor = ArgumentCaptor.forClass(RecruitmentRequestEnt.class);
        verify(requestRepo).save(captor.capture());
        return captor.getValue();
    }

    private static FilterRecruitmentRequestReq closedFilter() {
        return new FilterRecruitmentRequestReq(RecruitmentRequestStatus.CLOSED, null, null, null, null);
    }

    private void stubDraftSave() {
        when(userTools.findCurrentUserFetchingLinks()).thenReturn(Optional.of(recruiter(AccountStatus.APPROVED, recruiterId)));
        stubSave();
    }

    private void stubSave() {
        when(requestRepo.save(any())).thenAnswer(invocation -> {
            RecruitmentRequestEnt saved = invocation.getArgument(0);
            saved.setId(requestId);
            return saved;
        });
    }

    private void stubApprovedRecruiterCard() {
        when(recruiterRepo.existsById(recruiterId)).thenReturn(true);
        when(userRepo.findByRecruiter_Id(recruiterId))
                .thenReturn(Optional.of(recruiter(AccountStatus.APPROVED, recruiterId)));
    }

    private static UserEnt admin() {
        UserEnt admin = new UserEnt();
        admin.setRole(RoleEnum.ADMIN);
        return admin;
    }

    private static UpsertRecruitmentRequestReq requestForRecruiter(UUID ownerId, String companyName) {
        return new UpsertRecruitmentRequestReq(
                "задачи", "требования", "условия", 2, null, null, null, null, null, null,
                List.of(1L), List.of(1L), companyName, null, null, null, null, null, null, null, null, null, ownerId, null);
    }

    private static SaveRecruitmentDraftReq draftForRecruiter(UUID ownerId) {
        return new SaveRecruitmentDraftReq(
                null, null, null, null, null, null, null, null, null, null, null, null, null, null,
                null, null, null, null, null, null, null, null, ownerId, null);
    }

    private static SaveRecruitmentDraftReq paidDraft(
            int salary,
            RecruitmentPayPeriod payPeriod,
            RecruitmentSalaryTax salaryTax,
            CooperationFormat format,
            RecruitmentEngagement engagement
    ) {
        return new SaveRecruitmentDraftReq(
                null, null, null, null, format, null, null, null, null, null, null, null, null, null,
                true, salary, null, engagement, null, null, payPeriod, salaryTax, null, null);
    }

    private static SaveRecruitmentDraftReq draftWithWindow(LocalDateTime publishedFrom, LocalDateTime publishedTo) {
        return new SaveRecruitmentDraftReq(
                null, null, null, null, null, null, null, null, publishedFrom, publishedTo,
                null, null, null, null, null, null, null, null, null, null, null, null, null, null);
    }

    private static SaveRecruitmentDraftReq draftWithTitle(String title) {
        return new SaveRecruitmentDraftReq(
                "задачи", "требования", "условия", 2, null, null, null, null, null, null,
                List.of(1L), List.of(1L), title, null, null, null, null, null, null, null, null, null, null, null);
    }

    private static UpsertRecruitmentRequestReq requestWithTitle(String title) {
        return new UpsertRecruitmentRequestReq(
                "задачи", "требования", "условия", 2, null, null, null, null, null, null,
                List.of(1L), List.of(1L), title, null, null, null, null, null, null, null, null, null, null, null);
    }

    private static UpsertRecruitmentRequestReq requestWithExplicitTitle(String title) {
        return new UpsertRecruitmentRequestReq(
                "задачи", "требования", "условия", 2, null, null, null, null, null, null,
                List.of(1L), List.of(1L), null, null, null, null, null, null, null, null, null, null, null, title);
    }

    private RecruitmentRequestEnt openRequest() {
        RecruitmentRequestEnt request = new RecruitmentRequestEnt();
        request.setId(requestId);
        request.setRecruiterId(recruiterId);
        request.setStatus(RecruitmentRequestStatus.OPEN);
        request.setTasks("задачи");
        request.setQualificationRequirements("требования");
        request.setWorkConditions("условия");
        request.setStudentCount(2);
        return request;
    }

    private RecruitmentResponseEnt response(UUID id) {
        RecruitmentResponseEnt response = new RecruitmentResponseEnt();
        response.setId(id);
        response.setRecruitmentRequestId(requestId);
        response.setStudentId(studentId);
        response.setStatus(RecruitmentResponseStatus.PENDING);
        return response;
    }

    private UserEnt recruiter(AccountStatus status, UUID id) {
        RecruiterEnt recruiter = new RecruiterEnt();
        recruiter.setId(id);
        UserEnt user = new UserEnt();
        user.setRole(RoleEnum.RECRUITER);
        user.setAccountStatus(status);
        user.setRecruiter(recruiter);
        return user;
    }

    private UserEnt student(AccountStatus status) {
        StudentEnt student = new StudentEnt();
        student.setId(studentId);
        UserEnt user = new UserEnt();
        user.setRole(RoleEnum.STUDENT);
        user.setAccountStatus(status);
        user.setStudent(student);
        return user;
    }

    private ru.ai.sin.logic.recruitment.dto.UpsertRecruitmentRequestReq sampleReq() {
        return new ru.ai.sin.logic.recruitment.dto.UpsertRecruitmentRequestReq(
                "задачи", "требования", "условия", 2, null, null, null, null, null, null,
                java.util.List.of(1L), java.util.List.of(1L), null, null, null, null, null, null, null, null, null, null, null, null);
    }
}
