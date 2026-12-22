package ru.ai.sin.logic.recruitment;

import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.ai.sin.exception.models.BadRequestException;
import ru.ai.sin.exception.models.ConflictException;
import ru.ai.sin.exception.models.ForbiddenException;
import ru.ai.sin.exception.models.NotFoundException;
import ru.ai.sin.logic.city.CityRepo;
import ru.ai.sin.logic.recruitment.dto.FilterRecruitmentRequestReq;
import ru.ai.sin.logic.recruitment.dto.RecruitmentRequestDTO;
import ru.ai.sin.logic.recruitment.dto.RecruitmentResponseDTO;
import ru.ai.sin.logic.recruitment.dto.SaveRecruitmentDraftReq;
import ru.ai.sin.logic.recruitment.dto.UpsertRecruitmentRequestReq;
import ru.ai.sin.logic.recruiter.RecruiterEnt;
import ru.ai.sin.logic.recruiter.RecruiterRepo;
import ru.ai.sin.logic.skill.SkillRepo;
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
import ru.ai.sin.models.enums.RoleEnum;
import ru.ai.sin.tools.UserTools;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class RecruitmentRequestService {

    private final RecruitmentRequestRepo requestRepo;
    private final RecruitmentRequestSpecialityRepo specialityLinkRepo;
    private final RecruitmentRequestCityRepo cityLinkRepo;
    private final RecruitmentRequestSkillRepo skillLinkRepo;
    private final RecruitmentResponseRepo responseRepo;
    private final SpecialityRepo specialityRepo;
    private final CityRepo cityRepo;
    private final SkillRepo skillRepo;
    private final RecruiterRepo recruiterRepo;
    private final StudentRepo studentRepo;
    private final UserRepo userRepo;
    private final UserTools userTools;
    private final StudentProfileVersionService profileVersions;

    @Transactional
    public RecruitmentRequestDTO create(UpsertRecruitmentRequestReq req) {
        UserEnt user = currentUser();
        RecruitmentRequestEnt entity = new RecruitmentRequestEnt();
        entity.setStatus(RecruitmentRequestStatus.OPEN);
        applyOwner(entity, user, requestTitle(req.title(), req.companyName()), req.recruiterId(), true);
        applyFields(entity, fromUpsert(req));
        RecruitmentRequestEnt saved = requestRepo.save(entity);
        replaceLinks(saved.getId(), req.specialityIds(), req.cityIds(), req.skillIds(), true, saved.isCityDoesNotMatter());
        return toDto(saved);
    }

    @Transactional
    public RecruitmentRequestDTO saveDraft(SaveRecruitmentDraftReq req) {
        UserEnt user = currentUser();
        SaveRecruitmentDraftReq body = req == null ? emptyDraft() : req;
        RecruitmentRequestEnt entity = new RecruitmentRequestEnt();
        entity.setStatus(RecruitmentRequestStatus.DRAFT);
        applyOwner(entity, user, requestTitle(body.title(), body.companyName()), body.recruiterId(), false);
        applyFields(entity, body);
        RecruitmentRequestEnt saved = requestRepo.save(entity);
        replaceLinks(saved.getId(), body.specialityIds(), body.cityIds(), body.skillIds(), false, saved.isCityDoesNotMatter());
        return toDto(saved);
    }

    @Transactional
    public RecruitmentRequestDTO update(UUID id, SaveRecruitmentDraftReq req) {
        UserEnt user = currentUser();
        SaveRecruitmentDraftReq body = req == null ? emptyDraft() : req;
        RecruitmentRequestEnt entity = load(id);
        requireOwnerOrAdmin(user, entity);
        rejectIfDeleted(entity);
        if (entity.getStatus() == RecruitmentRequestStatus.ARCHIVED) {
            throw new BadRequestException("Архивную заявку нельзя менять");
        }
        boolean strict = entity.getStatus() != RecruitmentRequestStatus.DRAFT;
        if (strict) {
            requireComplete(body);
        }
        String title = requestTitle(body.title(), body.companyName());
        if (entity.getRecruiterId() == null) {
            entity.setCompanyName(strict ? requireCompanyName(title) : blankToNull(title));
        } else {
            entity.setCompanyName(blankToNull(title));
        }
        applyFields(entity, body);
        replaceLinks(entity.getId(), body.specialityIds(), body.cityIds(), body.skillIds(), strict, entity.isCityDoesNotMatter());
        return toDto(requestRepo.save(entity));
    }

    @Transactional
    public RecruitmentRequestDTO publish(UUID id) {
        UserEnt user = currentUser();
        RecruitmentRequestEnt entity = load(id);
        requireOwnerOrAdmin(user, entity);
        rejectIfDeleted(entity);
        if (entity.getStatus() != RecruitmentRequestStatus.DRAFT) {
            throw new BadRequestException("Опубликовать можно только черновик");
        }
        requireStoredComplete(entity);
        if (entity.getPublishedFrom() == null) {
            entity.setPublishedFrom(LocalDateTime.now());
        }
        assertPublicationWindow(entity.getPublishedFrom(), entity.getPublishedTo(), null);
        entity.setStatus(RecruitmentRequestStatus.OPEN);
        return toDto(requestRepo.save(entity));
    }

    @Transactional(readOnly = true)
    public RecruitmentRequestDTO getById(UUID id) {
        UserEnt user = currentUser();
        RecruitmentRequestEnt entity = load(id);
        assertCanRead(user, entity);
        return toDto(entity);
    }

    @Transactional(readOnly = true)
    public PageResponse<RecruitmentRequestDTO> filter(org.springframework.data.domain.Pageable pageable, FilterRecruitmentRequestReq req) {
        UserEnt user = currentUser();
        RecruitmentRequestStatus status = req == null ? null : req.status();
        var spec = switch (user.getRole()) {
            case ADMIN -> RecruitmentRequestSpecifications.forAdmin(status);
            case RECRUITER -> RecruitmentRequestSpecifications.forRecruiter(requireRecruiterId(user), status);
            case STUDENT -> studentList(user, status);
        };
        spec = spec.and(RecruitmentRequestSpecifications.matchesFilter(req));
        PageRequest page;
        if (user.getRole() == RoleEnum.STUDENT) {
            Long specialityId = user.getStudent() != null && user.getStudent().getSpeciality() != null
                    ? user.getStudent().getSpeciality().getId()
                    : null;
            Long cityId = user.getStudent() != null && user.getStudent().getCityCatalog() != null
                    ? user.getStudent().getCityCatalog().getId()
                    : null;
            spec = spec.and(RecruitmentRequestSpecifications.studentMatchFirst(specialityId, cityId));
            page = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize());
        } else {
            page = PageRequest.of(
                    pageable.getPageNumber(),
                    pageable.getPageSize(),
                    Sort.by(Sort.Direction.DESC, "timestamps.createdAt"));
        }
        Page<RecruitmentRequestEnt> result = requestRepo.findAll(spec, page);
        return new PageResponse<>(
                result.getContent().stream().map(this::toDto).toList(),
                page.getPageNumber(),
                page.getPageSize(),
                result.getTotalElements(),
                result.getTotalPages());
    }

    @Transactional
    public void close(UUID id) {
        UserEnt user = currentUser();
        RecruitmentRequestEnt entity = load(id);
        requireOwnerOrAdmin(user, entity);
        rejectIfDeleted(entity);
        if (entity.getStatus() != RecruitmentRequestStatus.OPEN) {
            throw new BadRequestException("Закрыть можно только открытую заявку");
        }
        entity.setStatus(RecruitmentRequestStatus.CLOSED);
        requestRepo.save(entity);
    }

    @Transactional
    public void archive(UUID id) {
        UserEnt user = currentUser();
        RecruitmentRequestEnt entity = load(id);
        requireOwnerOrAdmin(user, entity);
        rejectIfDeleted(entity);
        if (entity.getStatus() == RecruitmentRequestStatus.ARCHIVED) {
            throw new BadRequestException("Заявка уже в архиве");
        }
        entity.setStatus(RecruitmentRequestStatus.ARCHIVED);
        requestRepo.save(entity);
    }

    @Transactional
    public void delete(UUID id) {
        UserEnt user = currentUser();
        RecruitmentRequestEnt entity = load(id);
        requireOwnerOrAdmin(user, entity);
        if (entity.getStatus() == RecruitmentRequestStatus.DELETED) {
            throw new BadRequestException("Заявка уже удалена");
        }
        entity.setStatus(RecruitmentRequestStatus.DELETED);
        requestRepo.save(entity);
    }

    @Transactional
    public RecruitmentResponseDTO respond(UUID requestId) {
        UserEnt user = currentUser();
        requirePublishedStudent(user);
        RecruitmentRequestEnt entity = load(requestId);
        if (!visibleToStudent(entity, LocalDateTime.now())) {
            throw new NotFoundException("Заявка не найдена");
        }
        UUID studentId = user.getStudent().getId();
        if (responseRepo.existsByRecruitmentRequestIdAndStudentId(requestId, studentId)) {
            throw new ConflictException("Отклик на эту заявку уже есть");
        }
        RecruitmentResponseEnt response = new RecruitmentResponseEnt();
        response.setRecruitmentRequestId(requestId);
        response.setStudentId(studentId);
        response.setStatus(RecruitmentResponseStatus.PENDING);
        return toResponseDto(responseRepo.save(response));
    }

    @Transactional(readOnly = true)
    public List<RecruitmentResponseDTO> listResponses(UUID requestId) {
        UserEnt user = currentUser();
        RecruitmentRequestEnt entity = load(requestId);
        if (user.getRole() == RoleEnum.STUDENT) {
            assertCanRead(user, entity);
            if (user.getStudent() == null || user.getStudent().getId() == null) {
                return List.of();
            }
            return responseRepo.findByRecruitmentRequestIdAndStudentId(requestId, user.getStudent().getId())
                    .map(row -> List.of(toResponseDto(row)))
                    .orElseGet(List::of);
        }
        requireOwnerOrAdmin(user, entity);
        return responseRepo.findByRecruitmentRequestIdOrderByTimestampsCreatedAtAsc(requestId).stream()
                .map(this::toResponseDto)
                .toList();
    }

    @Transactional
    public RecruitmentResponseDTO accept(UUID requestId, UUID responseId) {
        return decide(requestId, responseId, RecruitmentResponseStatus.ACCEPTED);
    }

    @Transactional
    public RecruitmentResponseDTO reject(UUID requestId, UUID responseId) {
        return decide(requestId, responseId, RecruitmentResponseStatus.REJECTED);
    }

    private RecruitmentResponseDTO decide(UUID requestId, UUID responseId, RecruitmentResponseStatus status) {
        UserEnt user = currentUser();
        RecruitmentRequestEnt entity = load(requestId);
        requireOwnerOrAdmin(user, entity);
        RecruitmentResponseEnt response = responseRepo.findByIdAndRecruitmentRequestId(responseId, requestId)
                .orElseThrow(() -> new NotFoundException("Отклик не найден"));
        response.setStatus(status);
        return toResponseDto(responseRepo.save(response));
    }

    private void applyOwner(
            RecruitmentRequestEnt entity,
            UserEnt user,
            String companyName,
            UUID recruiterId,
            boolean requireCompany
    ) {
        if (user.getRole() == RoleEnum.ADMIN) {
            if (recruiterId == null) {
                entity.setRecruiterId(null);
                entity.setCompanyName(requireCompany ? requireCompanyName(companyName) : blankToNull(companyName));
                return;
            }
            requireApprovedRecruiterCard(recruiterId);
            entity.setRecruiterId(recruiterId);
            entity.setCompanyName(blankToNull(companyName));
            return;
        }
        if (user.getRole() != RoleEnum.RECRUITER || user.getAccountStatus() != AccountStatus.APPROVED) {
            throw new ForbiddenException("Заявку может создать только одобренный работодатель");
        }
        entity.setRecruiterId(requireRecruiterId(user));
        entity.setCompanyName(blankToNull(companyName));
    }

    private void requireApprovedRecruiterCard(UUID recruiterId) {
        if (!recruiterRepo.existsById(recruiterId)) {
            throw new NotFoundException("Работодатель не найден");
        }
        UserEnt owner = userRepo.findByRecruiter_Id(recruiterId).orElse(null);
        if (owner == null || owner.getAccountStatus() != AccountStatus.APPROVED) {
            throw new BadRequestException("Работодатель ещё не одобрен");
        }
    }

    private static SaveRecruitmentDraftReq fromUpsert(UpsertRecruitmentRequestReq req) {
        return new SaveRecruitmentDraftReq(
                req.tasks(),
                req.qualificationRequirements(),
                req.workConditions(),
                req.studentCount(),
                req.cooperationFormat(),
                req.readyToRequestStudents(),
                req.scheduleNote(),
                req.extraInfo(),
                req.publishedFrom(),
                req.publishedTo(),
                req.specialityIds(),
                req.cityIds(),
                req.companyName(),
                req.skillIds(),
                req.paid(),
                req.salary(),
                req.paperwork(),
                req.engagement(),
                req.weeklyLoad(),
                req.cityDoesNotMatter(),
                req.payPeriod(),
                req.salaryTax(),
                req.recruiterId(),
                req.title());
    }

    private static SaveRecruitmentDraftReq emptyDraft() {
        return new SaveRecruitmentDraftReq(
                null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null);
    }

    private void applyFields(RecruitmentRequestEnt entity, SaveRecruitmentDraftReq req) {
        assertPublicationWindow(req.publishedFrom(), req.publishedTo(), entity.getPublishedFrom());
        if (req.studentCount() != null && req.studentCount() < 1) {
            throw new BadRequestException("Число студентов должно быть не меньше 1");
        }
        if (req.salary() != null && req.salary() < 0) {
            throw new BadRequestException("Зарплата не может быть отрицательной");
        }
        entity.setTasks(blankToNull(req.tasks()));
        entity.setQualificationRequirements(blankToNull(req.qualificationRequirements()));
        entity.setWorkConditions(blankToNull(req.workConditions()));
        entity.setStudentCount(req.studentCount());
        entity.setCooperationFormat(req.cooperationFormat());
        entity.setReadyToRequestStudents(req.readyToRequestStudents());
        entity.setScheduleNote(blankToNull(req.scheduleNote()));
        entity.setExtraInfo(blankToNull(req.extraInfo()));
        entity.setPublishedFrom(req.publishedFrom());
        entity.setPublishedTo(req.publishedTo());
        boolean paid = Boolean.TRUE.equals(req.paid());
        entity.setPaid(paid);
        entity.setSalary(paid ? req.salary() : null);
        entity.setPaperwork(req.paperwork());
        entity.setEngagement(req.engagement());
        entity.setWeeklyLoad(req.weeklyLoad());
        entity.setCityDoesNotMatter(Boolean.TRUE.equals(req.cityDoesNotMatter()));
        if (!paid) {
            entity.setPayPeriod(null);
            entity.setSalaryTax(null);
        } else {
            if (req.payPeriod() == RecruitmentPayPeriod.PROJECT
                    && req.engagement() != RecruitmentEngagement.PROJECT_WORK
                    && req.cooperationFormat() != CooperationFormat.SEMESTER_PROJECT) {
                throw new BadRequestException("Оплата за проект доступна только для проектной заявки");
            }
            entity.setPayPeriod(req.payPeriod());
            entity.setSalaryTax(req.salaryTax());
        }
    }

    private void requireComplete(SaveRecruitmentDraftReq req) {
        if (blankToNull(req.tasks()) == null
                || blankToNull(req.qualificationRequirements()) == null
                || blankToNull(req.workConditions()) == null) {
            throw new BadRequestException("Заполните задачи, требования и условия работы");
        }
        if (req.studentCount() == null || req.studentCount() < 1) {
            throw new BadRequestException("Укажите число студентов");
        }
        if (req.specialityIds() == null || req.specialityIds().isEmpty()) {
            throw new BadRequestException("Укажите специальности");
        }
        if (!Boolean.TRUE.equals(req.cityDoesNotMatter())
                && (req.cityIds() == null || req.cityIds().isEmpty())) {
            throw new BadRequestException("Укажите города");
        }
    }

    private void requireStoredComplete(RecruitmentRequestEnt entity) {
        if (blankToNull(entity.getTasks()) == null
                || blankToNull(entity.getQualificationRequirements()) == null
                || blankToNull(entity.getWorkConditions()) == null) {
            throw new BadRequestException("Заполните задачи, требования и условия работы");
        }
        if (entity.getStudentCount() == null || entity.getStudentCount() < 1) {
            throw new BadRequestException("Укажите число студентов");
        }
        if (entity.getRecruiterId() == null && blankToNull(entity.getCompanyName()) == null) {
            throw new BadRequestException("Укажите название компании");
        }
        if (specialityLinkRepo.findByRecruitmentRequestId(entity.getId()).isEmpty()) {
            throw new BadRequestException("Укажите специальности");
        }
        if (!entity.isCityDoesNotMatter()
                && cityLinkRepo.findByRecruitmentRequestId(entity.getId()).isEmpty()) {
            throw new BadRequestException("Укажите города");
        }
    }

    private static void assertPublicationWindow(
            LocalDateTime publishedFrom,
            LocalDateTime publishedTo,
            LocalDateTime unchangedFrom
    ) {
        if (publishedFrom != null && publishedTo != null && !publishedTo.isAfter(publishedFrom)) {
            throw new BadRequestException("Конец публикации должен быть позже начала");
        }
        if (publishedFrom == null || publishedFrom.equals(unchangedFrom)) {
            return;
        }
        LocalDate day = publishedFrom.toLocalDate();
        LocalDate today = LocalDate.now();
        if (day.isBefore(today)) {
            throw new BadRequestException("Дата начала публикации не может быть раньше текущего дня");
        }
        if (day.isAfter(today.plusYears(1))) {
            throw new BadRequestException("Дата начала публикации не может быть позже чем через год");
        }
    }

    private void replaceLinks(
            UUID requestId,
            List<Long> specialityIds,
            List<Long> cityIds,
            List<Long> skillIds,
            boolean requirePlaces,
            boolean cityDoesNotMatter
    ) {
        List<Long> specialities = uniqueIds(specialityIds, "специальностей");
        List<Long> cities = uniqueIds(cityIds, "городов");
        List<Long> skills = uniqueIds(skillIds, "навыков");
        if (requirePlaces && specialities.isEmpty()) {
            throw new BadRequestException("Укажите специальности");
        }
        if (requirePlaces && !cityDoesNotMatter && cities.isEmpty()) {
            throw new BadRequestException("Укажите города");
        }
        if (!specialities.isEmpty() && specialityRepo.findAllById(specialities).size() != specialities.size()) {
            throw new NotFoundException("Некоторые специальности не найдены");
        }
        if (!cities.isEmpty() && cityRepo.findAllById(cities).size() != cities.size()) {
            throw new NotFoundException("Некоторые города не найдены");
        }
        if (!skills.isEmpty() && skillRepo.findAllById(skills).size() != skills.size()) {
            throw new NotFoundException("Некоторые навыки не найдены");
        }
        specialityLinkRepo.deleteByRecruitmentRequestId(requestId);
        cityLinkRepo.deleteByRecruitmentRequestId(requestId);
        skillLinkRepo.deleteByRecruitmentRequestId(requestId);
        specialityLinkRepo.saveAll(specialities.stream().map(id -> linkSpeciality(requestId, id)).toList());
        cityLinkRepo.saveAll(cities.stream().map(id -> linkCity(requestId, id)).toList());
        skillLinkRepo.saveAll(skills.stream().map(id -> linkSkill(requestId, id)).toList());
    }

    private static RecruitmentRequestSkillEnt linkSkill(UUID requestId, Long skillId) {
        RecruitmentRequestSkillEnt link = new RecruitmentRequestSkillEnt();
        link.setRecruitmentRequestId(requestId);
        link.setSkillId(skillId);
        return link;
    }

    private static RecruitmentRequestSpecialityEnt linkSpeciality(UUID requestId, Long specialityId) {
        RecruitmentRequestSpecialityEnt link = new RecruitmentRequestSpecialityEnt();
        link.setRecruitmentRequestId(requestId);
        link.setSpecialityId(specialityId);
        return link;
    }

    private static RecruitmentRequestCityEnt linkCity(UUID requestId, Long cityId) {
        RecruitmentRequestCityEnt link = new RecruitmentRequestCityEnt();
        link.setRecruitmentRequestId(requestId);
        link.setCityId(cityId);
        return link;
    }

    private static List<Long> uniqueIds(List<Long> ids, String name) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        Set<Long> unique = new HashSet<>(ids);
        if (unique.size() != ids.size()) {
            throw new BadRequestException("В списке " + name + " есть повторы");
        }
        return ids;
    }

    private void assertCanRead(UserEnt user, RecruitmentRequestEnt entity) {
        if (user.getRole() == RoleEnum.ADMIN) {
            return;
        }
        if (entity.getStatus() == RecruitmentRequestStatus.DELETED) {
            throw new NotFoundException("Заявка не найдена");
        }
        if (user.getRole() == RoleEnum.RECRUITER) {
            if (!requireRecruiterId(user).equals(entity.getRecruiterId())) {
                throw new NotFoundException("Заявка не найдена");
            }
            return;
        }
        if (user.getRole() == RoleEnum.STUDENT) {
            if (visibleToStudent(entity, LocalDateTime.now()) || closedAndResponded(user, entity)) {
                return;
            }
            throw new NotFoundException("Заявка не найдена");
        }
        throw new ForbiddenException("Нет доступа к заявке");
    }

    private void requireOwnerOrAdmin(UserEnt user, RecruitmentRequestEnt entity) {
        if (entity.getStatus() == RecruitmentRequestStatus.DELETED && user.getRole() != RoleEnum.ADMIN) {
            throw new NotFoundException("Заявка не найдена");
        }
        if (user.getRole() == RoleEnum.ADMIN) {
            return;
        }
        if (user.getRole() == RoleEnum.RECRUITER && requireRecruiterId(user).equals(entity.getRecruiterId())) {
            return;
        }
        throw new NotFoundException("Заявка не найдена");
    }

    private static void rejectIfDeleted(RecruitmentRequestEnt entity) {
        if (entity.getStatus() == RecruitmentRequestStatus.DELETED) {
            throw new BadRequestException("Удалённую заявку нельзя менять");
        }
    }

    private void requirePublishedStudent(UserEnt user) {
        if (user.getRole() != RoleEnum.STUDENT || user.getStudent() == null
                || !profileVersions.hasPublishedVersion(user.getStudent().getId())) {
            throw new ForbiddenException("Отклик доступен после одобрения анкеты");
        }
    }

    private org.springframework.data.jpa.domain.Specification<RecruitmentRequestEnt> studentList(
            UserEnt user,
            RecruitmentRequestStatus status
    ) {
        if (status == null || status == RecruitmentRequestStatus.OPEN) {
            return RecruitmentRequestSpecifications.openInWindow(LocalDateTime.now());
        }
        if (status == RecruitmentRequestStatus.CLOSED) {
            UUID studentId = user.getStudent() == null ? null : user.getStudent().getId();
            if (studentId == null) {
                return RecruitmentRequestSpecifications.matchNone();
            }
            return RecruitmentRequestSpecifications.closedRespondedBy(studentId);
        }
        return RecruitmentRequestSpecifications.matchNone();
    }

    private boolean closedAndResponded(UserEnt user, RecruitmentRequestEnt entity) {
        if (entity.getStatus() != RecruitmentRequestStatus.CLOSED
                || user.getStudent() == null
                || user.getStudent().getId() == null) {
            return false;
        }
        return responseRepo.existsByRecruitmentRequestIdAndStudentId(
                entity.getId(), user.getStudent().getId());
    }

    private static boolean visibleToStudent(RecruitmentRequestEnt entity, LocalDateTime now) {
        if (entity.getStatus() != RecruitmentRequestStatus.OPEN) {
            return false;
        }
        if (entity.getPublishedFrom() != null && entity.getPublishedFrom().isAfter(now)) {
            return false;
        }
        return entity.getPublishedTo() == null || !entity.getPublishedTo().isBefore(now);
    }

    private UUID requireRecruiterId(UserEnt user) {
        if (user.getRecruiter() == null || user.getRecruiter().getId() == null) {
            throw new ForbiddenException("К аккаунту не привязана карточка работодателя");
        }
        return user.getRecruiter().getId();
    }

    private static String requestTitle(String title, String companyName) {
        String resolved = blankToNull(title);
        return resolved != null ? resolved : companyName;
    }

    private static String requireCompanyName(String companyName) {
        if (companyName == null || companyName.isBlank()) {
            throw new BadRequestException("Укажите название компании");
        }
        return companyName.trim();
    }

    private static String blankToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }

    private UserEnt currentUser() {
        return userTools.findCurrentUserFetchingLinks()
                .orElseThrow(() -> new ForbiddenException("Пользователь не найден"));
    }

    private RecruitmentRequestEnt load(UUID id) {
        return requestRepo.findById(id).orElseThrow(() -> new NotFoundException("Заявка не найдена"));
    }

    private RecruitmentRequestDTO toDto(RecruitmentRequestEnt entity) {
        String recruiterCompanyName = entity.getRecruiterId() == null
                ? null
                : recruiterRepo.findById(entity.getRecruiterId())
                        .map(RecruiterEnt::getCompanyName)
                        .orElse(null);
        String companyName = blankToNull(entity.getCompanyName());
        if (companyName == null) {
            companyName = recruiterCompanyName;
        }
        List<Long> specialityIds = specialityLinkRepo.findByRecruitmentRequestId(entity.getId()).stream()
                .map(RecruitmentRequestSpecialityEnt::getSpecialityId)
                .sorted()
                .toList();
        List<Long> cityIds = cityLinkRepo.findByRecruitmentRequestId(entity.getId()).stream()
                .map(RecruitmentRequestCityEnt::getCityId)
                .sorted()
                .toList();
        List<Long> skillIds = skillLinkRepo.findByRecruitmentRequestId(entity.getId()).stream()
                .map(RecruitmentRequestSkillEnt::getSkillId)
                .sorted()
                .toList();
        return new RecruitmentRequestDTO(
                entity.getId(),
                entity.getRecruiterId(),
                companyName,
                entity.getTasks(),
                entity.getQualificationRequirements(),
                entity.getWorkConditions(),
                entity.getStudentCount(),
                entity.getCooperationFormat(),
                entity.getReadyToRequestStudents(),
                entity.getScheduleNote(),
                entity.getExtraInfo(),
                entity.getPublishedFrom(),
                entity.getPublishedTo(),
                entity.getStatus(),
                specialityIds,
                cityIds,
                skillIds,
                entity.isPaid(),
                entity.getSalary(),
                entity.getPaperwork(),
                entity.getEngagement(),
                entity.getWeeklyLoad(),
                entity.isCityDoesNotMatter(),
                entity.getPayPeriod(),
                entity.getSalaryTax(),
                companyName,
                recruiterCompanyName);
    }

    private RecruitmentResponseDTO toResponseDto(RecruitmentResponseEnt response) {
        StudentEnt student = studentRepo.findById(response.getStudentId()).orElse(null);
        String firstName = null;
        String lastName = null;
        String speciality = null;
        if (student != null) {
            if (student.getUserInformation() != null) {
                firstName = student.getUserInformation().getFirstName();
                lastName = student.getUserInformation().getLastName();
            }
            if (student.getSpeciality() != null) {
                speciality = student.getSpeciality().getName();
            }
        }
        LocalDateTime createdAt = response.getTimestamps() == null
                ? null
                : response.getTimestamps().getCreatedAt();
        return new RecruitmentResponseDTO(
                response.getId(),
                response.getRecruitmentRequestId(),
                response.getStudentId(),
                firstName,
                lastName,
                speciality,
                response.getStatus(),
                createdAt);
    }
}
