package com.echogallery.experiment;

import java.time.ZonedDateTime;

public final class ExperimentOrganizationResponses {
    private ExperimentOrganizationResponses() {}
    public record Topic(Long id, String name, Integer pinnedSlot, int displayOrder, ZonedDateTime createdAt) {
        static Topic from(ExperimentTopic topic) { return new Topic(topic.getId(), topic.getName(), topic.getPinnedSlot(), topic.getDisplayOrder(), topic.getCreatedAt()); }
    }
}
