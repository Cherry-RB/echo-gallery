package com.echogallery.experiment;

public record ExperimentTemplateResponse(Long id, Long experimentId, String experimentTitle, boolean experimentArchived,
        String method, ExperimentTemplateRequests.Preset preset, boolean archived, boolean pinned,
        long version, long recordCount, java.time.ZonedDateTime updatedAt) {}
