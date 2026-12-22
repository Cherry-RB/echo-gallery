package com.echogallery.experiment;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.echogallery.common.PageResponse;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class ExperimentTaskController {

    private final ExperimentTaskService service;
    private final ExperimentRecordService recordService;

    @GetMapping("/experiment-tasks")
    public ResponseEntity<PageResponse<ExperimentTaskResponse>> listGlobal(
            @RequestParam(name = "experimentId", required = false) Long experimentId,
            @RequestParam(name = "feelingId", required = false) Long feelingId,
            @RequestParam(name = "status", defaultValue = "ACTIVE") String status,
            @RequestParam(name = "page", defaultValue = "0") int page,
            @RequestParam(name = "size", defaultValue = "20") int size) {
        return ResponseEntity.ok(service.listGlobal(experimentId, feelingId, status, page, size));
    }

    @GetMapping("/experiments/{experimentId}/tasks")
    public ResponseEntity<PageResponse<ExperimentTaskResponse>> listByExperiment(
            @PathVariable("experimentId") Long experimentId,
            @RequestParam(name = "feelingId", required = false) Long feelingId,
            @RequestParam(name = "status", defaultValue = "ACTIVE") String status,
            @RequestParam(name = "page", defaultValue = "0") int page,
            @RequestParam(name = "size", defaultValue = "20") int size) {
        return ResponseEntity.ok(service.listByExperiment(experimentId, feelingId, status, page, size));
    }

    @GetMapping("/experiment-tasks/{id}/records")
    public ResponseEntity<PageResponse<ExperimentRecordResponse>> listLinkedRecords(
            @PathVariable("id") Long id,
            @RequestParam(name = "page", defaultValue = "0") int page,
            @RequestParam(name = "size", defaultValue = "3") int size) {
        return ResponseEntity.ok(recordService.listByLinkedTask(id, page, size));
    }

    @PostMapping("/experiment-tasks")
    public ResponseEntity<ExperimentTaskResponse> create(
            @Valid @RequestBody ExperimentTaskRequests.Create request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.create(request));
    }

    @PutMapping("/experiment-tasks/{id}")
    public ResponseEntity<ExperimentTaskResponse> update(
            @PathVariable("id") Long id,
            @Valid @RequestBody ExperimentTaskRequests.Update request) {
        return ResponseEntity.ok(service.update(id, request));
    }

    @PutMapping("/experiment-tasks/{id}/status")
    public ResponseEntity<ExperimentTaskResponse> changeStatus(
            @PathVariable("id") Long id,
            @Valid @RequestBody ExperimentTaskRequests.Status request) {
        return ResponseEntity.ok(service.changeStatus(id, request));
    }

    @DeleteMapping("/experiment-tasks/{id}")
    public ResponseEntity<Void> delete(@PathVariable("id") Long id) {
        service.delete(id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/experiment-tasks/{id}/feedback")
    public ResponseEntity<ExperimentTaskResponse> feedback(
            @PathVariable("id") Long id,
            @Valid @RequestBody ExperimentTaskRequests.Feedback request) {
        return ResponseEntity.ok(service.feedback(id, request));
    }

    @PostMapping("/experiment-tasks/{id}/feedback/undo")
    public ResponseEntity<ExperimentTaskResponse> undoFeedback(
            @PathVariable("id") Long id,
            @Valid @RequestBody ExperimentTaskRequests.UndoFeedback request) {
        return ResponseEntity.ok(service.undoFeedback(id, request));
    }
}
