package com.echogallery.experiment;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/nourishment-feelings")
@RequiredArgsConstructor
public class NourishmentFeelingController {

    private final NourishmentFeelingService service;

    @GetMapping
    public ResponseEntity<List<NourishmentFeelingResponse>> list(
            @RequestParam(name = "archived", defaultValue = "false") String archived) {
        return ResponseEntity.ok(service.list(archived));
    }

    @PostMapping
    public ResponseEntity<NourishmentFeelingResponse> create(
            @Valid @RequestBody NourishmentFeelingRequests.Upsert request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.create(request));
    }

    @PutMapping("/{id}")
    public ResponseEntity<NourishmentFeelingResponse> update(
            @PathVariable("id") Long id,
            @Valid @RequestBody NourishmentFeelingRequests.Upsert request) {
        return ResponseEntity.ok(service.update(id, request));
    }

    @PutMapping("/order")
    public ResponseEntity<List<NourishmentFeelingResponse>> reorder(
            @Valid @RequestBody NourishmentFeelingRequests.Order request) {
        return ResponseEntity.ok(service.reorder(request));
    }

    @PutMapping("/{id}/archive")
    public ResponseEntity<NourishmentFeelingResponse> archive(@PathVariable("id") Long id) {
        return ResponseEntity.ok(service.setArchived(id, true));
    }

    @PutMapping("/{id}/restore")
    public ResponseEntity<NourishmentFeelingResponse> restore(@PathVariable("id") Long id) {
        return ResponseEntity.ok(service.setArchived(id, false));
    }
}
