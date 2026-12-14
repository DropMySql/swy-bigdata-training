package com.bigdata.training.controller;

import com.bigdata.training.common.Result;
import com.bigdata.training.dto.ImageConfigRequest;
import com.bigdata.training.dto.ImagePullRequest;
import com.bigdata.training.dto.HarborPullRequest;
import com.bigdata.training.system.HarborService;
import com.bigdata.training.vo.HarborPullResultVO;
import com.bigdata.training.image.ImageService;
import com.bigdata.training.log.OpLog;
import com.bigdata.training.vo.ImageDetailVO;
import com.bigdata.training.vo.ImageVO;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.validation.Valid;
import java.util.List;

@RestController
@RequestMapping("/api/images")
@PreAuthorize("hasAnyRole('ADMIN','TEACHER')")
public class ImageController {

    private final ImageService imageService;
    private final HarborService harborService;

    public ImageController(ImageService imageService, HarborService harborService) {
        this.imageService = imageService;
        this.harborService = harborService;
    }

    @GetMapping
    public Result<List<ImageVO>> list(@RequestParam(required = false) String keyword,
                                      @RequestParam(required = false) String purpose) {
        return Result.success(imageService.list(keyword, purpose));
    }

    @GetMapping("/presets")
    public Result<List<ImageVO>> presets(@RequestParam(required = false) String purpose) {
        return Result.success(imageService.presetImages(purpose));
    }

    @GetMapping("/{id}")
    public Result<ImageDetailVO> detail(@PathVariable Long id) {
        return Result.success(imageService.detail(id));
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    @OpLog(module = "镜像", action = "纳管本地镜像")
    public Result<ImageVO> register(@Valid @RequestBody ImageConfigRequest request) {
        return Result.success("镜像已纳管", imageService.register(request));
    }

    @PostMapping("/detect")
    @PreAuthorize("hasRole('ADMIN')")
    public Result<List<ImageVO>> detect() {
        return Result.success("镜像识别完成", imageService.detect());
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @OpLog(module = "镜像", action = "修改镜像配置")
    public Result<ImageVO> update(@PathVariable Long id, @Valid @RequestBody ImageConfigRequest request) {
        return Result.success("镜像配置已保存", imageService.update(id, request));
    }

    @PostMapping("/pull")
    @PreAuthorize("hasRole('ADMIN')")
    @OpLog(module = "镜像", action = "拉取镜像")
    public Result<Void> pull(@Valid @RequestBody ImagePullRequest request) {
        imageService.pull(request);
        return Result.success();
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @OpLog(module = "镜像", action = "删除镜像")
    public Result<Void> delete(@PathVariable Long id,
                               @RequestParam(defaultValue = "false") boolean force) {
        imageService.delete(id, force);
        return Result.success();
    }

    @PostMapping("/harbor/pull")
    @PreAuthorize("hasRole('ADMIN')")
    @OpLog(module = "镜像", action = "从 Harbor 拉取镜像")
    public Result<HarborPullResultVO> pullFromHarbor(@Valid @RequestBody HarborPullRequest request) {
        return Result.success(harborService.pull(request));
    }

    @DeleteMapping("/local")
    @PreAuthorize("hasRole('ADMIN')")
    @OpLog(module = "镜像", action = "删除本地镜像")
    public Result<Void> deleteLocal(@RequestParam String imageId,
                                    @RequestParam(defaultValue = "false") boolean force) {
        imageService.deleteLocal(imageId, force);
        return Result.success();
    }
}
