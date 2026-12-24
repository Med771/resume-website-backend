package ru.ai.sin.logic.auth;

import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.mockito.ArgumentCaptor;
import ru.ai.sin.config.property.JwtProperties;
import ru.ai.sin.config.property.MailProperties;
import ru.ai.sin.exception.models.BadRequestException;
import ru.ai.sin.exception.models.ForbiddenException;
import ru.ai.sin.helper.AuthRoleGuard;
import ru.ai.sin.helper.JwtHelper;
import ru.ai.sin.helper.SecurityHelper;
import ru.ai.sin.logic.auth.dto.AuthMeDTO;
import ru.ai.sin.logic.auth.dto.CheckEmailReq;
import ru.ai.sin.logic.auth.dto.CheckEmailRes;
import ru.ai.sin.logic.auth.dto.ForgotPasswordReq;
import ru.ai.sin.logic.auth.dto.PatchAuthAccountReq;
import ru.ai.sin.logic.auth.dto.LoginRequest;
import ru.ai.sin.logic.auth.dto.ResetPasswordReq;
import ru.ai.sin.logic.auth.dto.TokenPair;
import ru.ai.sin.logic.registration.EmailOtpAttemptLimiter;
import ru.ai.sin.logic.registration.RegistrationPasswordPolicy;
import ru.ai.sin.logic.verification.VerificationOtpMailer;
import ru.ai.sin.logic.account.AccountEmailService;
import ru.ai.sin.logic.recruiter.RecruiterRepo;
import ru.ai.sin.logic.student.StudentEnt;
import ru.ai.sin.logic.student.StudentRepo;
import ru.ai.sin.logic.user.UserEnt;
import ru.ai.sin.logic.user.UserRepo;
import org.springframework.security.crypto.password.PasswordEncoder;

import ru.ai.sin.models.enums.AccountStatus;
import ru.ai.sin.models.enums.RoleEnum;

