package com.narayam.calendar;

import com.narayam.auth.AuthService;
import com.narayam.common.ApiException;
import com.narayam.common.ErrorCode;
import java.io.IOException;
import java.io.UncheckedIOException;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** Both routes need calendar write permission. The fixed paths win over /{date}. */
@RestController
@RequestMapping("/api/calendar")
@PreAuthorize("hasAnyRole('ADMIN','COUNTER_STAFF')")
public class CalendarImportController {

    private final CalendarFileService files;

    public CalendarImportController(CalendarFileService files) {
        this.files = files;
    }

    @GetMapping("/template")
    ResponseEntity<byte[]> template(@AuthenticationPrincipal AuthService.Principal actor,
            @RequestParam("format") String format) {
        files.requireWrite(actor);
        return switch (format) {
            case "csv" -> download("calendar-template.csv", "text/csv;charset=UTF-8", files.csvTemplate());
            case "xlsx" -> download("calendar-template.xlsx",
                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", files.xlsxTemplate());
            default -> throw new ApiException(ErrorCode.VALIDATION_FAILED);
        };
    }

    /** Without {@code dryRun=false} nothing is saved. */
    @PostMapping("/import")
    CalendarImportResult importFile(@AuthenticationPrincipal AuthService.Principal actor,
            @RequestParam("file") MultipartFile file,
            @RequestParam(name = "dryRun", defaultValue = "true") boolean dryRun) {
        files.requireWrite(actor);
        if (file.getSize() > CalendarFileService.MAX_BYTES) {
            throw new ApiException(ErrorCode.IMPORT_INVALID);
        }
        try {
            // Parsed before the transaction starts, so the only connection is not held meanwhile
            return files.importRows(actor,
                    CalendarFileService.read(file.getOriginalFilename(), file.getBytes()), dryRun);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static ResponseEntity<byte[]> download(String fileName, String type, byte[] body) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_TYPE, type)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(fileName).build().toString())
                .header("X-Content-Type-Options", "nosniff")
                .body(body);
    }
}
