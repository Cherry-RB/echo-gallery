package com.echogallery.work;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import lombok.RequiredArgsConstructor;

@Service @RequiredArgsConstructor
public class WorkLifecycle {
    private final CreativeWorkRepository works;
    private final WorkSourceRepository sources;

    @Transactional
    public void clearOwner(Long owner) {
        // 同一交易可能已載入來源；逐筆刪除同步持久化上下文，避免後續清理議題時留下舊引用。
        sources.deleteAll(sources.findByWorkUserId(owner));
        sources.flush();
        works.deleteAll(works.findByUserId(owner));
        works.flush();
    }
}
