package com.echogallery.thinking;

import java.time.ZonedDateTime;

import com.echogallery.user.User;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "thinking_domains", indexes = @Index(name = "idx_thinking_domain_owner", columnList = "user_id,id"))
@Getter
@Setter
public class ThinkingDomain {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;
    @Column(nullable = false, length = 255)
    private String name;
    @Column(nullable = false, columnDefinition = "TEXT")
    private String description = "";
    @Column(name = "desired_change", nullable = false, columnDefinition = "TEXT")
    private String desiredChange = "";
    @Column(name = "theme_color", nullable = false, length = 20)
    private String themeColor = "LEAF";
    @Column(name = "is_archived", nullable = false)
    private boolean archived;
    @Column(name = "display_order", nullable = false)
    private int displayOrder;
    @Version
    private long version;
    @Column(name = "created_at", nullable = false)
    private ZonedDateTime createdAt;
    @Column(name = "updated_at", nullable = false)
    private ZonedDateTime updatedAt;
}
