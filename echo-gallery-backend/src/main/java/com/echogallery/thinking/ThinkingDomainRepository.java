package com.echogallery.thinking;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ThinkingDomainRepository extends JpaRepository<ThinkingDomain, Long> {
    Optional<ThinkingDomain> findByIdAndUserId(Long id, Long userId);
    List<ThinkingDomain> findByUserIdOrderByNameAscIdAsc(Long userId);
    List<ThinkingDomain> findByUserIdOrderByDisplayOrderAscIdAsc(Long userId);
}
