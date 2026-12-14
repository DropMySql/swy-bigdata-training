package com.bigdata.training.controller;

import com.bigdata.training.common.AppProperties;
import com.bigdata.training.common.Result;
import com.bigdata.training.docker.DockerService;
import com.bigdata.training.monitor.HostMetrics;
import com.bigdata.training.system.SettingsService;
import com.bigdata.training.vo.DashboardVO;
import com.bigdata.training.vo.PublicInfoVO;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class PublicController {

    private final JdbcTemplate jdbcTemplate;
    private final DockerService dockerService;
    private final SettingsService settingsService;
    private final AppProperties properties;
    private final HostMetrics hostMetrics;

    public PublicController(JdbcTemplate jdbcTemplate, DockerService dockerService,
                            SettingsService settingsService, AppProperties properties,
                            HostMetrics hostMetrics) {
        this.jdbcTemplate = jdbcTemplate;
        this.dockerService = dockerService;
        this.settingsService = settingsService;
        this.properties = properties;
        this.hostMetrics = hostMetrics;
    }

    @GetMapping("/health")
    public Result<Map<String, Object>> health() {
        Map<String, Object> result = new LinkedHashMap<String, Object>();
        boolean db = false;
        try {
            Integer one = jdbcTemplate.queryForObject("SELECT 1", Integer.class);
            db = one != null && one == 1;
        } catch (Exception ignored) {
            db = false;
        }
        boolean docker = dockerService.ping();
        result.put("status", db && docker ? "UP" : "DEGRADED");
        result.put("database", db);
        result.put("docker", docker);
        result.put("time", LocalDateTime.now().toString());
        return Result.success(result);
    }

    @GetMapping("/public/info")
    public Result<PublicInfoVO> info() {
        PublicInfoVO vo = new PublicInfoVO();
        vo.setPlatformName(settingsService.platformName());
        vo.setVersion(properties.getPlatform().getVersion());
        vo.setDockerConnected(dockerService.ping());
        return Result.success(vo);
    }
}
