package com.echogallery.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.SQLException;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import javax.sql.DataSource;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import com.echogallery.support.IntegrationTestBase;

class UserLockIntegrationTests extends IntegrationTestBase {
    @Autowired UserLockService userLocks;
    @Autowired UserRepository users;
    @Autowired TransactionTemplate transactions;
    @Autowired DataSource dataSource;
    @Autowired com.echogallery.card.CardRepository cards;
    @Autowired com.echogallery.card.CardService cardService;

    private final List<Long> owners = new ArrayList<>();

    @AfterEach
    void cleanup() {
        for (Long owner : owners) cards.deleteAll(cards.findAllByUserId(owner));
        cards.flush();
        users.deleteAllById(owners);
    }

    @Test
    void ownerLockRemainsUntilCallingTransactionCommits() {
        Long owner = createOwner();

        transactions.executeWithoutResult(status -> {
            assertThat(userLocks.lockOwner(owner).getId()).isEqualTo(owner);
            assertLockState(owner, true);
        });

        assertLockState(owner, false);
    }

    @Test
    void ownerLockIsReleasedWhenCallingTransactionRollsBack() {
        Long owner = createOwner();

        transactions.executeWithoutResult(status -> {
            userLocks.lockOwner(owner);
            assertLockState(owner, true);
            status.setRollbackOnly();
        });

        assertLockState(owner, false);
    }

    @Test
    void lockingOneOwnerDoesNotLockAnotherOwner() {
        Long owner = createOwner();
        Long anotherOwner = createOwner();

        transactions.executeWithoutResult(status -> {
            userLocks.lockOwner(owner);
            assertLockState(anotherOwner, false);
            assertLockState(owner, true);
        });
    }

    @Test
    void deletingCardKeepsOwnerLockUntilTheCallingTransactionCommits() {
        Long owner = createOwner();
        var user = users.findById(owner).orElseThrow();
        var card = cards.saveAndFlush(com.echogallery.card.Card.builder().user(user).type("note").title("刪除鎖測試").build());
        var principal = new com.echogallery.security.CustomUserDetails(user);
        var authentication = org.springframework.security.authentication.UsernamePasswordAuthenticationToken.authenticated(
                principal, null, principal.getAuthorities());
        org.springframework.security.core.context.SecurityContextHolder.getContext().setAuthentication(authentication);
        try {
            transactions.executeWithoutResult(status -> {
                cardService.deleteCardById(card.getId());
                assertLockState(owner, true);
            });
            assertThat(cards.existsById(card.getId())).isFalse();
            assertLockState(owner, false);
        } finally {
            org.springframework.security.core.context.SecurityContextHolder.clearContext();
        }
    }

    @Test
    void missingOwnerIsRejectedWithoutCreatingAnAccount() {
        assertThatThrownBy(() -> userLocks.lockOwner(Long.MAX_VALUE))
                .isInstanceOfSatisfying(ResponseStatusException.class, exception -> {
                    assertThat(exception.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
                    assertThat(exception.getReason()).isEqualTo("使用者不存在");
                });
        assertThat(users.existsById(Long.MAX_VALUE)).isFalse();
    }

    private Long createOwner() {
        String key = UUID.randomUUID().toString();
        var now = ZonedDateTime.now();
        var user = users.saveAndFlush(User.builder()
                .username("lock-" + key.substring(0, 8))
                .email(key + "@example.com")
                .passwordHash("test-only-placeholder")
                .createdAt(now)
                .updatedAt(now)
                .build());
        owners.add(user.getId());
        return user.getId();
    }

    private void assertLockState(Long owner, boolean locked) {
        // 使用獨立連線嘗試立即取得同一列的鎖，驗證實際資料庫鎖及交易邊界。
        try (var connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            try (var statement = connection.prepareStatement("SELECT id FROM users WHERE id = ? FOR UPDATE NOWAIT")) {
                statement.setLong(1, owner);
                statement.setQueryTimeout(5);
                if (locked) {
                    assertThatThrownBy(() -> statement.executeQuery())
                            .isInstanceOfSatisfying(SQLException.class,
                                    exception -> assertThat(exception.getSQLState()).isEqualTo("55P03"));
                } else {
                    try (var result = statement.executeQuery()) {
                        assertThat(result.next()).isTrue();
                        assertThat(result.getLong("id")).isEqualTo(owner);
                    }
                }
            } finally {
                connection.rollback();
            }
        } catch (SQLException exception) {
            throw new AssertionError("無法驗證使用者鎖", exception);
        }
    }
}
