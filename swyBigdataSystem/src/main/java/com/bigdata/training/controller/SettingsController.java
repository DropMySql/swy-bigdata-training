package com.bigdata.training.controller;

import com.bigdata.training.common.Result;
import com.bigdata.training.dto.SettingsUpdateRequest;
import com.bigdata.training.log.OpLog;
import com.bigdata.training.monitor.HostMetrics;
import com.bigdata.training.system.HarborService;
import com.bigdata.training.system.SettingsService;
import com.bigdata.training.system.SysConfigService;
import com.bigdata.training.dto.HarborConfigRequest;
import com.bigdata.training.vo.HarborConfigVO;
import com.bigdata.training.vo.HarborTestResultVO;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.lang.management.ManagementFactory;
import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/settings")
@PreAuthorize("hasRole('ADMIN')")
public class SettingsController {

    private final SettingsService settingsService;
    private final SysConfigService configService;
    private final HostMetrics hostMetrics;
    private final HarborService harborService;

    public SettingsController(SettingsService settingsService, SysConfigService configService,
                              HostMetrics hostMetrics, HarborService harborService) {
        this.settingsService = settingsService;
        this.configService = configService;
        this.hostMetrics = hostMetrics;
        this.harborService = harborService;
    }

    @GetMapping
    public Result<Map<String, String>> all() {
        return Result.success(settingsService.all());
    }

    @PutMapping
    @OpLog(module = "设置", action = "修改系统设置")
    public Result<Map<String, String>> update(@RequestBody SettingsUpdateRequest request) {
        settingsService.update(request.getValues());
        return Result.success("系统设置已保存", settingsService.all());
    }


    @GetMapping("/harbor")
    public Result<HarborConfigVO> harbor() {
        return Result.success(harborService.config());
    }

    @PutMapping("/harbor")
    @OpLog(module = "设置", action = "修改 Harbor 配置")
    public Result<HarborConfigVO> saveHarbor(@RequestBody HarborConfigRequest request) {
        return Result.success("Harbor 配置已保存", harborService.save(request));
    }

    @PostMapping("/harbor/test")
    public Result<HarborTestResultVO> testHarbor() {
        return Result.success(harborService.testConnection());
    }

    @GetMapping("/system")
    public Result<Map<String, Object>> system() {
        Map<String, Object> result = new LinkedHashMap<String, Object>();
        result.put("javaVersion", System.getProperty("java.version"));
        result.put("javaVendor", System.getProperty("java.vendor"));
        result.put("osName", hostMetrics.osName());
        result.put("processors", Runtime.getRuntime().availableProcessors());
        result.put("jvmMaxMemoryMb", Runtime.getRuntime().maxMemory() / (1024 * 1024));
        result.put("startTime", ManagementFactory.getRuntimeMXBean().getStartTime());
        result.put("uptimeMs", ManagementFactory.getRuntimeMXBean().getUptime());
        result.put("platformName", configService.get("platform.name", "轻量化大数据实训管理系统"));
        return Result.success(result);
    }
}
