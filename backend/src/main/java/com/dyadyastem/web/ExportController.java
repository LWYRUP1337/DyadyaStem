package com.dyadyastem.web;

import java.io.IOException;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import com.dyadyastem.security.TokenService;
import com.dyadyastem.service.ExportService;

import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;

@Tag(name = "export")
@RestController
public class ExportController {

    private static final String XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
    private static final DateTimeFormatter FILE_DATE = DateTimeFormatter.ofPattern("MM-dd-uuuu", Locale.ROOT);

    private final ExportService exports;

    public ExportController(ExportService exports) {
        this.exports = exports;
    }

    @ApiResponse(responseCode = "200", description = "XLSX workbook with projects and fragments",
            headers = @Header(name = HttpHeaders.CONTENT_DISPOSITION,
                    description = "Attachment named dyadyastem_export_<MM-DD-YYYY>.xlsx",
                    schema = @Schema(type = "string")),
            content = @Content(mediaType = XLSX, schema = @Schema(type = "string", format = "binary")))
    @GetMapping(value = "/export", produces = XLSX)
    public ResponseEntity<byte[]> export(@AuthenticationPrincipal Jwt jwt) throws IOException {
        String filename = "dyadyastem_export_" + LocalDate.now(ZoneOffset.UTC).format(FILE_DATE) + ".xlsx";
        byte[] content = exports.export(TokenService.userId(jwt));
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(filename).build().toString())
                .cacheControl(CacheControl.noStore())
                .body(content);
    }
}
