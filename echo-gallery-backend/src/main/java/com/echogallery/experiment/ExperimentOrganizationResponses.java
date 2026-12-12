package com.echogallery.experiment;

import java.time.ZonedDateTime;

public final class ExperimentOrganizationResponses {
    private ExperimentOrganizationResponses() {}
    public record Topic(Long id, String name, String description, Integer pinnedSlot, int displayOrder, ZonedDateTime createdAt, Long recordCount) {
        static Topic from(ExperimentTopic topic) { return from(topic, null); }
        static Topic from(ExperimentTopic topic, Long count) { return new Topic(topic.getId(), topic.getName(), topic.getDescription(), topic.getPinnedSlot(), topic.getDisplayOrder(), topic.getCreatedAt(), count); }
    }
}
