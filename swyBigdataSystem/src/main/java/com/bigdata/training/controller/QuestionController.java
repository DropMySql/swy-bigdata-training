package com.bigdata.training.controller;

import com.bigdata.training.common.PageResult;
import com.bigdata.training.common.Result;
import com.bigdata.training.dto.ServiceCreateRequest;
import com.bigdata.training.dto.ServiceUpdateRequest;
import com.bigdata.training.log.OpLog;
import com.bigdata.training.question.QuestionService;
import com.bigdata.training.vo.ServiceVO;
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

@RestController
@RequestMapping("/api/services")
@PreAuthorize("hasAnyRole('ADMIN','TEACHER','STUDENT')")
public class QuestionController {

    private final QuestionService questionService;

    public QuestionController(QuestionService questionService) {
        this.questionService = questionService;
    }

    @GetMapping
    public Result<PageResult<ServiceVO>> page(@RequestParam(required = false) Long page,
                                               @RequestParam(required = false) Long size,
                                               @RequestParam(required = false) String keyword,
                                               @RequestParam(required = false) String status) {
        return Result.success(questionService.page(page, size, keyword, status));
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN','TEACHER')")
    @OpLog(module = "可视化", action = "创建可视化服务")
    public Result<ServiceVO> create(@Valid @RequestBody ServiceCreateRequest request) {
        return Result.success("可视化服务已创建", questionService.create(request));
    }

    @GetMapping("/{id}")
    public Result<ServiceVO> detail(@PathVariable Long id) {
        return Result.success(questionService.detail(id));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','TEACHER')")
    @OpLog(module = "可视化", action = "修改可视化服务")
    public Result<ServiceVO> update(@PathVariable Long id, @Valid @RequestBody ServiceUpdateRequest request) {
        return Result.success("可视化服务已更新", questionService.update(id, request));
    }

    @PostMapping("/{id}/start")
    @PreAuthorize("hasAnyRole('ADMIN','TEACHER')")
    @OpLog(module = "可视化", action = "启动可视化服务")
    public Result<ServiceVO> start(@PathVariable Long id) {
        return Result.success("可视化服务已启动", questionService.start(id));
    }

    @PostMapping("/{id}/stop")
    @PreAuthorize("hasAnyRole('ADMIN','TEACHER')")
    @OpLog(module = "可视化", action = "停止可视化服务")
    public Result<ServiceVO> stop(@PathVariable Long id) {
        return Result.success("可视化服务已停止", questionService.stop(id));
    }

    @PostMapping("/{id}/restart")
    @PreAuthorize("hasAnyRole('ADMIN','TEACHER')")
    @OpLog(module = "可视化", action = "重启可视化服务")
    public Result<ServiceVO> restart(@PathVariable Long id) {
        return Result.success("可视化服务已重启", questionService.restart(id));
    }

    @PostMapping("/{id}/health")
    @PreAuthorize("hasAnyRole('ADMIN','TEACHER','STUDENT')")
    public Result<ServiceVO> health(@PathVariable Long id) {
        return Result.success(questionService.checkHealth(id));
    }

    @GetMapping("/{id}/logs")
    public Result<String> logs(@PathVariable Long id, @RequestParam(defaultValue = "200") int tail) {
        return Result.success(questionService.logs(id, tail));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','TEACHER')")
    @OpLog(module = "可视化", action = "删除可视化服务")
    public Result<Void> delete(@PathVariable Long id) {
        questionService.delete(id);
        return Result.success();
    }
}
