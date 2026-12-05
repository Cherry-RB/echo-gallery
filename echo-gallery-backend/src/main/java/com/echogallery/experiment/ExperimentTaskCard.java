package com.echogallery.experiment;

import java.time.ZonedDateTime;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;
import org.hibernate.annotations.UpdateTimestamp;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "experiment_task_cards")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ExperimentTaskCard {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "experiment_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private Experiment experiment;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "nourishment_feeling_id")
    private NourishmentFeeling nourishmentFeeling;

    @Column(nullable = false, length = 255)
    private String title;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(name = "feeling_direction", length = 10)
    private ExperimentFeelingDirection feelingDirection;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ExperimentTaskStatus status;

    @Column(name = "positive_count", nullable = false)
    private int positiveCount;

    @Column(name = "neutral_count", nullable = false)
    private int neutralCount;

    @Column(name = "negative_count", nullable = false)
    private int negativeCount;

    @Version
    @Column(nullable = false)
    private long version;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private ZonedDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private ZonedDateTime updatedAt;

    public ExperimentTaskCard(Experiment experiment, NourishmentFeeling nourishmentFeeling,
            String title, String description, ExperimentFeelingDirection feelingDirection) {
        this.experiment = experiment;
        this.nourishmentFeeling = nourishmentFeeling;
        this.title = title;
        this.description = description;
        this.feelingDirection = feelingDirection;
        this.status = ExperimentTaskStatus.ACTIVE;
    }

    public void update(NourishmentFeeling nourishmentFeeling, String title, String description,
            ExperimentFeelingDirection feelingDirection) {
        this.nourishmentFeeling = nourishmentFeeling;
        this.title = title;
        this.description = description;
        this.feelingDirection = feelingDirection;
    }

    public void changeStatus(ExperimentTaskStatus status) {
        this.status = status;
    }

    public void recordFeedback(ExperimentTaskOutcome outcome) {
        switch (outcome) {
            case POSITIVE -> positiveCount++;
            case NEUTRAL -> neutralCount++;
            case NEGATIVE -> negativeCount++;
        }
    }

    public boolean undoFeedback(ExperimentTaskOutcome outcome) {
        return switch (outcome) {
            case POSITIVE -> {
                if (positiveCount <= 0) yield false;
                positiveCount--;
                yield true;
            }
            case NEUTRAL -> {
                if (neutralCount <= 0) yield false;
                neutralCount--;
                yield true;
            }
            case NEGATIVE -> {
                if (negativeCount <= 0) yield false;
                negativeCount--;
                yield true;
            }
        };
    }

    public boolean replaceFeedback(ExperimentTaskOutcome previousOutcome, ExperimentTaskOutcome outcome) {
        if (previousOutcome == outcome) return true;
        if (!undoFeedback(previousOutcome)) return false;
        recordFeedback(outcome);
        return true;
    }
}
