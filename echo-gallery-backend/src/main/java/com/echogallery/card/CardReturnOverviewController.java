package com.echogallery.card;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import lombok.RequiredArgsConstructor;

@RestController
@RequiredArgsConstructor
public class CardReturnOverviewController {
    private final CardReturnOverviewService service;

    @GetMapping("/api/overview/card-return")
    public CardReturnOverviewResponse get() { return service.getCardReturnOverview(); }
}
