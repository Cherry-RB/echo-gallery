package com.echogallery.cardtheme;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/card-theme-boards")
@RequiredArgsConstructor
public class CardThemeBoardController {

    private final CardThemeBoardService service;

    @GetMapping
    public ResponseEntity<List<CardThemeBoardResponse>> list() {
        return ResponseEntity.ok(service.list());
    }

    @PostMapping
    public ResponseEntity<CardThemeBoardResponse> create(@Valid @RequestBody CardThemeBoardRequests.Upsert request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.create(request));
    }

    @PutMapping("/{id}")
    public ResponseEntity<CardThemeBoardResponse> update(
            @PathVariable("id") Long id,
            @Valid @RequestBody CardThemeBoardRequests.Upsert request) {
        return ResponseEntity.ok(service.update(id, request));
    }

    @PutMapping("/order")
    public ResponseEntity<List<CardThemeBoardResponse>> reorder(
            @Valid @RequestBody CardThemeBoardRequests.Order request) {
        return ResponseEntity.ok(service.reorder(request));
    }

    @PutMapping("/{id}/default")
    public ResponseEntity<CardThemeBoardResponse> setDefault(@PathVariable("id") Long id) {
        return ResponseEntity.ok(service.setDefault(id));
    }

    @DeleteMapping("/default")
    public ResponseEntity<Void> clearDefault() {
        service.clearDefault();
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable("id") Long id) {
        service.delete(id);
        return ResponseEntity.noContent().build();
    }
}
