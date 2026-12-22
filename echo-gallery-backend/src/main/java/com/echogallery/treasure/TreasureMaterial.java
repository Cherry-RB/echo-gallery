package com.echogallery.treasure;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

@Entity
@Table(name = "treasure_materials", indexes = @Index(name = "idx_treasure_materials_parent", columnList = "treasure_id,id"))
@Getter @Setter
public class TreasureMaterial {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "treasure_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE) private Treasure treasure;
    @Column(nullable = false, length = 2048) private String url;
    @Column(length = 255) private String label;
    @Column(length = 2000) private String note;
}
