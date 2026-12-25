package com.echogallery.thinking;

import java.time.ZonedDateTime;
import java.util.UUID;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

@Entity
@Table(name = "thinking_issue_append_requests",
        uniqueConstraints = @UniqueConstraint(name = "uk_thinking_append_request", columnNames = {"issue_id", "request_id"}))
@Getter
@Setter
public class ThinkingAppendRequest {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "issue_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private ThinkingIssue issue;
    @Column(name = "request_id", nullable = false)
    private UUID requestId;
    @Column(name = "payload_fingerprint", nullable = false, length = 64)
    private String payloadFingerprint;
    @Column(name = "applied_content_version", nullable = false)
    private long appliedContentVersion;
    @Column(name = "created_at", nullable = false)
    private ZonedDateTime createdAt;
}
