package com.echogallery.experiment;

import java.time.ZonedDateTime;


import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** 探索紀錄自己的素材連結，不再讀取收藏資料。 */
@Entity
@Table(name = "experiment_record_references")
@Getter
@Setter
@NoArgsConstructor
public class ExperimentRecordReference {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "record_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private ExperimentRecord record;

    @Column(nullable = false, length = 2048)
    private String url;

    @Column(length = 255)
    private String label;

    @Column(length = 2000)
    private String note;

    @Column(name = "created_at", nullable = false)
    private ZonedDateTime createdAt;
}
