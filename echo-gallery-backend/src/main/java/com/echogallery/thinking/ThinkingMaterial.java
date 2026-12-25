package com.echogallery.thinking;

import java.time.ZonedDateTime;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

@Entity
@Table(name = "thinking_materials", indexes = @Index(name = "idx_thinking_material_issue", columnList = "issue_id,id"))
@Getter
@Setter
public class ThinkingMaterial {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "issue_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private ThinkingIssue issue;
    @Column(nullable = false, length = 2048)
    private String url;
    @Column(length = 255)
    private String label;
    @Column(length = 2000)
    private String note;
    @Column(name = "created_at", nullable = false)
    private ZonedDateTime createdAt;
    @Column(name = "updated_at", nullable = false)
    private ZonedDateTime updatedAt;
}
