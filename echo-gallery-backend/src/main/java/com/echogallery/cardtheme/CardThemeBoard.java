package com.echogallery.cardtheme;

import java.time.ZonedDateTime;
import java.util.LinkedHashSet;
import java.util.Set;

import org.hibernate.annotations.BatchSize;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import com.echogallery.tag.Tag;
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
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "card_theme_boards", uniqueConstraints = {
        @UniqueConstraint(name = "uk_card_theme_board_user_name", columnNames = { "user_id", "name" })
})
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class CardThemeBoard {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(nullable = false, length = 100)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(name = "tag_mode", nullable = false, length = 10)
    private CardThemeBoardTagMode tagMode;

    @Column(name = "is_default", nullable = false)
    private boolean defaultTheme;

    @Column(name = "display_order", nullable = false)
    private int displayOrder;

    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(name = "card_theme_board_tags", joinColumns = @JoinColumn(name = "theme_board_id"), inverseJoinColumns = @JoinColumn(name = "tag_id"))
    @BatchSize(size = 50)
    private Set<Tag> tags = new LinkedHashSet<>();

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private ZonedDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private ZonedDateTime updatedAt;

    public CardThemeBoard(User user, String name, CardThemeBoardTagMode tagMode, int displayOrder, Set<Tag> tags) {
        this.user = user;
        this.name = name;
        this.tagMode = tagMode;
        this.displayOrder = displayOrder;
        replaceTags(tags);
    }

    public void update(String name, CardThemeBoardTagMode tagMode, Set<Tag> tags) {
        this.name = name;
        this.tagMode = tagMode;
        replaceTags(tags);
    }

    public void replaceTags(Set<Tag> nextTags) {
        this.tags.clear();
        this.tags.addAll(nextTags);
    }

    public void removeTag(Long tagId) {
        this.tags.removeIf(tag -> tag.getId().equals(tagId));
    }
}
