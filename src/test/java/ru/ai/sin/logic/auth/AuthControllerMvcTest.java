package ru.ai.sin.logic.auth;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseCookie;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import ru.ai.sin.config.MethodSecurityTestConfig;
import ru.ai.sin.filter.JwtCookieAuthenticationFilter;
import ru.ai.sin.helper.CookieHelper;
import ru.ai.sin.logic.auth.dto.AuthMeDTO;
import ru.ai.sin.logic.auth.dto.ForgotPasswordReq;
import ru.ai.sin.logic.auth.dto.LoginRequest;
import ru.ai.sin.logic.auth.dto.ResetPasswordReq;
import ru.ai.sin.logic.auth.dto.TokenPair;
import ru.ai.sin.logic.recruiter.registration.RecruiterSelfRegistrationService;
import ru.ai.sin.logic.registration.StudentRegistrationService;

import jakarta.servlet.http.HttpServletRequest;

import java.time.LocalDate;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = AuthController.class)
@AutoConfigureMockMvc(addFilters = false)
@Import(MethodSecurityTestConfig.class)
class AuthControllerMvcTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AuthService authService;

    @MockitoBean
    private StudentRegistrationService studentRegistrationService;

    @MockitoBean
    private RecruiterSelfRegistrationService recruiterSelfRegistrationService;

    @MockitoBean
    private CookieHelper cookieHelper;

    @MockitoBean
    private JwtCookieAuthenticationFilter jwtCookieAuthenticationFilter;

    @Test
    void login_noContentAndSetsCookies() throws Exception {
        when(authService.login(any(LoginRequest.class)))
                .thenReturn(new TokenPair("access-jwt", "refresh-jwt"));
        when(cookieHelper.createAccessTokenCookie("access-jwt"))
                .thenReturn(ResponseCookie.from("ACCESS_TOKEN", "access-jwt").path("/").build());
        when(cookieHelper.createRefreshTokenCookie("refresh-jwt"))
                .thenReturn(ResponseCookie.from("REFRESH_TOKEN", "refresh-jwt").path("/").build());

        mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"u\",\"password\":\"p\"}"))
                .andExpect(status().isNoContent())
                .andExpect(header().exists(HttpHeaders.SET_COOKIE));

        verify(authService).login(any(LoginRequest.class));
    }

    @Test
    void me_returnsAccountStatusForAdminSession() throws Exception {
        when(authService.getCurrentSession()).thenReturn(new AuthMeDTO(
                UUID.fromString("11111111-1111-1111-1111-111111111111"),
                "admin",
                "ADMIN",
                "APPROVED",
                true,
                false,
                null,
                null,
                null,
                null,
                null,
                null));

        mockMvc.perform(get("/auth/me"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("ADMIN"))
                .andExpect(jsonPath("$.accountStatus").value("APPROVED"));
    }

    @Test
    void patchMe_unauthorizedWithoutAuth() throws Exception {
        mockMvc.perform(patch("/auth/me")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"a@b.c\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void refresh_noContent() throws Exception {
        when(authService.refresh(any(HttpServletRequest.class))).thenReturn("new-access");
        when(cookieHelper.createAccessTokenCookie("new-access"))
                .thenReturn(ResponseCookie.from("ACCESS_TOKEN", "new-access").path("/").build());

        mockMvc.perform(post("/auth/refresh"))
                .andExpect(status().isNoContent());

        verify(authService).refresh(any(HttpServletRequest.class));
    }

    @Test
    void logout_noContent() throws Exception {
        when(cookieHelper.clearAccessTokenCookie())
                .thenReturn(ResponseCookie.from("ACCESS_TOKEN", "").path("/").maxAge(0).build());
        when(cookieHelper.clearRefreshTokenCookie())
                .thenReturn(ResponseCookie.from("REFRESH_TOKEN", "").path("/").maxAge(0).build());

        mockMvc.perform(post("/auth/logout"))
                .andExpect(status().isNoContent());
    }

    @Test
    void registerStudent_noVerificationId_noContentAndSetsCookies() throws Exception {
        when(studentRegistrationService.registerAndIssueTokens(any(), any(HttpServletRequest.class)))
                .thenReturn(new TokenPair("access-jwt", "refresh-jwt"));
        when(cookieHelper.createAccessTokenCookie("access-jwt"))
                .thenReturn(ResponseCookie.from("ACCESS_TOKEN", "access-jwt").path("/").build());
        when(cookieHelper.createRefreshTokenCookie("refresh-jwt"))
                .thenReturn(ResponseCookie.from("REFRESH_TOKEN", "refresh-jwt").path("/").build());

        mockMvc.perform(post("/auth/register-student")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "username": "newuser_x",
                                  "password": "SecurePass123",
                                  "passwordConfirm": "SecurePass123",
                                  "email": "ivan@test.local",
                                  "phoneNumber": "+79990001122",
                                  "birthDate": "2000-05-05"
                                }
                                """))
                .andExpect(status().isNoContent())
                .andExpect(header().exists(HttpHeaders.SET_COOKIE));

        verify(studentRegistrationService).registerAndIssueTokens(any(), any(HttpServletRequest.class));
    }

    @Test
    void registerStudent_missingEmail_badRequest() throws Exception {
        mockMvc.perform(post("/auth/register-student")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "username": "newuser_x",
                                  "password": "SecurePass123",
                                  "passwordConfirm": "SecurePass123",
                                  "phoneNumber": "+79990001122"
                                }
                                """))
                .andExpect(status().isBadRequest());

        verify(studentRegistrationService, never()).registerAndIssueTokens(any(), any());
    }

    @Test
    void registerStudent_underFourteen_badRequest() throws Exception {
        String tooYoung = LocalDate.now().minusYears(13).toString();

        mockMvc.perform(post("/auth/register-student")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "username": "newuser_x",
                                  "password": "SecurePass123",
                                  "passwordConfirm": "SecurePass123",
                                  "email": "ivan@test.local",
                                  "phoneNumber": "+79990001122",
                                  "birthDate": "%s"
                                }
                                """.formatted(tooYoung)))
                .andExpect(status().isBadRequest());

        verify(studentRegistrationService, never()).registerAndIssueTokens(any(), any());
    }

    @Test
    void confirmEmail_unauthorizedWithoutSession() throws Exception {
        mockMvc.perform(post("/auth/confirm-email")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"1234\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void resendEmailConfirmation_unauthorizedWithoutSession() throws Exception {
        mockMvc.perform(post("/auth/resend-email-confirmation"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(roles = "STUDENT")
    void confirmEmail_student_noContent() throws Exception {
        mockMvc.perform(post("/auth/confirm-email")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"1234\"}")
                        .with(csrf()))
                .andExpect(status().isNoContent());

        verify(studentRegistrationService).confirmEmail("1234");
    }

    @Test
    @WithMockUser(roles = "STUDENT")
    void resendEmailConfirmation_student_noContent() throws Exception {
        mockMvc.perform(post("/auth/resend-email-confirmation").with(csrf()))
                .andExpect(status().isNoContent());

        verify(studentRegistrationService).resendEmailConfirmation();
    }

    @Test
    @WithMockUser(roles = "RECRUITER")
    void confirmEmail_recruiter_noContent() throws Exception {
        mockMvc.perform(post("/auth/confirm-email")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"1234\"}")
                        .with(csrf()))
                .andExpect(status().isNoContent());

        verify(studentRegistrationService).confirmEmail("1234");
    }

    @Test
    void forgotPassword_noContent() throws Exception {
        mockMvc.perform(post("/auth/forgot-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"a@b.c\"}"))
                .andExpect(status().isNoContent());

        verify(authService).forgotPassword(eq(new ForgotPasswordReq("a@b.c")), any(HttpServletRequest.class));
    }

    @Test
    void forgotPassword_invalidEmail_badRequest() throws Exception {
        mockMvc.perform(post("/auth/forgot-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"not-an-email\"}"))
                .andExpect(status().isBadRequest());

        verify(authService, never()).forgotPassword(any(), any());
    }

    @Test
    void resetPassword_noContent() throws Exception {
        mockMvc.perform(post("/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "a@b.c",
                                  "code": "1234",
                                  "newPassword": "NewPassword123",
                                  "passwordConfirm": "NewPassword123"
                                }
                                """))
                .andExpect(status().isNoContent());

        verify(authService).resetPassword(eq(new ResetPasswordReq(
                "a@b.c", "1234", "NewPassword123", "NewPassword123")), any(HttpServletRequest.class));
    }

    @Test
    void resetPassword_shortCode_badRequest() throws Exception {
        mockMvc.perform(post("/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "a@b.c",
                                  "code": "12",
                                  "newPassword": "NewPassword123",
                                  "passwordConfirm": "NewPassword123"
                                }
                                """))
                .andExpect(status().isBadRequest());

        verify(authService, never()).resetPassword(any(), any());
    }
}
