package com.echogallery.thinking;

import java.util.List;

import com.echogallery.common.PageResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import tools.jackson.databind.JsonNode;

@RestController
@RequestMapping("/api/thinking")
@RequiredArgsConstructor
public class ThinkingController {
    private final ThinkingService service;

    @GetMapping("/domains")
    public List<ThinkingResponses.Domain> domains() { return service.domains(); }
    @PostMapping("/domains")
    public ThinkingResponses.Domain createDomain(@Valid @RequestBody ThinkingRequests.DomainSave request) { return service.createDomain(request); }
    @PatchMapping("/domains/{id}")
    public ThinkingResponses.Domain updateDomain(@PathVariable("id") Long id, @Valid @RequestBody ThinkingRequests.DomainSave request) { return service.updateDomain(id, request); }
    @DeleteMapping("/domains/{id}")
    public void deleteDomain(@PathVariable("id") Long id, @RequestParam("expectedVersion") long version) { service.deleteDomain(id, version); }
    @PutMapping("/domains/{id}/archive")
    public ThinkingResponses.Domain archiveDomain(@PathVariable("id") Long id, @Valid @RequestBody ThinkingRequests.DomainArchive request) { return service.archiveDomain(id, request); }
    @PutMapping("/domains/order")
    public List<ThinkingResponses.Domain> orderDomains(@Valid @RequestBody ThinkingRequests.DomainOrder request) { return service.orderDomains(request); }

    @GetMapping("/issues")
    public PageResponse<ThinkingResponses.Issue> list(
            @RequestParam(name = "keyword", defaultValue = "") String keyword,
            @RequestParam(name = "domainId", required = false) Long domainId,
            @RequestParam(name = "unclassified", defaultValue = "false") boolean unclassified,
            @RequestParam(name = "archivedDomains", defaultValue = "false") boolean archivedDomains,
            @RequestParam(name = "status", defaultValue = "ALL") String status,
            @RequestParam(name = "sort", defaultValue = "updated") String sort,
            @RequestParam(name = "page", defaultValue = "0") int page,
            @RequestParam(name = "size", defaultValue = "20") int size) {
        return service.list(keyword, domainId, unclassified, archivedDomains, status, sort, page, size);
    }
    @PostMapping("/issues")
    public ThinkingResponses.Issue create(@Valid @RequestBody ThinkingRequests.Create request) { return service.create(request); }
    @GetMapping("/issues/{id}")
    public ThinkingResponses.Issue get(@PathVariable("id") Long id) { return service.get(id); }
    @PatchMapping("/issues/{id}/info")
    public ThinkingResponses.Issue updateInfo(@PathVariable("id") Long id, @RequestBody JsonNode patch) { return service.updateInfo(id, patch); }
    @GetMapping("/issues/{id}/content")
    public ThinkingResponses.Content content(@PathVariable("id") Long id) { return service.content(id); }
    @PutMapping("/issues/{id}/content/history")
    public ThinkingResponses.Content history(@PathVariable("id") Long id, @Valid @RequestBody ThinkingRequests.Content request) { return service.updateContent(id, request, false); }
    @PutMapping("/issues/{id}/content/latest")
    public ThinkingResponses.Content latest(@PathVariable("id") Long id, @Valid @RequestBody ThinkingRequests.Content request) { return service.updateContent(id, request, true); }
    @PostMapping("/issues/{id}/records")
    public ThinkingResponses.Appended append(@PathVariable("id") Long id, @Valid @RequestBody ThinkingRequests.Append request) { return service.append(id, request); }
    @PutMapping("/issues/{id}/counter")
    public ThinkingResponses.Issue counter(@PathVariable("id") Long id, @Valid @RequestBody ThinkingRequests.Counter request) { return service.counter(id, request); }
    @DeleteMapping("/issues/{id}")
    public void delete(@PathVariable("id") Long id, @RequestParam("expectedRowVersion") long version) { service.delete(id, version); }
    @GetMapping("/issues/{id}/materials")
    public ThinkingResponses.Materials materials(@PathVariable("id") Long id) { return service.materials(id); }
    @PostMapping("/issues/{id}/materials")
    public ThinkingResponses.Materials addMaterial(@PathVariable("id") Long id, @Valid @RequestBody ThinkingRequests.MaterialSave request) { return service.saveMaterial(id, null, request); }
    @PutMapping("/issues/{id}/materials/{materialId}")
    public ThinkingResponses.Materials editMaterial(@PathVariable("id") Long id, @PathVariable("materialId") Long materialId, @Valid @RequestBody ThinkingRequests.MaterialSave request) { return service.saveMaterial(id, materialId, request); }
    @DeleteMapping("/issues/{id}/materials/{materialId}")
    public ThinkingResponses.Materials deleteMaterial(@PathVariable("id") Long id, @PathVariable("materialId") Long materialId, @RequestParam("expectedMaterialsVersion") long version) { return service.deleteMaterial(id, materialId, version); }
    @GetMapping("/issues/{id}/works")
    public List<ThinkingResponses.Work> works(@PathVariable("id") Long id) { return service.linkedWorks(id); }
}
