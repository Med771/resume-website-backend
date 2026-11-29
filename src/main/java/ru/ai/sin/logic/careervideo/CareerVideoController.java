package ru.ai.sin.logic.careervideo;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.support.ResourceRegion;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequiredArgsConstructor
@Tag(name = "Career video", description = "Один ролик центра карьеры. Смотрит только студент.")
public class CareerVideoController {

    private final CareerVideoService careerVideoService;

    @Operation(summary = "Загрузить ролик центра карьеры", description = "Только админ. Часть multipart `file`, тип video/mp4. Повторная загрузка заменяет файл.")
    @PostMapping(path = "/admin/career-video", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void upload(@RequestPart("file") MultipartFile file) {
        careerVideoService.upload(file);
    }

    @Operation(summary = "Ролик центра карьеры", description = "Только студент. Ответ — кусок mp4, заголовок Range поддерживается. Файла нет — 404.")
    @GetMapping("/student/career-video")
    @PreAuthorize("hasAnyRole('STUDENT', 'RECRUITER', 'ADMIN')")
    public ResponseEntity<ResourceRegion> play(@RequestHeader HttpHeaders headers) {
        return ResponseEntity.status(HttpStatus.PARTIAL_CONTENT)
                .contentType(MediaType.parseMediaType("video/mp4"))
                .header(HttpHeaders.ACCEPT_RANGES, "bytes")
                .body(careerVideoService.openChunk(headers));
    }
}
