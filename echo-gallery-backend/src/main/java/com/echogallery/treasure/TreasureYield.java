package com.echogallery.treasure;

import java.time.LocalDate;
import java.time.ZonedDateTime;
import jakarta.persistence.*;
import lombok.*;

@Entity
@org.hibernate.annotations.Check(name = "ck_yield_optional_material", constraints = "material_url IS NOT NULL OR (material_label IS NULL AND material_note IS NULL)")
@Table(name = "treasure_yields", indexes = @Index(name = "idx_treasure_yields_date", columnList = "treasure_id,occurred_on"))
@Getter @Setter @NoArgsConstructor
public class TreasureYield {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "treasure_id", nullable = false)
    private Treasure treasure;
    @Column(nullable = false, length = 255)
    private String title;
    @Column(columnDefinition = "TEXT")
    private String description;
    @Column(name = "occurred_on", nullable = false)
    private LocalDate occurredOn;
    @Column(name = "material_url", length = 2048)
    private String materialUrl;
    @Column(name = "material_label", length = 255)
    private String materialLabel;
    @Column(name = "material_note", length = 2000)
    private String materialNote;
    @Version @Column(nullable = false)
    private long version;
    @Column(name = "created_at", nullable = false, updatable = false)
    private ZonedDateTime createdAt;
    @Column(name = "updated_at", nullable = false)
    private ZonedDateTime updatedAt;
}
