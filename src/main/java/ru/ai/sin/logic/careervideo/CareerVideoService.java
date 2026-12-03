package ru.ai.sin.logic.careervideo;

import lombok.RequiredArgsConstructor;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.support.ResourceRegion;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpRange;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import ru.ai.sin.config.FileConfig;
import ru.ai.sin.exception.models.BadRequestException;
import ru.ai.sin.exception.models.NotFoundException;
import ru.ai.sin.helper.SecurityHelper;
import ru.ai.sin.models.enums.RoleEnum;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Locale;

@Service
@RequiredArgsConstructor
public class CareerVideoService {

    static final String FILE_NAME = "career-center.mp4";
    private static final long CHUNK_BYTES = 1024 * 1024;

    private final FileConfig fileConfig;
    private final SecurityHelper securityHelper;

    public void upload(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BadRequestException("Нужен файл mp4");
        }
        if (file.getSize() > fileConfig.getCareerVideoMaxBytes()) {
            throw new BadRequestException("Ролик слишком большой");
        }
        String original = file.getOriginalFilename() == null ? "" : file.getOriginalFilename();
        String contentType = file.getContentType() == null ? "" : file.getContentType().toLowerCase(Locale.ROOT);
        if (!original.toLowerCase(Locale.ROOT).endsWith(".mp4") || !"video/mp4".equals(contentType)) {
            throw new BadRequestException("Нужен файл mp4");
        }
        Path dir = fileConfig.getFilePath();
        Path target = dir.resolve(FILE_NAME);
        Path part = dir.resolve(FILE_NAME + ".part");
        try (InputStream in = file.getInputStream()) {
            Files.copy(in, part, StandardCopyOption.REPLACE_EXISTING);
            moveIntoPlace(part, target);
        } catch (IOException e) {
            try {
                Files.deleteIfExists(part);
            } catch (IOException ignored) {
                // временный файл уберёт следующая загрузка
            }
            throw new BadRequestException("Не удалось сохранить ролик");
        }
    }

    public ResourceRegion openChunk(HttpHeaders headers) {
        if (securityHelper.getCurrentRoleOptional().filter(role -> RoleEnum.STUDENT.getRole().equals(role)).isEmpty()) {
            throw new NotFoundException("Ролик не найден");
        }
        Path target = fileConfig.getFilePath().resolve(FILE_NAME);
        if (!Files.isRegularFile(target)) {
            throw new NotFoundException("Ролик не найден");
        }
        FileSystemResource resource = new FileSystemResource(target);
        long length;
        try {
            length = resource.contentLength();
        } catch (IOException e) {
            throw new NotFoundException("Ролик не найден");
        }
        if (length <= 0) {
            throw new NotFoundException("Ролик не найден");
        }
        long start = 0;
        long end = length - 1;
        List<HttpRange> ranges = headers == null ? List.of() : headers.getRange();
        if (!ranges.isEmpty()) {
            HttpRange range = ranges.get(0);
            start = range.getRangeStart(length);
            end = range.getRangeEnd(length);
        }
        long size = Math.min(CHUNK_BYTES, end - start + 1);
        return new ResourceRegion(resource, start, size);
    }

    private static void moveIntoPlace(Path part, Path target) throws IOException {
        try {
            Files.move(part, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(part, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }
}
