package com.bigdata.training.controller;

import com.bigdata.training.common.PageResult;
import com.bigdata.training.common.Result;
import com.bigdata.training.container.ContainerService;
import com.bigdata.training.log.OpLog;
import com.bigdata.training.vo.ContainerDetailVO;
import com.bigdata.training.vo.ContainerStatsVO;
import com.bigdata.training.vo.ContainerVO;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/containers")
@PreAuthorize("hasAnyRole('ADMIN','TEACHER')")
public class ContainerController {

    private final ContainerService containerService;

    public ContainerController(ContainerService containerService) {
        this.containerService = containerService;
    }

    @GetMapping
    public Result<PageResult<ContainerVO>> page(@RequestParam(required = false) Long page,
                                                 @RequestParam(required = false) Long size,
                                                 @RequestParam(required = false) String keyword,
                                                 @RequestParam(required = false) String state) {
        return Result.success(containerService.page(page, size, keyword, state));
    }

    @GetMapping("/{id}")
    public Result<ContainerDetailVO> detail(@PathVariable String id) {
        return Result.success(containerService.detail(id));
    }

    @PostMapping("/{id}/start")
    @OpLog(module = "容器", action = "启动容器")
    public Result<Void> start(@PathVariable String id) {
        containerService.start(id);
        return Result.success();
    }

    @PostMapping("/{id}/stop")
    @OpLog(module = "容器", action = "停止容器")
    public Result<Void> stop(@PathVariable String id) {
        containerService.stop(id);
        return Result.success();
    }

    @PostMapping("/{id}/restart")
    @OpLog(module = "容器", action = "重启容器")
    public Result<Void> restart(@PathVariable String id) {
        containerService.restart(id);
        return Result.success();
    }

    @DeleteMapping("/{id}")
    @OpLog(module = "容器", action = "删除容器")
    public Result<Void> delete(@PathVariable String id) {
        containerService.delete(id);
        return Result.success();
    }

    @GetMapping("/{id}/logs")
    public Result<String> logs(@PathVariable String id, @RequestParam(defaultValue = "200") int tail) {
        return Result.success(containerService.logs(id, tail));
    }

    @GetMapping("/{id}/stats")
    public Result<ContainerStatsVO> stats(@PathVariable String id) {
        return Result.success(containerService.stats(id));
    }
}
