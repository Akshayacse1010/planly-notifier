package com.planly.notifier.api.controller;

import com.planly.notifier.application.dto.DailyPlanResponse;
import com.planly.notifier.application.dto.ScheduleImportResponse;
import com.planly.notifier.application.dto.ScheduleOverviewResponse;
import com.planly.notifier.application.dto.SchedulePreviewResponse;
import com.planly.notifier.application.service.ScheduleImportService;
import com.planly.notifier.application.service.ScheduleQueryService;
import com.planly.notifier.domain.enums.ScheduleSourceType;
import com.planly.notifier.domain.exception.ResourceNotFoundException;
import com.planly.notifier.domain.exception.ScheduleValidationException;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@ConditionalOnWebApplication
@RequestMapping("/api/v1/schedules")
@Tag(name = "Schedules", description = "Import, preview, and inspect Planly DSA schedules")
public class ScheduleController {

    private final ScheduleImportService importService;
    private final ScheduleQueryService queryService;

    public ScheduleController(ScheduleImportService importService,
                              ScheduleQueryService queryService) {
        this.importService = importService;
        this.queryService = queryService;
    }

    @PostMapping(value = "/preview", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Preview a Planly JSON schedule without modifying the database")
    public SchedulePreviewResponse previewJson(
            @RequestParam(defaultValue = "PLANLY") ScheduleSourceType source,
            @RequestBody String rawJson) {
        return importService.preview(source, rawJson);
    }

    @PostMapping(value = "/preview-file", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Preview a Planly schedule uploaded as a JSON file")
    public SchedulePreviewResponse previewFile(
            @RequestParam(defaultValue = "PLANLY") ScheduleSourceType source,
            @RequestPart("file") MultipartFile file) {
        return importService.preview(source, readFile(file));
    }

    @PostMapping(value = "/import", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Validate and transactionally import a Planly JSON schedule (idempotent)")
    public ResponseEntity<ScheduleImportResponse> importJson(
            @RequestParam(defaultValue = "PLANLY") ScheduleSourceType source,
            @RequestBody String rawJson) {
        return ResponseEntity.status(HttpStatus.OK).body(importService.importSchedule(source, rawJson));
    }

    @PostMapping(value = "/import-file", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Import a Planly schedule from an uploaded JSON file (idempotent)")
    public ResponseEntity<ScheduleImportResponse> importFile(
            @RequestParam(defaultValue = "PLANLY") ScheduleSourceType source,
            @RequestPart("file") MultipartFile file) {
        return ResponseEntity.status(HttpStatus.OK).body(importService.importSchedule(source, readFile(file)));
    }

    @GetMapping
    @Operation(summary = "Retrieve overall schedule summary and sprint breakdown")
    public ScheduleOverviewResponse getOverview(@RequestParam(required = false) String slug) {
        return queryService.getOverview(slug);
    }

    @GetMapping("/daily")
    @Operation(summary = "Retrieve tasks scheduled for a specific date (defaults to today in Asia/Kolkata)")
    public DailyPlanResponse getDailyPlan(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return queryService.findDailyPlan(date)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "No schedule day found for date: " + (date != null ? date : "today (Asia/Kolkata)")));
    }

    private String readFile(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new ScheduleValidationException("Uploaded file must not be empty");
        }
        try {
            return new String(file.getBytes(), StandardCharsets.UTF_8);
        } catch (IOException ex) {
            throw new ScheduleValidationException("Failed to read uploaded file", ex);
        }
    }
}
