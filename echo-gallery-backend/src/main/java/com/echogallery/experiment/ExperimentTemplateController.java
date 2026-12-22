package com.echogallery.experiment;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import com.echogallery.common.PageResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/experiment-templates")
@RequiredArgsConstructor
public class ExperimentTemplateController {
    private final ExperimentTemplateService service;
    @GetMapping public PageResponse<ExperimentTemplateResponse> list(@RequestParam(name = "archived", defaultValue = "false") boolean archived,
            @RequestParam(name = "experimentId", required = false) Long experimentId, @RequestParam(name = "keyword", defaultValue = "") String keyword,
            @RequestParam(name = "page", defaultValue = "0") int page, @RequestParam(name = "size", defaultValue = "20") int size) {
        return service.list(archived, experimentId, keyword, page, size);
    }
    @PostMapping public ResponseEntity<ExperimentTemplateResponse> create(@Valid @RequestBody ExperimentTemplateRequests.Save request) { return ResponseEntity.status(HttpStatus.CREATED).body(service.create(request)); }
    @GetMapping("/{id}") public ExperimentTemplateResponse get(@PathVariable("id") Long id) { return service.get(id); }
    @PutMapping("/{id}") public ExperimentTemplateResponse update(@PathVariable("id") Long id, @Valid @RequestBody ExperimentTemplateRequests.Save request) { return service.update(id, request); }
    @PutMapping("/{id}/archive") public ExperimentTemplateResponse archive(@PathVariable("id") Long id, @Valid @RequestBody ExperimentTemplateRequests.State request) { return service.state(id, request, true); }
    @PutMapping("/{id}/pin") public ExperimentTemplateResponse pin(@PathVariable("id") Long id, @Valid @RequestBody ExperimentTemplateRequests.State request) { return service.state(id, request, false); }
    @DeleteMapping("/{id}") public ResponseEntity<Void> delete(@PathVariable("id") Long id, @RequestParam(name = "expectedVersion") Long version) { service.delete(id, version); return ResponseEntity.noContent().build(); }
}
