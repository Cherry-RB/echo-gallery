package com.echogallery.common;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
public class RetiredFeaturesController {
    @RequestMapping({
            "/api/goals", "/api/goals/**",
            "/api/goal-board", "/api/goal-board/**",
            "/api/goal-associations", "/api/goal-associations/**",
            "/api/goal-reminders", "/api/goal-reminders/**",
            "/api/issues", "/api/issues/**", "/api/issue-updates/recent",
            "/api/cards/{cardId}/issues", "/api/cards/{cardId}/issues/**",
            "/api/cards/{cardId}/experiment-record-references",
            "/api/experiments/{experimentId}/records/from-card"
    })
    public void retired() {
        throw new ResponseStatusException(HttpStatus.GONE, "目標與議事廳功能已退場，請使用收藏回流或探索創作");
    }

    @RequestMapping(value = {
            "/api/experiments/{experimentId}/records/{recordId}/references",
            "/api/experiments/{experimentId}/records/{recordId}/references/{referenceId}"
    }, method = {RequestMethod.POST, RequestMethod.DELETE})
    public void retiredReferenceWrites() {
        throw new ResponseStatusException(HttpStatus.GONE, "請從探索紀錄編輯並儲存素材連結");
    }
}
