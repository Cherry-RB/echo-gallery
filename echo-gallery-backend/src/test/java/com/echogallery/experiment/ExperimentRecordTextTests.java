package com.echogallery.experiment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class ExperimentRecordTextTests {

    @Test
    void acceptsEitherTitleOrContentAndPreservesOriginalText() {
        assertEquals("  標題\n", new ExperimentRecordText("  標題\n", null).title());
        assertEquals("內容\n保留換行", new ExperimentRecordText(null, "內容\n保留換行").content());
    }

    @Test
    void rejectsMissingOrUnicodeWhitespaceOnlyText() {
        assertThrows(IllegalArgumentException.class, () -> new ExperimentRecordText(null, null));
        assertThrows(IllegalArgumentException.class, () -> new ExperimentRecordText("\n\t", "\u3000\u00a0"));
    }

    @Test
    void countsUnicodeCodePointsWithoutSilentlyTruncating() {
        String title = "標".repeat(ExperimentRecordText.TITLE_LIMIT);
        assertEquals(title, new ExperimentRecordText(title, null).title());
        assertThrows(IllegalArgumentException.class, () -> new ExperimentRecordText(title + "題", null));
        assertThrows(IllegalArgumentException.class,
                () -> new ExperimentRecordText(null, "內".repeat(ExperimentRecordText.CONTENT_LIMIT + 1)));
    }
}
