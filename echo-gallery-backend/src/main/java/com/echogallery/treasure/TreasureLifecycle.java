package com.echogallery.treasure;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.echogallery.user.UserLockService;
import lombok.RequiredArgsConstructor;

@Service @RequiredArgsConstructor
public class TreasureLifecycle {
    private final UserLockService userLocks;
    private final TreasureRepository treasures;
    private final TreasureTrialRepository trials;
    private final TreasureTrialAttemptRepository attempts;
    private final TreasureYieldRepository yields;
    private final TreasureRelationRepository relations;
    private final TreasureMaterialRepository materials;
    private final com.echogallery.work.WorkLifecycle workLifecycle;

    @Transactional
    public void detachExperiment(Long userId, Long experimentId) {
        userLocks.lockOwner(userId);
        treasures.detachExperiment(experimentId);
    }

    @Transactional
    public void clearOwner(Long userId) {
        userLocks.lockOwner(userId);
        workLifecycle.clearOwner(userId);
        relations.deleteOwner(userId);
        materials.deleteOwner(userId);
        attempts.deleteOwner(userId);
        trials.deleteOwner(userId);
        yields.deleteOwner(userId);
        treasures.deleteOwner(userId);
    }
}
