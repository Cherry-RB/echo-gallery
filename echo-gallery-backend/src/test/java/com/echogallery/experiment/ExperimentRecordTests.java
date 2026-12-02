package com.echogallery.experiment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.util.UUID;

import org.junit.jupiter.api.Test;

class ExperimentRecordTests {
    @Test
    void editingOneRecordDoesNotChangeAnotherRecordsContentOrRequestIdentity() {
        var experiment = Experiment.builder().title("測試實驗").build();
        var date = LocalDate.of(2026, 1, 2);
        var firstId = UUID.randomUUID();
        var original = new ExperimentRecordDraft(new ExperimentRecordText(null, "原始內容"),
                date, false, true, null);
        var first = new ExperimentRecord(experiment, firstId, "a".repeat(64), original);
        var second = new ExperimentRecord(experiment, UUID.randomUUID(), "b".repeat(64), original);

        first.apply(new ExperimentRecordDraft(new ExperimentRecordText(null, "更新內容"),
                date, true, true, ExperimentRecordDraft.Highlight.GAIN));

        assertEquals("更新內容", first.getContent());
        assertEquals("原始內容", second.getContent());
        assertEquals(firstId, first.getCreateRequestId());
        assertEquals("a".repeat(64), first.getCreatePayloadHash());
        assertTrue(first.isUnderstandingNode());
        assertTrue(first.isMethodCandidate());
        assertFalse(second.isUnderstandingNode());
        assertEquals(date, first.getRecordedOn());
    }
}
