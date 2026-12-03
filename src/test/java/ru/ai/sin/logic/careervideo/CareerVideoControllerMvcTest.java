package ru.ai.sin.logic.careervideo;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import ru.ai.sin.config.MethodSecurityTestConfig;
import ru.ai.sin.exception.GlobalExceptionHandler;
import ru.ai.sin.filter.JwtCookieAuthenticationFilter;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = CareerVideoController.class)
@AutoConfigureMockMvc(addFilters = false)
@Import({MethodSecurityTestConfig.class, GlobalExceptionHandler.class})
class CareerVideoControllerMvcTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private CareerVideoService careerVideoService;

    @MockitoBean
    private JwtCookieAuthenticationFilter jwtCookieAuthenticationFilter;

    @Test
    void play_unauthorizedWithoutAuth() throws Exception {
        mockMvc.perform(get("/student/career-video"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(roles = "STUDENT")
    void upload_forbiddenForStudent() throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "clip.mp4", "video/mp4", new byte[]{1});
        mockMvc.perform(multipart("/admin/career-video").file(file).with(csrf()))
                .andExpect(status().isForbidden());
    }

    @Test
    void upload_unauthorizedWithoutAuth() throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "clip.mp4", MediaType.APPLICATION_OCTET_STREAM_VALUE, new byte[]{1});
        mockMvc.perform(multipart("/admin/career-video").file(file))
                .andExpect(status().isUnauthorized());
    }
}