import jakarta.servlet.http.Cookie;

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
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceImplTest {

    @Mock
    private AuthenticationManager authenticationManager;

    @Mock
    private JwtHelper jwtHelper;

    @Mock
    private SecurityHelper securityHelper;

    @Mock
    private AuthRoleGuard authRoleGuard;

    @Mock
    private UserDetailsService userDetailsService;

    @Mock
    private UserRepo userRepo;
    @Mock
    private StudentRepo studentRepo;
    @Mock
    private RecruiterRepo recruiterRepo;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private RegistrationPasswordPolicy registrationPasswordPolicy;

    @Mock
    private EmailOtpAttemptLimiter emailOtpAttemptLimiter;

    @Mock
    private VerificationOtpMailer verificationOtpMailer;

    private AuthServiceImpl authService;

    @BeforeEach
    void setUp() {
        JwtProperties jwtProperties = new JwtProperties();
        JwtProperties.CookieProperties cookie = new JwtProperties.CookieProperties();
        cookie.setRefreshTokenName("REFRESH_TOKEN");
        jwtProperties.setCookie(cookie);
        MailProperties mailProperties = new MailProperties();
        mailProperties.setOtpTtlMinutes(15);
        mailProperties.setAllowDevConfirm(false);
        authService = new AuthServiceImpl(
                authenticationManager,
                jwtHelper,
                jwtProperties,
                securityHelper,
                authRoleGuard,
                userDetailsService,
                userRepo,
                passwordEncoder,
                registrationPasswordPolicy,
                emailOtpAttemptLimiter,
                mailProperties,
                verificationOtpMailer,
                new AccountEmailService(userRepo, studentRepo, recruiterRepo));
    }

    @Test
    void login_returnsTokenPairForStudent() {
        UserDetails userDetails = User.withUsername("alice").password("x").roles("STUDENT").build();
        stubAuthentication(userDetails);

        TokenPair pair = authService.login(new LoginRequest("alice", "secret"));

        assertThat(pair.accessToken()).isEqualTo("access-jwt");
        verify(authRoleGuard).requireFrontendUser(userDetails);
    }

    @Test
    void login_byEmail_authenticatesWithAccountUsername() {
        UserEnt user = new UserEnt(RoleEnum.STUDENT, "Alice", "alice", "hash");
        when(userRepo.findFrontendUsersByNormalizedEmail(eq("a@b.c"), any())).thenReturn(List.of(user));
        UserDetails userDetails = User.withUsername("alice").password("x").roles("STUDENT").build();
        Authentication auth = mock(Authentication.class);
        when(auth.getPrincipal()).thenReturn(userDetails);
        when(authenticationManager.authenticate(any(UsernamePasswordAuthenticationToken.class))).thenReturn(auth);
        when(jwtHelper.generateAccessToken("alice")).thenReturn("access-jwt");
        when(jwtHelper.generateRefreshToken("alice")).thenReturn("refresh-jwt");

        TokenPair pair = authService.login(new LoginRequest("A@b.c", "secret"));

        ArgumentCaptor<UsernamePasswordAuthenticationToken> token =
                ArgumentCaptor.forClass(UsernamePasswordAuthenticationToken.class);
        verify(authenticationManager).authenticate(token.capture());
        assertThat(token.getValue().getName()).isEqualTo("alice");
        assertThat(token.getValue().getCredentials()).isEqualTo("secret");
        assertThat(pair.accessToken()).isEqualTo("access-jwt");
    }

    @Test
    void login_unknownEmail_rejectsWithoutPasswordCheck() {
        when(userRepo.findFrontendUsersByNormalizedEmail(eq("missing@b.c"), any())).thenReturn(List.of());

        assertThatThrownBy(() -> authService.login(new LoginRequest("missing@b.c", "secret")))
                .isInstanceOf(BadCredentialsException.class);
        verify(authenticationManager, never()).authenticate(any());
    }

    @Test
    void login_duplicateEmail_rejectsWithoutPasswordCheck() {
        UserEnt first = new UserEnt(RoleEnum.STUDENT, "A", "a", "h1");
        UserEnt second = new UserEnt(RoleEnum.RECRUITER, "B", "b", "h2");
        when(userRepo.findFrontendUsersByNormalizedEmail(eq("shared@b.c"), any()))
                .thenReturn(List.of(first, second));

        assertThatThrownBy(() -> authService.login(new LoginRequest("shared@b.c", "secret")))
                .isInstanceOf(BadCredentialsException.class);
        verify(authenticationManager, never()).authenticate(any());
    }

    @Test
    void adminLogin_returnsTokenPairForAdmin() {
        UserDetails userDetails = User.withUsername("admin").password("x").roles("ADMIN").build();
        stubAuthentication(userDetails);

        TokenPair pair = authService.adminLogin(new LoginRequest("admin", "secret"));

        assertThat(pair.accessToken()).isEqualTo("access-jwt");
        verify(authRoleGuard).requireAdmin(userDetails);
    }

    @Test
    void adminLogin_rejectsNonAdmin() {
        UserDetails userDetails = User.withUsername("student").password("x").roles("STUDENT").build();
        Authentication auth = mock(Authentication.class);
        when(auth.getPrincipal()).thenReturn(userDetails);
        when(authenticationManager.authenticate(any(UsernamePasswordAuthenticationToken.class))).thenReturn(auth);
        doThrow(new ForbiddenException("denied")).when(authRoleGuard).requireAdmin(userDetails);

        assertThatThrownBy(() -> authService.adminLogin(new LoginRequest("student", "secret")))
                .isInstanceOf(ForbiddenException.class);
    }

    @Test
    void refresh_throwsWhenNoRefreshCookie() {
        HttpServletRequest request = mock(HttpServletRequest.class);
        when(request.getCookies()).thenReturn(null);

        assertThatThrownBy(() -> authService.refresh(request))
                .isInstanceOf(BadCredentialsException.class);
    }

    @Test
    void refresh_returnsNewAccessTokenForStudent() {
        HttpServletRequest request = mock(HttpServletRequest.class);
        when(request.getCookies()).thenReturn(new Cookie[]{new Cookie("REFRESH_TOKEN", "rt-value")});
        when(jwtHelper.getUsernameFromRefreshToken("rt-value")).thenReturn("bob");
        UserDetails userDetails = User.withUsername("bob").password("x").roles("STUDENT").build();
        when(userDetailsService.loadUserByUsername("bob")).thenReturn(userDetails);
        when(jwtHelper.generateAccessToken("bob")).thenReturn("new-access");

        assertThat(authService.refresh(request)).isEqualTo("new-access");
        verify(authRoleGuard).requireFrontendUser(userDetails);
    }

    @Test
    void adminRefresh_returnsNewAccessTokenForAdmin() {
        HttpServletRequest request = mock(HttpServletRequest.class);
        when(request.getCookies()).thenReturn(new Cookie[]{new Cookie("REFRESH_TOKEN", "rt-value")});
        when(jwtHelper.getUsernameFromRefreshToken("rt-value")).thenReturn("admin");
        UserDetails userDetails = User.withUsername("admin").password("x").roles("ADMIN").build();
        when(userDetailsService.loadUserByUsername("admin")).thenReturn(userDetails);
        when(jwtHelper.generateAccessToken("admin")).thenReturn("new-access");

        assertThat(authService.adminRefresh(request)).isEqualTo("new-access");
        verify(authRoleGuard).requireAdmin(userDetails);
    }

    @Test
    void getCurrentSession_includesUserId() {
        UUID userId = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
        UserEnt user = new UserEnt(RoleEnum.STUDENT, "Alice", "alice", "hash");
        user.setId(userId);
        user.setAccountStatus(AccountStatus.APPROVED);
        user.setRegistrationEmail("acc@a.ru");
        user.setRegistrationPhone("+79990001122");
        StudentEnt card = new StudentEnt();
        card.setUserInformation(new ru.ai.sin.models.embeddables.UserInformation("Card", "Name", "card@a.ru"));
        user.setStudent(card);

        when(securityHelper.getCurrentUsernameOptional()).thenReturn(Optional.of("alice"));
        when(securityHelper.getCurrentRoleOptional()).thenReturn(Optional.of("STUDENT"));
        when(userRepo.findByUsernameFetchingLinks("alice")).thenReturn(Optional.of(user));

        AuthMeDTO me = authService.getCurrentSession();

        assertThat(me.id()).isEqualTo(userId);
        assertThat(me.username()).isEqualTo("alice");
        assertThat(me.role()).isEqualTo("STUDENT");
        assertThat(me.accountStatus()).isEqualTo("APPROVED");
        assertThat(me.emailVerified()).isFalse();
        assertThat(me.rejectionReason()).isNull();
        assertThat(me.rejectionComment()).isNull();
        assertThat(me.draftGraceEndsAt()).isNull();
        assertThat(me.email()).isEqualTo("acc@a.ru");
        assertThat(me.phoneNumber()).isEqualTo("+79990001122");
    }

    @Test
    void getCurrentSession_admin_includesAccountStatus() {
        UUID userId = UUID.fromString("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb");
        UserEnt user = new UserEnt(RoleEnum.ADMIN, "Admin", "admin", "hash");
        user.setId(userId);
        user.setAccountStatus(AccountStatus.APPROVED);

        when(securityHelper.getCurrentUsernameOptional()).thenReturn(Optional.of("admin"));
        when(securityHelper.getCurrentRoleOptional()).thenReturn(Optional.of("ADMIN"));
        when(userRepo.findByUsernameFetchingLinks("admin")).thenReturn(Optional.of(user));

        AuthMeDTO me = authService.getCurrentSession();

        assertThat(me.id()).isEqualTo(userId);
        assertThat(me.username()).isEqualTo("admin");
        assertThat(me.role()).isEqualTo("ADMIN");
        assertThat(me.accountStatus()).isEqualTo("APPROVED");
        assertThat(me.rejectionReason()).isNull();
        assertThat(me.rejectionComment()).isNull();
        assertThat(me.draftGraceEndsAt()).isNull();
    }

    @Test
    void getCurrentSession_rejectedStudent_includesRejection() {
        UserEnt user = new UserEnt(RoleEnum.STUDENT, "Alice", "alice", "hash");
        user.setAccountStatus(AccountStatus.REJECTED);
        StudentEnt student = new StudentEnt();
        student.setRejectionReason("INCOMPLETE_PROFILE");
        student.setRejectionComment("Нет описания опыта");
        user.setStudent(student);

        when(securityHelper.getCurrentUsernameOptional()).thenReturn(Optional.of("alice"));
        when(securityHelper.getCurrentRoleOptional()).thenReturn(Optional.of("STUDENT"));
        when(userRepo.findByUsernameFetchingLinks("alice")).thenReturn(Optional.of(user));

        AuthMeDTO me = authService.getCurrentSession();

        assertThat(me.accountStatus()).isEqualTo("REJECTED");
        assertThat(me.rejectionReason()).isEqualTo("INCOMPLETE_PROFILE");
        assertThat(me.rejectionComment()).isEqualTo("Нет описания опыта");
    }

    @Test
    void patchAccount_timezoneName_isStoredAsSent() {
        UserEnt user = accountUser("me@a.ru", true);
        when(securityHelper.getCurrentUsername()).thenReturn("alice");
        when(userRepo.findByUsernameFetchingLinks("alice")).thenReturn(Optional.of(user));

        AuthMeDTO me = authService.patchCurrentAccount(new PatchAuthAccountReq(null, null, " Europe/Moscow "));

        assertThat(user.getTimezone()).isEqualTo("Europe/Moscow");
        assertThat(me.timezone()).isEqualTo("Europe/Moscow");
    }

    @Test
    void patchAccount_timezoneOffset_isStoredAsSent() {
        UserEnt user = accountUser("me@a.ru", true);
        when(securityHelper.getCurrentUsername()).thenReturn("alice");
        when(userRepo.findByUsernameFetchingLinks("alice")).thenReturn(Optional.of(user));

        AuthMeDTO me = authService.patchCurrentAccount(new PatchAuthAccountReq(null, null, "+3"));

        assertThat(user.getTimezone()).isEqualTo("+3");
        assertThat(me.timezone()).isEqualTo("+3");
    }

    @Test
    void patchAccount_unknownTimezone_rejected() {
        UserEnt user = accountUser("me@a.ru", true);
        user.setTimezone("Europe/Moscow");
        when(securityHelper.getCurrentUsername()).thenReturn("alice");
        when(userRepo.findByUsernameFetchingLinks("alice")).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> authService.patchCurrentAccount(new PatchAuthAccountReq(null, null, "Mars/Base")))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("Укажите таймзону");
        assertThat(user.getTimezone()).isEqualTo("Europe/Moscow");
    }

    @Test
    void patchAccount_blankTimezone_keepsStored() {
        UserEnt user = accountUser("me@a.ru", true);
        user.setTimezone("+3");
        when(securityHelper.getCurrentUsername()).thenReturn("alice");
        when(userRepo.findByUsernameFetchingLinks("alice")).thenReturn(Optional.of(user));

        AuthMeDTO me = authService.patchCurrentAccount(new PatchAuthAccountReq(null, null, "  "));

        assertThat(user.getTimezone()).isEqualTo("+3");
        assertThat(me.timezone()).isEqualTo("+3");
    }

    @Test
    void session_withoutTimezone_returnsNull() {
        UserEnt user = accountUser("me@a.ru", true);
        when(securityHelper.getCurrentUsernameOptional()).thenReturn(Optional.of("alice"));
        when(securityHelper.getCurrentRoleOptional()).thenReturn(Optional.of("STUDENT"));
        when(userRepo.findByUsernameFetchingLinks("alice")).thenReturn(Optional.of(user));

        assertThat(authService.getCurrentSession().timezone()).isNull();
    }

    @Test
    void checkEmail_free_returnsFalse() {
        when(userRepo.findFrontendUsersByNormalizedEmail(eq("free@test.local"), any())).thenReturn(List.of());

        CheckEmailRes result = authService.checkEmail(new CheckEmailReq("free@test.local"));

        assertThat(result.taken()).isFalse();
    }

    @Test
    void checkEmail_studentEmail_returnsTrue() {
        UserEnt student = new UserEnt(RoleEnum.STUDENT, "Student", "student", "hash");
        when(userRepo.findFrontendUsersByNormalizedEmail(eq("ivan@test.local"), any())).thenReturn(List.of(student));

        assertThat(authService.checkEmail(new CheckEmailReq("ivan@test.local")).taken()).isTrue();
    }

    @Test
    void checkEmail_recruiterEmail_returnsTrue() {
        UserEnt recruiter = new UserEnt(RoleEnum.RECRUITER, "Boss", "boss", "hash");
        when(userRepo.findFrontendUsersByNormalizedEmail(eq("boss@test.local"), any())).thenReturn(List.of(recruiter));

        assertThat(authService.checkEmail(new CheckEmailReq("boss@test.local")).taken()).isTrue();
    }

    @Test
    void checkEmail_otherCase_usesNormalizedEmail() {
        when(userRepo.findFrontendUsersByNormalizedEmail(eq("ivan@test.local"), any())).thenReturn(List.of());

        assertThat(authService.checkEmail(new CheckEmailReq(" Ivan@Test.Local ")).taken()).isFalse();
        verify(userRepo).findFrontendUsersByNormalizedEmail(eq("ivan@test.local"), any());
    }

    @Test
    void checkEmail_invalid_badRequest() {
        assertThatThrownBy(() -> authService.checkEmail(new CheckEmailReq("not-an-email")))
                .isInstanceOf(BadRequestException.class);
        verify(userRepo, never()).findFrontendUsersByNormalizedEmail(anyString(), any());
    }

    @Test
    void patchAccount_foreignEmail_rejected() {
        UserEnt user = accountUser("me@a.ru", true);
        UserEnt other = new UserEnt(RoleEnum.STUDENT, "Other", "other", "hash");
        other.setId(UUID.fromString("cccccccc-cccc-cccc-cccc-cccccccccccc"));
        when(securityHelper.getCurrentUsername()).thenReturn("alice");
        when(userRepo.findByUsernameFetchingLinks("alice")).thenReturn(Optional.of(user));
        when(userRepo.findFrontendUsersByNormalizedEmail(eq("other@a.ru"), any())).thenReturn(List.of(other));

        assertThatThrownBy(() -> authService.patchCurrentAccount(new PatchAuthAccountReq("other@a.ru", null, null)))
                .isInstanceOf(BadRequestException.class);
        assertThat(user.getRegistrationEmail()).isEqualTo("me@a.ru");
        assertThat(user.isEmailVerified()).isTrue();
        assertThat(user.getStudent().getUserInformation().getEmail()).isEqualTo("card@a.ru");
    }

    @Test
    void patchAccount_sameEmail_keepsVerified() {
        UserEnt user = accountUser("me@a.ru", true);
        when(securityHelper.getCurrentUsername()).thenReturn("alice");
        when(userRepo.findByUsernameFetchingLinks("alice")).thenReturn(Optional.of(user));

        AuthMeDTO me = authService.patchCurrentAccount(new PatchAuthAccountReq("Me@A.ru", "  ", null));

        assertThat(me.emailVerified()).isTrue();
        assertThat(user.getRegistrationEmail()).isEqualTo("me@a.ru");
        verify(verificationOtpMailer, never()).trySendStudentEmailOtp(anyString(), anyString(), anyInt());
        assertThat(user.getStudent().getUserInformation().getEmail()).isEqualTo("card@a.ru");
    }

    @Test
    void patchAccount_newEmail_resetsVerifiedAndKeepsCard() {
        UserEnt user = accountUser("me@a.ru", true);
        when(securityHelper.getCurrentUsername()).thenReturn("alice");
        when(userRepo.findByUsernameFetchingLinks("alice")).thenReturn(Optional.of(user));
        when(userRepo.findFrontendUsersByNormalizedEmail(eq("new@a.ru"), any())).thenReturn(List.of(user));
        when(passwordEncoder.encode(anyString())).thenReturn("otp-hash");
        when(verificationOtpMailer.trySendStudentEmailOtp(eq("new@a.ru"), anyString(), anyInt())).thenReturn(true);

        AuthMeDTO me = authService.patchCurrentAccount(new PatchAuthAccountReq("new@a.ru", "+79991112233", null));

        assertThat(user.getRegistrationEmail()).isEqualTo("new@a.ru");
        assertThat(user.isEmailVerified()).isFalse();
        assertThat(user.getRegistrationPhone()).isEqualTo("+79991112233");
        assertThat(me.emailVerified()).isFalse();
        assertThat(user.getStudent().getUserInformation().getEmail()).isEqualTo("new@a.ru");
    }

    @Test
    void checkEmail_unverifiedRegistration_returnsFalse() {
        UserEnt student = new UserEnt(RoleEnum.STUDENT, "Student", "student", "hash");
        student.setEmailVerified(false);
        student.setAccountStatus(AccountStatus.REGISTRATION);
        when(userRepo.findFrontendUsersByNormalizedEmail(eq("ivan@test.local"), any())).thenReturn(List.of(student));

        assertThat(authService.checkEmail(new CheckEmailReq("ivan@test.local")).taken()).isFalse();
    }

    private static UserEnt accountUser(String registrationEmail, boolean verified) {
        UserEnt user = new UserEnt(RoleEnum.STUDENT, "Alice", "alice", "hash");
        user.setId(UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa"));
        user.setAccountStatus(AccountStatus.APPROVED);
        user.setRegistrationEmail(registrationEmail);
        user.setEmailVerified(verified);
        StudentEnt card = new StudentEnt();
        card.setUserInformation(new ru.ai.sin.models.embeddables.UserInformation("Card", "Name", "card@a.ru"));
        user.setStudent(card);
        return user;
    }

    @Test
    void forgotPassword_unknownEmail_doesNotSend() {
        when(userRepo.findFrontendUsersByNormalizedEmail(eq("missing@b.c"), any())).thenReturn(List.of());

        authService.forgotPassword(new ForgotPasswordReq("missing@b.c"), requestWithIp());

        verify(verificationOtpMailer, never()).trySendPasswordReset(anyString(), anyString(), anyInt(), anyString());
        verify(userRepo, never()).save(any());
    }

    @Test
    void forgotPassword_admin_doesNotSend() {
        UserEnt admin = new UserEnt(RoleEnum.ADMIN, "Admin", "admin", "old-hash");
        when(userRepo.findFrontendUsersByNormalizedEmail(eq("admin@b.c"), any())).thenReturn(List.of(admin));

        authService.forgotPassword(new ForgotPasswordReq("admin@b.c"), requestWithIp());

        verify(verificationOtpMailer, never()).trySendPasswordReset(anyString(), anyString(), anyInt(), anyString());
        verify(userRepo, never()).save(any());
    }

    @Test
    void forgotPassword_twoAccounts_doesNotSend() {
        UserEnt first = new UserEnt(RoleEnum.STUDENT, "A", "a", "h1");
        UserEnt second = new UserEnt(RoleEnum.RECRUITER, "B", "b", "h2");
        when(userRepo.findFrontendUsersByNormalizedEmail(eq("shared@b.c"), any()))
                .thenReturn(List.of(first, second));

        authService.forgotPassword(new ForgotPasswordReq("shared@b.c"), requestWithIp());

        verify(verificationOtpMailer, never()).trySendPasswordReset(anyString(), anyString(), anyInt(), anyString());
    }

    @Test
    void forgotPassword_sendsFourDigitsAndStoresHash() {
        UserEnt user = new UserEnt(RoleEnum.STUDENT, "Alice", "alice", "old-hash");
        when(userRepo.findFrontendUsersByNormalizedEmail(eq("a@b.c"), any())).thenReturn(List.of(user));
        when(verificationOtpMailer.trySendPasswordReset(anyString(), anyString(), anyInt(), anyString())).thenReturn(true);
        when(passwordEncoder.encode(anyString())).thenReturn("reset-hash");

        authService.forgotPassword(new ForgotPasswordReq("A@b.c"), requestWithIp());

        ArgumentCaptor<String> code = ArgumentCaptor.forClass(String.class);
        verify(verificationOtpMailer).trySendPasswordReset(eq("a@b.c"), code.capture(), eq(15), eq("alice"));
        assertThat(code.getValue()).matches("\\d{4}");
        assertThat(user.getPasswordResetOtpHash()).isEqualTo("reset-hash");
        assertThat(user.getPasswordResetOtpExpiresAt()).isAfter(LocalDateTime.now());
        verify(userRepo).save(user);
    }

    @Test
    void forgotPassword_mailNotSent_doesNotStoreHash() {
        UserEnt user = new UserEnt(RoleEnum.RECRUITER, "Bob", "bob", "old-hash");
        when(userRepo.findFrontendUsersByNormalizedEmail(eq("bob@b.c"), any())).thenReturn(List.of(user));
        when(verificationOtpMailer.trySendPasswordReset(anyString(), anyString(), anyInt(), anyString())).thenReturn(false);

        authService.forgotPassword(new ForgotPasswordReq("bob@b.c"), requestWithIp());

        assertThat(user.getPasswordResetOtpHash()).isNull();
        verify(userRepo, never()).save(any());
    }

    @Test
    void resetPassword_success_replacesHashAndClearsCode() {
        UserEnt user = resetUser();
        when(userRepo.findFrontendUsersByNormalizedEmail(eq("a@b.c"), any())).thenReturn(List.of(user));
        when(passwordEncoder.matches("1234", "reset-hash")).thenReturn(true);
        when(passwordEncoder.encode("NewPassword123")).thenReturn("new-hash");

        authService.resetPassword(
                new ResetPasswordReq("a@b.c", "1234", "NewPassword123", "NewPassword123"),
                requestWithIp());

        assertThat(user.getPasswordHash()).isEqualTo("new-hash");
        assertThat(user.getPasswordResetOtpHash()).isNull();
        assertThat(user.getPasswordResetOtpExpiresAt()).isNull();
        verify(registrationPasswordPolicy).validate("NewPassword123");
        verify(userRepo).save(user);
    }

    @Test
    void resetPassword_wrongCode_keepsPassword() {
        UserEnt user = resetUser();
        when(userRepo.findFrontendUsersByNormalizedEmail(eq("a@b.c"), any())).thenReturn(List.of(user));
        when(passwordEncoder.matches("9999", "reset-hash")).thenReturn(false);

        assertThatThrownBy(() -> authService.resetPassword(
                new ResetPasswordReq("a@b.c", "9999", "NewPassword123", "NewPassword123"),
                requestWithIp()))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("Неверный или просроченный код");
        assertThat(user.getPasswordHash()).isEqualTo("old-hash");
    }

    @Test
    void resetPassword_expiredCode_sameError() {
        UserEnt user = resetUser();
        user.setPasswordResetOtpExpiresAt(LocalDateTime.now().minusMinutes(1));
        when(userRepo.findFrontendUsersByNormalizedEmail(eq("a@b.c"), any())).thenReturn(List.of(user));

        assertThatThrownBy(() -> authService.resetPassword(
                new ResetPasswordReq("a@b.c", "1234", "NewPassword123", "NewPassword123"),
                requestWithIp()))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("Неверный или просроченный код");
        verify(passwordEncoder, never()).matches(anyString(), anyString());
    }

    @Test
    void resetPassword_unknownOrAdmin_sameError() {
        when(userRepo.findFrontendUsersByNormalizedEmail(eq("admin@b.c"), any())).thenReturn(List.of());

        assertThatThrownBy(() -> authService.resetPassword(
                new ResetPasswordReq("admin@b.c", "1234", "NewPassword123", "NewPassword123"),
                requestWithIp()))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("Неверный или просроченный код");
    }

    @Test
    void resetPassword_repeatAfterSuccess_rejected() {
        UserEnt user = resetUser();
        when(userRepo.findFrontendUsersByNormalizedEmail(eq("a@b.c"), any())).thenReturn(List.of(user));
        when(passwordEncoder.matches("1234", "reset-hash")).thenReturn(true);
        when(passwordEncoder.encode("NewPassword123")).thenReturn("new-hash");
        ResetPasswordReq req = new ResetPasswordReq("a@b.c", "1234", "NewPassword123", "NewPassword123");

        authService.resetPassword(req, requestWithIp());

        assertThatThrownBy(() -> authService.resetPassword(req, requestWithIp()))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("Неверный или просроченный код");
    }

    private static UserEnt resetUser() {
        UserEnt user = new UserEnt(RoleEnum.STUDENT, "Alice", "alice", "old-hash");
        user.setPasswordResetOtpHash("reset-hash");
        user.setPasswordResetOtpExpiresAt(LocalDateTime.now().plusMinutes(10));
        return user;
    }

    private static HttpServletRequest requestWithIp() {
        HttpServletRequest request = mock(HttpServletRequest.class);
        when(request.getRemoteAddr()).thenReturn("10.0.0.8");
        return request;
    }

    private void stubAuthentication(UserDetails userDetails) {
        Authentication auth = mock(Authentication.class);
        when(auth.getPrincipal()).thenReturn(userDetails);
        when(authenticationManager.authenticate(any(UsernamePasswordAuthenticationToken.class))).thenReturn(auth);
        when(jwtHelper.generateAccessToken(userDetails.getUsername())).thenReturn("access-jwt");
        when(jwtHelper.generateRefreshToken(userDetails.getUsername())).thenReturn("refresh-jwt");
    }
}
