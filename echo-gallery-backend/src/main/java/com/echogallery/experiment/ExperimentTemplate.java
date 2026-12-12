package com.echogallery.experiment;

import java.time.ZonedDateTime;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;
import org.hibernate.annotations.UpdateTimestamp;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "experiment_templates")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ExperimentTemplate {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "experiment_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private Experiment experiment;
    @Column(nullable = false, length = 2000) private String method;
    @Column(name = "preset_json", nullable = false, columnDefinition = "TEXT") private String presetJson;
    @Column(nullable = false) private boolean archived;
    @Column(nullable = false) private boolean pinned;
    @Version @Column(nullable = false) private long version;
    @CreationTimestamp @Column(name = "created_at", nullable = false, updatable = false) private ZonedDateTime createdAt;
    @UpdateTimestamp @Column(name = "updated_at", nullable = false) private ZonedDateTime updatedAt;

    public ExperimentTemplate(Experiment experiment, String method, String presetJson) {
        this.experiment = experiment;
        update(method, presetJson);
    }
    public void update(String method, String presetJson) { this.method = method; this.presetJson = presetJson; }
    public void setArchived(boolean archived) { this.archived = archived; }
    public void setPinned(boolean pinned) { this.pinned = pinned; }
}
