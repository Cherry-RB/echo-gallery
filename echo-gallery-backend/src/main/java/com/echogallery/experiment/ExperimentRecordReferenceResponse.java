package com.echogallery.experiment;

import java.time.ZonedDateTime;

public record ExperimentRecordReferenceResponse(Long id, String url, String label, String note, ZonedDateTime createdAt) {
    static ExperimentRecordReferenceResponse from(ExperimentRecordReference reference) {
        return new ExperimentRecordReferenceResponse(reference.getId(), reference.getUrl(),
                reference.getLabel(), reference.getNote(), reference.getCreatedAt());
    }
}
