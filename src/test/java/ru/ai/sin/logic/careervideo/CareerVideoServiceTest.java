package ru.ai.sin.logic.careervideo;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockMultipartFile;
import ru.ai.sin.config.FileConfig;
import ru.ai.sin.exception.models.NotFoundException;
import ru.ai.sin.helper.SecurityHelper;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class CareerVideoServiceTest {

    @TempDir
    Path dir;

    private FileConfig fileConfig;
    private SecurityHelper securityHelper;
    private CareerVideoService service;

    @BeforeEach
    void setUp() {
        fileConfig = mock(FileConfig.class);
        securityHelper = mock(SecurityHelper.class);
        when(fileConfig.getFilePath()).thenReturn(dir);
        when(fileConfig.getCareerVideoMaxBytes()).thenReturn(80L * 1024 * 1024);
        service = new CareerVideoService(fileConfig, securityHelper);
    }

    @Test
    void openChunk_missingFile_notFound() {
        when(securityHelper.getCurrentRoleOptional()).thenReturn(Optional.of("STUDENT"));

        assertThatThrownBy(() -> service.openChunk(new HttpHeaders()))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void openChunk_recruiter_notFound() throws Exception {
        Files.write(dir.resolve(CareerVideoService.FILE_NAME), new byte[]{1, 2, 3});
        when(securityHelper.getCurrentRoleOptional()).thenReturn(Optional.of("RECRUITER"));

        assertThatThrownBy(() -> service.openChunk(new HttpHeaders()))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void upload_replacesSingleFile() throws Exception {
        service.upload(mp4("first"));
        service.upload(mp4("second"));

        assertThat(Files.list(dir).map(path -> path.getFileName().toString()).toList())
                .containsExactly(CareerVideoService.FILE_NAME);
        assertThat(Files.readString(dir.resolve(CareerVideoService.FILE_NAME))).isEqualTo("second");
    }

    private static MockMultipartFile mp4(String body) {
        return new MockMultipartFile("file", "clip.mp4", "video/mp4", body.getBytes());
    }
}
