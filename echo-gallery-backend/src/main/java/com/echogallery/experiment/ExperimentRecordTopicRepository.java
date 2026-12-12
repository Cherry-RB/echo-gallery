package com.echogallery.experiment;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ExperimentRecordTopicRepository extends JpaRepository<ExperimentRecordTopic, Long> {
    interface TopicCount { Long getTopicId(); long getRecordCount(); }
    @Query("select link.topic.id as topicId, count(link) as recordCount from ExperimentRecordTopic link where link.experiment.id = :experimentId group by link.topic.id")
    List<TopicCount> countByExperiment(@Param("experimentId") Long experimentId);
    List<ExperimentRecordTopic> findByRecordId(Long recordId);
    List<ExperimentRecordTopic> findByRecordIdIn(List<Long> recordIds);
    void deleteByRecordId(Long recordId);
    void deleteByTopicId(Long topicId);
}
