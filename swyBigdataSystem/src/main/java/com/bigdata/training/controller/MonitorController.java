package com.bigdata.training.controller;

import com.bigdata.training.common.Result;
import com.bigdata.training.docker.DockerService;
import com.bigdata.training.monitor.DashboardService;
import com.bigdata.training.vo.DashboardVO;
import com.bigdata.training.vo.DockerInfoVO;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class MonitorController {

    private final DashboardService dashboardService;
    private final DockerService dockerService;

    public MonitorController(DashboardService dashboardService, DockerService dockerService) {
        this.dashboardService = dashboardService;
        this.dockerService = dockerService;
    }

    @GetMapping("/dashboard")
    @PreAuthorize("hasAnyRole('ADMIN','TEACHER','STUDENT')")
    public Result<DashboardVO> dashboard() {
        return Result.success(dashboardService.dashboard());
    }

    @GetMapping("/monitor/docker")
    @PreAuthorize("hasAnyRole('ADMIN','TEACHER')")
    public Result<DockerInfoVO> docker() {
        return Result.success(dockerService.info());
    }
}
