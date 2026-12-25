package com.echogallery.thinking;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
public class RetiredExperimentController {
    @RequestMapping({
            "/api/experiments", "/api/experiments/**", "/api/gardens", "/api/gardens/**",
            "/api/experiment-tasks", "/api/experiment-tasks/**",
            "/api/experiment-templates", "/api/experiment-templates/**",
            "/api/nourishment-feelings", "/api/nourishment-feelings/**"
    })
    public void retired() {
        throw new ResponseStatusException(HttpStatus.GONE, "實驗場已改為思考場，請重新整理後使用議題卡");
    }
}
