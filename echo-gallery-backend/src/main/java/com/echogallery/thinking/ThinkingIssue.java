package com.echogallery.thinking;

import java.time.ZonedDateTime;
import java.util.UUID;

import com.echogallery.user.User;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

@Entity
@Table(name = "thinking_issues", indexes = {
        @Index(name = "idx_thinking_issue_owner_status", columnList = "user_id,status,updated_at,id"),
        @Index(name = "idx_thinking_issue_owner_domain", columnList = "user_id,domain_id,updated_at,id")
}, uniqueConstraints = @UniqueConstraint(name = "uk_thinking_issue_create", columnNames = {"user_id", "create_request_id"}))
@Getter
@Setter
public class ThinkingIssue {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "domain_id")
    @OnDelete(action = OnDeleteAction.SET_NULL)
    private ThinkingDomain domain;
    @Column(nullable = false, length = 255)
    private String title;
    @Column(nullable = false, columnDefinition = "TEXT")
    private String description = "";
    @Column(name = "current_focus", nullable = false, columnDefinition = "TEXT")
    private String currentFocus = "";
    @Column(name = "next_step", nullable = false, columnDefinition = "TEXT")
    private String nextStep = "";
    @Column(name = "history_text", nullable = false, columnDefinition = "TEXT")
    private String historyText = "";
    @Column(name = "latest_text", columnDefinition = "TEXT")
    private String latestText;
    @Column(name = "latest_created_at")
    private ZonedDateTime latestCreatedAt;
    @Column(name = "latest_edited_at")
    private ZonedDateTime latestEditedAt;
    @Column(nullable = false, columnDefinition = "TEXT")
    private String conclusion = "";
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ThinkingStatus status = ThinkingStatus.INCUBATING;
    @Column(name = "record_count", nullable = false)
    private long recordCount;
    @Column(name = "info_version", nullable = false)
    private long infoVersion;
    @Column(name = "content_version", nullable = false)
    private long contentVersion;
    @Column(name = "counter_version", nullable = false)
    private long counterVersion;
    @Column(name = "materials_version", nullable = false)
    private long materialsVersion;
    @Version
    @Column(name = "row_version", nullable = false)
    private long rowVersion;
    @Column(name = "create_request_id")
    private UUID createRequestId;
    @Column(name = "create_fingerprint", length = 64)
    private String createFingerprint;
    @Column(name = "created_at", nullable = false)
    private ZonedDateTime createdAt;
    @Column(name = "updated_at", nullable = false)
    private ZonedDateTime updatedAt;
}
