package com.echogallery.experiment;

import java.time.ZonedDateTime;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import com.echogallery.user.User;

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
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "nourishment_feelings")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class NourishmentFeeling {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(length = 1000)
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(name = "color_key", nullable = false, length = 20)
    private NourishmentFeelingColor colorKey;

    @Column(name = "display_order", nullable = false)
    private int displayOrder;

    @Column(name = "is_archived", nullable = false)
    private boolean archived;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private ZonedDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private ZonedDateTime updatedAt;

    public NourishmentFeeling(User user, String name, String description,
            NourishmentFeelingColor colorKey, int displayOrder) {
        this.user = user;
        this.name = name;
        this.description = description;
        this.colorKey = colorKey;
        this.displayOrder = displayOrder;
    }

    public void update(String name, String description, NourishmentFeelingColor colorKey) {
        this.name = name;
        this.description = description;
        this.colorKey = colorKey;
    }

    public void setArchived(boolean archived) {
        this.archived = archived;
    }

    public void setDisplayOrder(int displayOrder) {
        this.displayOrder = displayOrder;
    }
}
