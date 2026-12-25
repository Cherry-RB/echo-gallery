package com.echogallery.work;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;
import com.echogallery.thinking.ThinkingIssue;

@Entity @Table(name = "creative_work_sources", uniqueConstraints = {
        @UniqueConstraint(columnNames = {"work_id", "issue_id"})})
@Getter @Setter
@org.hibernate.annotations.Check(constraints = "(kind = 'LINK' AND issue_id IS NULL AND url IS NOT NULL) OR (kind = 'ISSUE' AND issue_id IS NOT NULL AND url IS NULL AND label IS NULL AND note IS NULL)")
public class WorkSource {
    public enum Kind { LINK, ISSUE }
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "work_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE) private CreativeWork work;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 16) private Kind kind;
    @Column(length = 2048) private String url;
    @Column(length = 255) private String label;
    @Column(length = 2000) private String note;
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "issue_id")
    @OnDelete(action = OnDeleteAction.RESTRICT) private ThinkingIssue issue;
}
