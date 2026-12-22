package com.echogallery.card;

import java.time.*;
import java.util.*;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.echogallery.util.SecurityUtil;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class CardReturnOverviewService {
    private final CardRepository cardRepository;
    private final Clock clock;

    @Transactional(readOnly = true)
    public CardReturnOverviewResponse getCardReturnOverview() {
        Long userId = SecurityUtil.getCurrentUserId();
        ZonedDateTime startOfToday = ZonedDateTime.now(clock).toLocalDate().atStartOfDay(clock.getZone());
        ZonedDateTime startOfTomorrow = startOfToday.plusDays(1);
        CardReturnOverviewResponse.CardStateResponse state = new CardReturnOverviewResponse.CardStateResponse(
                safeInt(cardRepository.countTodayReturnPoolByUserId(userId, startOfToday, startOfTomorrow)),
                safeInt(cardRepository.countRecurringByUserId(userId)),
                safeInt(cardRepository.countPausedByUserId(userId)),
                safeInt(cardRepository.countByUserIdAndIsArchivedTrue(userId)),
                safeInt(cardRepository.countNeedsProcessingByUserId(userId)),
                safeInt(cardRepository.countNeverReviewedActiveByUserId(userId)),
                safeInt(cardRepository.countScheduleIssueByUserId(userId)));

        List<CardReturnOverviewResponse.CadenceBandResponse> cadenceBands = List.of(
                cadenceBand("1-7", userId, 1, 7),
                cadenceBand("8-14", userId, 8, 14),
                cadenceBand("15-30", userId, 15, 30),
                cadenceBand("31-60", userId, 31, 60),
                cadenceBand("61-90", userId, 61, 90),
                cadenceBand("91-180", userId, 91, 180),
                cadenceBand("181+", userId, 181, 365));

        ZonedDateTime forecastEndAt = startOfToday.plusDays(7);
        Map<LocalDate, Integer> forecastCounts = cardRepository.findForecastCardsByUserId(
                        userId, startOfToday, forecastEndAt)
                .stream()
                .collect(Collectors.groupingBy(card -> card.getNextShowAt().toLocalDate(),
                        LinkedHashMap::new, Collectors.summingInt(card -> 1)));
        List<CardReturnOverviewResponse.ForecastDayResponse> forecastDays = new ArrayList<>();
        for (int offset = 0; offset < 7; offset++) {
            LocalDate date = startOfToday.toLocalDate().plusDays(offset);
            forecastDays.add(new CardReturnOverviewResponse.ForecastDayResponse(
                    date, forecastCounts.getOrDefault(date, 0)));
        }

        return new CardReturnOverviewResponse(
                state,
                cadenceBands,
                List.copyOf(forecastDays),
                List.of(
                        snoozeBand("3-5", userId, 3, 5),
                        snoozeBand("6-10", userId, 6, 10),
                        snoozeBand("11+", userId, 11, Integer.MAX_VALUE)));
    }

    private CardReturnOverviewResponse.CadenceBandResponse cadenceBand(String key, Long userId, int min, int max) {
        return new CardReturnOverviewResponse.CadenceBandResponse(
                key, safeInt(cardRepository.countRecurringByUserIdAndIntervalDaysBetween(userId, min, max)));
    }

    private CardReturnOverviewResponse.SnoozeBandResponse snoozeBand(String key, Long userId, int min, int max) {
        return new CardReturnOverviewResponse.SnoozeBandResponse(
                key, safeInt(cardRepository.countActiveByUserIdAndSnoozeCountBetween(userId, min, max)));
    }

    private int safeInt(long value) { return Math.toIntExact(value); }
}
