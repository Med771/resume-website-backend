package ru.ai.sin.logic.registration;

import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.crypto.password.PasswordEncoder;
import ru.ai.sin.config.property.MailProperties;
import ru.ai.sin.config.property.RegistrationProperties;
import ru.ai.sin.config.property.UserProperties;
import ru.ai.sin.exception.models.BadRequestException;
import ru.ai.sin.exception.models.ForbiddenException;
import ru.ai.sin.exception.models.TooManyRequestsException;
import ru.ai.sin.helper.JwtHelper;
import ru.ai.sin.helper.SecurityHelper;
import ru.ai.sin.logic.account.AccountEmailService;
import ru.ai.sin.logic.city.CityCatalog;
import ru.ai.sin.logic.city.CityEnt;
import ru.ai.sin.logic.city.CityRepo;
import ru.ai.sin.logic.registration.dto.StudentAccountRegistrationReq;
import ru.ai.sin.logic.student.StudentEnt;
import ru.ai.sin.logic.student.StudentRepo;
import ru.ai.sin.logic.user.UserEnt;
import ru.ai.sin.logic.user.UserRepo;
import ru.ai.sin.logic.verification.VerificationOtpMailer;
import ru.ai.sin.models.enums.AccountStatus;
import ru.ai.sin.models.enums.RoleEnum;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class StudentRegistrationServiceImplTest {

    @Mock
    private RegistrationIpRateLimiter registrationIpRateLimiter;
    @Mock
    private EmailOtpAttemptLimiter emailOtpAttemptLimiter;
    @Mock
    private RegistrationPasswordPolicy passwordPolicy;
    @Mock
    private RegistrationProperties registrationProperties;
    @Mock
    private UserProperties userProperties;
    @Mock
    private MailProperties mailProperties;
    @Mock
    private VerificationOtpMailer verificationOtpMailer;
    @Mock
    private UserRepo userRepo;
    @Mock
    private StudentRepo studentRepo;
    @Mock
    private ru.ai.sin.logic.recruiter.RecruiterRepo recruiterRepo;
    @Mock
    private CityRepo cityRepo;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private AuthenticationManager authenticationManager;
    @Mock
    private JwtHelper jwtHelper;
    @Mock
    private SecurityHelper securityHelper;
    @Mock
    private HttpServletRequest httpRequest;

    @Captor
    private ArgumentCaptor<StudentEnt> studentCaptor;

    @Captor
    private ArgumentCaptor<UserEnt> userCaptor;

    private StudentRegistrationServiceImpl service;

    @BeforeEach
    void setUp() {
        lenient().when(registrationProperties.isReservedUsername(anyString(), any())).thenReturn(false);
        lenient().when(userProperties.getLogins()).thenReturn(List.of());
        lenient().when(httpRequest.getHeader("X-Forwarded-For")).thenReturn(null);
        lenient().when(httpRequest.getRemoteAddr()).thenReturn("127.0.0.1");
        lenient().when(mailProperties.getOtpTtlMinutes()).thenReturn(15);
        lenient().when(mailProperties.isAllowDevConfirm()).thenReturn(true);
        lenient().when(verificationOtpMailer.trySendStudentEmailOtp(anyString(), anyString(), anyInt())).thenReturn(true);
        lenient().when(passwordEncoder.encode(anyString())).thenReturn("hash");
        lenient().when(userRepo.existsByUsername(anyString())).thenReturn(false);
        CityEnt moscow = new CityEnt();
        moscow.setId(3L);
        moscow.setName("Москва");
        lenient().when(cityRepo.findFirstByNameIgnoreCase(anyString())).thenReturn(Optional.empty());
        lenient().when(cityRepo.findFirstByNameIgnoreCase("Москва")).thenReturn(Optional.of(moscow));

        service = new StudentRegistrationServiceImpl(
                registrationIpRateLimiter,
                emailOtpAttemptLimiter,
                passwordPolicy,
                registrationProperties,
                userProperties,
                mailProperties,
                verificationOtpMailer,
                userRepo,
                studentRepo,
                new AccountEmailService(userRepo, studentRepo, recruiterRepo),
                new CityCatalog(cityRepo),
                passwordEncoder,
                authenticationManager,
                jwtHelper,
                securityHelper
        );
    }

    @Test
    void register_passwordMismatch_throwsBadRequest() {
        StudentAccountRegistrationReq req = new StudentAccountRegistrationReq(
                "user1", "SecurePass123", "other", null, null, null, "a@b.c", null, "+79990001122",
                LocalDate.of(2000, 1, 1), null);

        assertThatThrownBy(() -> service.registerAndIssueTokens(req, httpRequest))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Пароли");
    }

    @Test
    void register_reservedUsername_throwsBadRequest() {
        when(registrationProperties.isReservedUsername(eq("root"), any())).thenReturn(true);
        StudentAccountRegistrationReq req = new StudentAccountRegistrationReq(
                "root", "SecurePass123", "SecurePass123", null, null, null, "a@b.c", null, "+79990001122",
                LocalDate.of(2000, 1, 1), null);

        assertThatThrownBy(() -> service.registerAndIssueTokens(req, httpRequest))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("зарезервирован");
    }

    @Test
    void register_rateLimited_throws429() {
        doThrow(new TooManyRequestsException("stop"))
                .when(registrationIpRateLimiter)
                .check(any(RegistrationIpRateLimiter.RegistrationRateBucket.class), anyString());

        assertThatThrownBy(() -> service.registerAndIssueTokens(baseReq(), httpRequest))
                .isInstanceOf(TooManyRequestsException.class);
    }

    @Test
    void register_unverifiedRegistrationEmail_replacesAccount() {
        UserEnt existing = new UserEnt(RoleEnum.STUDENT, "Old", "olduser", "hash");
        existing.setId(UUID.fromString("22222222-2222-2222-2222-222222222222"));
        existing.setEmailVerified(false);
        existing.setAccountStatus(AccountStatus.REGISTRATION);
        StudentEnt oldCard = new StudentEnt();
        oldCard.setId(UUID.fromString("33333333-3333-3333-3333-333333333333"));
        existing.setStudent(oldCard);
        when(userRepo.findFrontendUsersByNormalizedEmail(
                "ivan@test.local", List.of(RoleEnum.STUDENT, RoleEnum.RECRUITER)))
                .thenReturn(List.of(existing))
                .thenReturn(List.of());
        when(studentRepo.save(any(StudentEnt.class))).thenAnswer(invocation -> {
            StudentEnt student = invocation.getArgument(0);
            student.setId(UUID.fromString("44444444-4444-4444-4444-444444444444"));
            return student;
        });
        when(userRepo.save(any(UserEnt.class))).thenAnswer(invocation -> invocation.getArgument(0));
        stubSuccessfulAuth("newuser_x");

        service.registerAndIssueTokens(baseReq(), httpRequest);

        verify(userRepo).delete(existing);
        verify(studentRepo).deleteById(oldCard.getId());
        verify(studentRepo).save(any(StudentEnt.class));
    }

    @Test
    void register_inRevisionEmail_throwsEmailTaken() {
        UserEnt existing = new UserEnt(RoleEnum.STUDENT, "Old", "olduser", "hash");
        existing.setEmailVerified(false);
        existing.setAccountStatus(AccountStatus.IN_REVISION);
        when(userRepo.findFrontendUsersByNormalizedEmail(
                "ivan@test.local", List.of(RoleEnum.STUDENT, RoleEnum.RECRUITER)))
                .thenReturn(List.of(existing));

        assertEmailTaken(() -> service.registerAndIssueTokens(baseReq(), httpRequest));
        verify(userRepo, never()).delete(any(UserEnt.class));
    }

    @Test
    void register_verifiedEmail_throwsEmailTaken() {
        UserEnt existing = new UserEnt(RoleEnum.STUDENT, "Old", "olduser", "hash");
        existing.setEmailVerified(true);
        existing.setAccountStatus(AccountStatus.REGISTRATION);
        when(userRepo.findFrontendUsersByNormalizedEmail(
                "ivan@test.local", List.of(RoleEnum.STUDENT, RoleEnum.RECRUITER)))
                .thenReturn(List.of(existing));

        assertEmailTaken(() -> service.registerAndIssueTokens(baseReq(), httpRequest));
        verify(userRepo, never()).delete(any(UserEnt.class));
        verify(studentRepo, never()).save(any());
    }

    @Test
    void register_duplicateEmail_throwsEmailTaken() {
        emailIsTaken("ivan@test.local");

        assertEmailTaken(() -> service.registerAndIssueTokens(baseReq(), httpRequest));
        verify(studentRepo, never()).save(any());
        verify(userRepo, never()).save(any());
    }

    @Test
    void register_recruiterEmail_throwsEmailTaken() {
        UserEnt recruiter = new UserEnt();
        recruiter.setRole(RoleEnum.RECRUITER);
        when(userRepo.findFrontendUsersByNormalizedEmail(
                "ivan@test.local", List.of(RoleEnum.STUDENT, RoleEnum.RECRUITER)))
                .thenReturn(List.of(recruiter));

        assertEmailTaken(() -> service.registerAndIssueTokens(baseReq(), httpRequest));
        verify(studentRepo, never()).save(any());
        verify(userRepo, never()).save(any());
    }

    @Test
    void register_emailDifferentCase_throwsEmailTaken() {
        emailIsTaken("ivan@test.local");
        StudentAccountRegistrationReq req = new StudentAccountRegistrationReq(
                "newuser_x",
                "SecurePass123",
                "SecurePass123",
                "Иван",
                "Иванов",
                "Петрович",
                "Ivan@Test.Local",
                "Москва",
                "+79990001122",
                LocalDate.of(2000, 5, 5),
                null);

        assertEmailTaken(() -> service.registerAndIssueTokens(req, httpRequest));
        verify(studentRepo, never()).save(any());
    }

    @Test
    void register_createsDraftStudentAndUserInOneOperation() {
        stubSuccessfulAuth("newuser_x");
        when(studentRepo.save(any(StudentEnt.class))).thenAnswer(invocation -> invocation.getArgument(0));

        service.registerAndIssueTokens(baseReq(), httpRequest);

        InOrder inOrder = inOrder(studentRepo, userRepo);
        inOrder.verify(studentRepo).save(studentCaptor.capture());
        inOrder.verify(userRepo).save(userCaptor.capture());

        StudentEnt draft = studentCaptor.getValue();
        assertThat(draft.getCity()).isEqualTo("Москва");
        assertThat(draft.getMiddleName()).isEqualTo("Петрович");
        assertThat(draft.isCatalogVisible()).isFalse();
        assertThat(draft.isPublicProfileConsent()).isFalse();
        assertThat(draft.getUserInformation().getFirstName()).isEqualTo("Иван");
        assertThat(draft.getUserInformation().getLastName()).isEqualTo("Иванов");
        assertThat(draft.getUserInformation().getEmail()).isEqualTo("ivan@test.local");
        assertThat(draft.getContactInformation().getPhoneNumber()).isEqualTo("+79990001122");
        assertThat(draft.getBirthDate()).isEqualTo(LocalDate.of(2000, 5, 5));

        UserEnt savedUser = userCaptor.getValue();
        assertThat(savedUser.getRole()).isEqualTo(RoleEnum.STUDENT);
        assertThat(savedUser.getAccountStatus()).isEqualTo(AccountStatus.REGISTRATION);
        assertThat(savedUser.getName()).isEqualTo("Иванов Иван Петрович");
        assertThat(savedUser.isPhoneVerified()).isFalse();
        assertThat(savedUser.isEmailVerified()).isFalse();
        assertThat(savedUser.getEmailOtpHash()).isEqualTo("hash");
        assertThat(savedUser.getEmailOtpExpiresAt()).isAfter(LocalDateTime.now().minusMinutes(1));
        assertThat(savedUser.getStudent()).isSameAs(draft);

        ArgumentCaptor<String> otpCode = ArgumentCaptor.forClass(String.class);
        verify(userRepo, times(2)).findFrontendUsersByNormalizedEmail(
                "ivan@test.local", List.of(RoleEnum.STUDENT, RoleEnum.RECRUITER));
        verify(verificationOtpMailer).trySendStudentEmailOtp(eq("ivan@test.local"), otpCode.capture(), eq(15));
        assertThat(otpCode.getValue()).matches("\\d{4}");
        verify(verificationOtpMailer, never()).trySendRegistrationSuccess(anyString(), anyString());
    }

    @Test
    void register_unknownCity_doesNotCreateStudent() {
        StudentAccountRegistrationReq req = new StudentAccountRegistrationReq(
                "newuser_x",
                "SecurePass123",
                "SecurePass123",
                "Иван",
                "Иванов",
                null,
                "ivan@test.local",
                "Нет такого",
                "+79990001122",
                LocalDate.of(2000, 5, 5),
                null);

        assertThatThrownBy(() -> service.registerAndIssueTokens(req, httpRequest))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("справочник");
        verify(studentRepo, never()).save(any());
    }

    @Test
    void register_mailNotSent_withDevConfirm_stillCreatesAccount() {
        stubSuccessfulAuth("newuser_x");
        when(studentRepo.save(any(StudentEnt.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(verificationOtpMailer.trySendStudentEmailOtp(anyString(), anyString(), anyInt())).thenReturn(false);
        when(mailProperties.isAllowDevConfirm()).thenReturn(true);

        service.registerAndIssueTokens(baseReq(), httpRequest);

        verify(userRepo).save(any(UserEnt.class));
    }

    @Test
    void register_mailNotSent_withoutDevConfirm_throws() {
        when(studentRepo.save(any(StudentEnt.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(verificationOtpMailer.trySendStudentEmailOtp(anyString(), anyString(), anyInt())).thenReturn(false);
        when(mailProperties.isAllowDevConfirm()).thenReturn(false);

        assertThatThrownBy(() -> service.registerAndIssueTokens(baseReq(), httpRequest))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Не удалось отправить код");
        verify(userRepo, never()).save(any());
    }

    @Test
    void resend_mailNotSent_withoutDevConfirm_throws() {
        UserEnt user = pendingStudentWithOtp();
        stubCurrentUser(user);
        when(verificationOtpMailer.trySendStudentEmailOtp(anyString(), anyString(), anyInt())).thenReturn(false);
        when(mailProperties.isAllowDevConfirm()).thenReturn(false);

        assertThatThrownBy(() -> service.resendEmailConfirmation())
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Не удалось отправить код");
        verify(userRepo, never()).save(any());
    }

    @Test
    void confirmEmail_recruiterMailNotSent_withoutDevConfirm_throws() {
        UserEnt user = pendingStudentWithOtp();
        user.setRole(RoleEnum.RECRUITER);
        stubCurrentUser(user);
        when(passwordEncoder.matches("1234", "otp-hash")).thenReturn(true);
        when(verificationOtpMailer.trySendRecruiterRegistrationSuccess(anyString(), anyString())).thenReturn(false);
        when(mailProperties.isAllowDevConfirm()).thenReturn(false);

        assertThatThrownBy(() -> service.confirmEmail("1234"))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Не удалось отправить код");
    }

    @Test
    void confirmEmail_wrongCode_throwsBadRequest() {
        UserEnt user = pendingStudentWithOtp();
        stubCurrentUser(user);
        when(passwordEncoder.matches("0000", "otp-hash")).thenReturn(false);

        assertThatThrownBy(() -> service.confirmEmail("0000"))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Неверный код");
        assertThat(user.isEmailVerified()).isFalse();
    }

    @Test
    void confirmEmail_expired_throwsBadRequest() {
        UserEnt user = pendingStudentWithOtp();
        user.setEmailOtpExpiresAt(LocalDateTime.now().minusMinutes(1));
        stubCurrentUser(user);

        assertThatThrownBy(() -> service.confirmEmail("1234"))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("истёк");
    }

    @Test
    void confirmEmail_lockout_throws429() {
        UserEnt user = pendingStudentWithOtp();
        stubCurrentUser(user);
        doThrow(new TooManyRequestsException("too many"))
                .when(emailOtpAttemptLimiter).checkConfirm(user.getId());

        assertThatThrownBy(() -> service.confirmEmail("1234"))
                .isInstanceOf(TooManyRequestsException.class);
        verify(passwordEncoder, never()).matches(anyString(), anyString());
    }

    @Test
    void confirmEmail_success_marksVerified() {
        UserEnt user = pendingStudentWithOtp();
        stubCurrentUser(user);
        when(passwordEncoder.matches("1234", "otp-hash")).thenReturn(true);

        service.confirmEmail("1234");

        assertThat(user.isEmailVerified()).isTrue();
        assertThat(user.getEmailOtpHash()).isNull();
        assertThat(user.getEmailOtpExpiresAt()).isNull();
        verify(userRepo).save(user);
        verify(verificationOtpMailer, never()).trySendRegistrationSuccess(anyString(), anyString());
        verify(verificationOtpMailer, never()).trySendRecruiterRegistrationSuccess(anyString(), anyString());
    }

    @Test
    void confirmEmail_recruiter_marksVerifiedAndSendsRegistrationMail() {
        UserEnt user = pendingStudentWithOtp();
        user.setRole(RoleEnum.RECRUITER);
        stubCurrentUser(user);
        when(passwordEncoder.matches("1234", "otp-hash")).thenReturn(true);

        service.confirmEmail("1234");

        assertThat(user.isEmailVerified()).isTrue();
        verify(userRepo).save(user);
        verify(verificationOtpMailer).trySendRecruiterRegistrationSuccess("ivan@test.local", "newuser_x");
    }

    @Test
    void resendEmailConfirmation_recruiter_usesRegistrationEmail() {
        UserEnt user = pendingStudentWithOtp();
        user.setRole(RoleEnum.RECRUITER);
        user.setRegistrationEmail("boss@test.local");
        stubCurrentUser(user);

        service.resendEmailConfirmation();

        verify(verificationOtpMailer).trySendRecruiterEmailOtp(eq("boss@test.local"), anyString(), eq(15));
    }

    @Test
    void confirmEmail_alreadyVerified_isNoop() {
        UserEnt user = pendingStudentWithOtp();
        user.setEmailVerified(true);
        stubCurrentUser(user);

        service.confirmEmail("1234");

        verify(emailOtpAttemptLimiter, never()).checkConfirm(any());
        verify(userRepo, never()).save(any());
    }

    @Test
    void confirmEmail_nonStudent_forbidden() {
        UserEnt user = pendingStudentWithOtp();
        user.setRole(RoleEnum.ADMIN);
        stubCurrentUser(user);

        assertThatThrownBy(() -> service.confirmEmail("1234"))
                .isInstanceOf(ForbiddenException.class);
    }

    @Test
    void resendEmailConfirmation_issuesNewOtp() {
        UserEnt user = pendingStudentWithOtp();
        stubCurrentUser(user);

        service.resendEmailConfirmation();

        verify(emailOtpAttemptLimiter).checkResend(user.getId());
        verify(verificationOtpMailer).trySendStudentEmailOtp(eq("ivan@test.local"), anyString(), eq(15));
        verify(userRepo).save(user);
    }

    private void stubSuccessfulAuth(String username) {
        Authentication auth = new UsernamePasswordAuthenticationToken(
                new User(username, "hash", List.of()), null);
        when(authenticationManager.authenticate(any())).thenReturn(auth);
        when(jwtHelper.generateAccessToken(username)).thenReturn("access");
        when(jwtHelper.generateRefreshToken(username)).thenReturn("refresh");
    }

    private void stubCurrentUser(UserEnt user) {
        when(securityHelper.getCurrentUsername()).thenReturn(user.getUsername());
        when(userRepo.findByUsernameFetchingLinks(user.getUsername())).thenReturn(Optional.of(user));
    }

    private static UserEnt pendingStudentWithOtp() {
        UserEnt user = new UserEnt(RoleEnum.STUDENT, "Иванов Иван", "newuser_x", "hash");
        user.setId(UUID.fromString("11111111-1111-1111-1111-111111111111"));
        user.setEmailVerified(false);
        user.setEmailOtpHash("otp-hash");
        user.setEmailOtpExpiresAt(LocalDateTime.now().plusMinutes(10));
        user.setRegistrationEmail("ivan@test.local");
        return user;
    }

    private void emailIsTaken(String normalizedEmail) {
        when(userRepo.findFrontendUsersByNormalizedEmail(
                normalizedEmail, List.of(RoleEnum.STUDENT, RoleEnum.RECRUITER)))
                .thenReturn(List.of(new UserEnt()));
    }

    private static void assertEmailTaken(org.junit.jupiter.api.function.Executable call) {
        assertThatThrownBy(call::execute)
                .isInstanceOf(BadRequestException.class)
                .hasMessage("Эта почта уже занята. Войдите в аккаунт или сбросьте пароль.")
                .hasFieldOrPropertyWithValue("code", "EMAIL_TAKEN");
    }

    private static StudentAccountRegistrationReq baseReq() {
        return new StudentAccountRegistrationReq(
                "newuser_x",
                "SecurePass123",
                "SecurePass123",
                "Иван",
                "Иванов",
                "Петрович",
                "ivan@test.local",
                "Москва",
                "+79990001122",
                LocalDate.of(2000, 5, 5),
                null
        );
    }
}
