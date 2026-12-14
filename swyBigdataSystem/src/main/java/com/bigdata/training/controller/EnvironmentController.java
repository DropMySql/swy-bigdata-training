package com.bigdata.training.controller;

import com.bigdata.training.common.Result;
import com.bigdata.training.dto.EnvironmentPresetRequest;
import com.bigdata.training.environment.EnvironmentService;
import com.bigdata.training.log.OpLog;
import com.bigdata.training.vo.ImageVO;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.validation.Valid;
import java.util.List;

@RestController
@RequestMapping("/api/environment")
public class EnvironmentController {

    private final EnvironmentService environmentService;

    public EnvironmentController(EnvironmentService environmentService) {
        this.environmentService = environmentService;
    }

    @GetMapping("/presets")
    @PreAuthorize("hasAnyRole('ADMIN','TEACHER')")
    public Result<List<ImageVO>> presets() {
        return Result.success(environmentService.presets());
    }

    @PutMapping("/presets/{imageId}")
    @PreAuthorize("hasRole('ADMIN')")
    @OpLog(module = "环境配置", action = "修改镜像环境预设")
    public Result<ImageVO> update(@PathVariable Long imageId,
                                  @Valid @RequestBody EnvironmentPresetRequest request) {
        return Result.success("环境预设已保存", environmentService.update(imageId, request));
    }
}
