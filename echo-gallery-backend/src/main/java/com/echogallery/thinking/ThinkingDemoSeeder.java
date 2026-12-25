package com.echogallery.thinking;

import java.time.Clock;
import java.time.ZonedDateTime;

import com.echogallery.user.User;
import com.echogallery.work.CreativeWork;
import com.echogallery.work.WorkSource;
import com.echogallery.work.WorkSourceRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ThinkingDemoSeeder {
    private final ThinkingDomainRepository domains;
    private final ThinkingIssueRepository issues;
    private final ThinkingMaterialRepository materials;
    private final WorkSourceRepository sources;
    private final Clock clock;

    @Transactional
    public void seed(User owner, CreativeWork work) {
        var now = ZonedDateTime.now(clock);
        var domain = new ThinkingDomain();
        domain.setUser(owner); domain.setName("生活與寫作");
        domain.setDescription("虛構展示領域，可自由整理。");
        domain.setDesiredChange("讓零碎想法慢慢形成自己的表達。");
        domain.setCreatedAt(now); domain.setUpdatedAt(now);
        domains.save(domain);
        var issue = new ThinkingIssue();
        issue.setUser(owner); issue.setDomain(domain); issue.setTitle("如何把靈感寫成完整文章？");
        issue.setCurrentFocus("自由寫作留下了片段，想試試圍繞一個問題來寫。");
        issue.setNextStep("選一個問題，先寫一段有開頭與結尾的文字。");
        issue.setHistoryText("【展示紀錄】\n今天發現，先問一個問題比較容易開始。");
        issue.setLatestText("下次想把散步時的觀察寫成一小段故事。");
        issue.setLatestCreatedAt(now); issue.setRecordCount(2);
        issue.setStatus(ThinkingStatus.THINKING);
        issue.setCreatedAt(now); issue.setUpdatedAt(now);
        issues.save(issue);
        var material = new ThinkingMaterial();
        material.setIssue(issue); material.setUrl("https://example.com");
        material.setLabel("示例素材連結"); material.setNote("虛構示範，可更換為自己的資料。");
        material.setCreatedAt(now); material.setUpdatedAt(now);
        materials.save(material);
        var empty = new ThinkingIssue();
        empty.setUser(owner); empty.setTitle("最近有哪些想慢慢想清楚的事？");
        empty.setCreatedAt(now); empty.setUpdatedAt(now);
        issues.save(empty);
        var source = new WorkSource();
        source.setWork(work); source.setKind(WorkSource.Kind.ISSUE); source.setIssue(issue);
        sources.save(source);
        work.setSourcesVersion(work.getSourcesVersion() + 1);
    }
}
