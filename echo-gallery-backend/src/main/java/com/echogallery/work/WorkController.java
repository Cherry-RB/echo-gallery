package com.echogallery.work;

import java.util.List;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import com.echogallery.common.PageResponse;
import com.echogallery.exception.ErrorResponse;
import com.echogallery.treasure.TreasureRequests;

@RestController @RequestMapping("/api/creative-works") @RequiredArgsConstructor
public class WorkController {
    private final WorkService service;
    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<ErrorResponse> error(ResponseStatusException e) { return ResponseEntity.status(e.getStatusCode()).body(new ErrorResponse(e.getReason(), e.getStatusCode().value())); }
    @GetMapping public PageResponse<WorkService.Summary> list(
            @RequestParam(name = "keyword", required = false) String keyword, @RequestParam(name = "domainId", required = false) Long domainId,
            @RequestParam(name = "unassigned", defaultValue = "false") boolean unassigned, @RequestParam(name = "stage", required = false) CreativeWork.Stage stage,
            @RequestParam(name = "published", required = false) Boolean published, @RequestParam(name = "archived", defaultValue = "false") String archived,
            @RequestParam(name = "page", defaultValue = "0") int page, @RequestParam(name = "size", defaultValue = "20") int size,
            @RequestParam(name = "domainIds", required = false) List<Long> domainIds,
            @RequestParam(name = "stages", required = false) List<CreativeWork.Stage> stages) {
        return service.list(keyword, domainIds != null ? domainIds : domainId == null ? List.of() : List.of(domainId), unassigned, stages != null ? stages : stage == null ? List.of() : List.of(stage), published, "all".equals(archived) ? null : Boolean.valueOf(archived), page, size);
    }
    @GetMapping("/domains") public List<WorkService.DomainOption> domains() { return service.domains(); }
    @GetMapping("/treasure/{id}") public List<WorkService.Summary> treasure(@PathVariable("id") Long id) { return service.fromTreasure(id); }
    @GetMapping("/treasure/{id}/candidates") public PageResponse<WorkService.Summary> treasureCandidates(
            @PathVariable("id") Long id, @RequestParam(name = "keyword", required = false) String keyword,
            @RequestParam(name = "page", defaultValue = "0") int page, @RequestParam(name = "size", defaultValue = "20") int size) {
        return service.treasureCandidates(id, keyword, page, size);
    }
    @PutMapping("/treasure/{id}/works") public List<WorkService.Summary> replaceTreasureWorks(
            @PathVariable("id") Long id, @Valid @RequestBody WorkRequests.TreasureWorks request) {
        return service.replaceTreasureWorks(id, request);
    }
    @GetMapping("/candidates") public PageResponse<WorkService.SourceView> candidates(@RequestParam("kind") String kind, @RequestParam(name = "keyword", required = false) String keyword, @RequestParam(name = "domainId", required = false) Long domainId, @RequestParam(name = "page", defaultValue = "0") int page, @RequestParam(name = "size", defaultValue = "20") int size) { return service.candidates(kind, keyword, domainId, page, size); }
    @GetMapping("/usages") public List<WorkService.Usage> usages(@RequestParam(name = "cardIds", defaultValue = "") List<Long> cardIds, @RequestParam(name = "issueIds", defaultValue = "") List<Long> issueIds) { return service.usages(cardIds, issueIds); }
    @PostMapping public WorkService.Detail create(@Valid @RequestBody WorkRequests.Info r) { return service.create(r); }
    @GetMapping("/{id}") public WorkService.Detail detail(@PathVariable("id") Long id) { return service.detail(id); }
    @PutMapping("/{id}") public WorkService.Detail update(@PathVariable("id") Long id, @Valid @RequestBody WorkRequests.Info r) { return service.update(id, r); }
    @PutMapping("/{id}/body") public WorkService.SavedBody body(@PathVariable("id") Long id, @Valid @RequestBody WorkRequests.Body r) { return service.saveBody(id, r); }
    @PutMapping("/{id}/sections/{section}") public WorkService.SavedBody section(@PathVariable("id") Long id, @PathVariable("section") CreativeWork.Section section, @Valid @RequestBody WorkRequests.Body r) { return service.saveSection(id, section, r); }
    @PutMapping("/{id}/next-step") public WorkService.Detail next(@PathVariable("id") Long id, @Valid @RequestBody WorkRequests.NextStep r) { return service.nextStep(id, r); }
    @PutMapping("/{id}/stage") public WorkService.Detail stage(@PathVariable("id") Long id, @Valid @RequestBody WorkRequests.Stage r) { return service.stage(id, r); }
    @PutMapping("/{id}/share") public WorkService.Detail share(@PathVariable("id") Long id, @Valid @RequestBody WorkRequests.Share r) { return service.share(id, r); }
    @PutMapping("/{id}/archive") public WorkService.Detail archive(@PathVariable("id") Long id) { return service.archive(id, true); }
    @PutMapping("/{id}/restore") public WorkService.Detail restore(@PathVariable("id") Long id) { return service.archive(id, false); }
    @DeleteMapping("/{id}") public ResponseEntity<Void> delete(@PathVariable("id") Long id) { service.delete(id); return ResponseEntity.noContent().build(); }
    @GetMapping("/{id}/sources") public WorkService.SourceCollection sources(@PathVariable("id") Long id) { return service.sources(id); }
    @PostMapping("/{id}/sources") public WorkService.SourceCollection add(@PathVariable("id") Long id, @Valid @RequestBody WorkRequests.Sources r) { return service.addSources(id, r); }
    @PutMapping("/{id}/sources/{sourceId}") public WorkService.SourceCollection material(@PathVariable("id") Long id, @PathVariable("sourceId") Long sourceId, @Valid @RequestBody WorkRequests.Material request) { return service.updateMaterial(id, sourceId, request); }
    @DeleteMapping("/{id}/sources/{sourceId}") public WorkService.SourceCollection remove(@PathVariable("id") Long id, @PathVariable("sourceId") Long sourceId, @RequestParam("expectedVersion") Long expectedVersion) { return service.removeSource(id, sourceId, expectedVersion); }
    @PutMapping("/{id}/treasure") public WorkService.Detail link(@PathVariable("id") Long id, @Valid @RequestBody WorkRequests.Link r) { return service.link(id, r.treasureId()); }
    @PostMapping("/{id}/treasure") public WorkService.Detail createTreasure(@PathVariable("id") Long id, @Valid @RequestBody TreasureRequests.Content r) { return service.createTreasure(id, r); }
    @DeleteMapping("/{id}/treasure") public WorkService.Detail unlink(@PathVariable("id") Long id) { return service.unlink(id); }
}
