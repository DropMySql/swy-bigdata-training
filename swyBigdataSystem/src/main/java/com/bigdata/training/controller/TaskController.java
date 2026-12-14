package com.bigdata.training.controller;

import com.bigdata.training.common.PageResult;
import com.bigdata.training.common.Result;
import com.bigdata.training.dto.TaskAssignRequest;
import com.bigdata.training.dto.TaskCreateRequest;
import com.bigdata.training.dto.TaskProgressRequest;
import com.bigdata.training.dto.TaskUpdateRequest;
import com.bigdata.training.log.OpLog;
import com.bigdata.training.task.TaskFileService;
import com.bigdata.training.task.TaskService;
import com.bigdata.training.vo.TaskDetailVO;
import com.bigdata.training.vo.TaskFileVO;
import com.bigdata.training.vo.TaskVO;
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
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.core.io.Resource;

import javax.validation.Valid;

@RestController
@RequestMapping("/api/tasks")
@PreAuthorize("hasAnyRole('ADMIN','TEACHER','STUDENT')")
public class TaskController {

    private final TaskService taskService;
    private final TaskFileService taskFileService;

    public TaskController(TaskService taskService, TaskFileService taskFileService) {
        this.taskService = taskService;
        this.taskFileService = taskFileService;
    }

    @GetMapping
    public Result<PageResult<TaskVO>> page(@RequestParam(required = false) Long page,
                                           @RequestParam(required = false) Long size,
                                           @RequestParam(required = false) String keyword,
                                           @RequestParam(required = false) String status) {
        return Result.success(taskService.page(page, size, keyword, status));
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN','TEACHER')")
    @OpLog(module = "任务", action = "创建任务")
    public Result<TaskDetailVO> create(@Valid @RequestBody TaskCreateRequest request) {
        return Result.success("任务创建成功", taskService.create(request));
    }

    @GetMapping("/{id}")
    public Result<TaskDetailVO> detail(@PathVariable Long id) {
        return Result.success(taskService.detail(id));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','TEACHER')")
    @OpLog(module = "任务", action = "修改任务")
    public Result<TaskDetailVO> update(@PathVariable Long id, @Valid @RequestBody TaskUpdateRequest request) {
        return Result.success("任务已更新", taskService.update(id, request));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','TEACHER')")
    @OpLog(module = "任务", action = "删除任务")
    public Result<Void> delete(@PathVariable Long id) {
        taskService.delete(id);
        return Result.success();
    }

    @PostMapping("/{id}/assign")
    @PreAuthorize("hasAnyRole('ADMIN','TEACHER')")
    @OpLog(module = "任务", action = "分配任务")
    public Result<TaskDetailVO> assign(@PathVariable Long id, @Valid @RequestBody TaskAssignRequest request) {
        return Result.success("任务分配已保存", taskService.assign(id, request));
    }

    @PostMapping("/{id}/finish")
    @PreAuthorize("hasAnyRole('ADMIN','TEACHER')")
    @OpLog(module = "任务", action = "结束任务")
    public Result<TaskDetailVO> finish(@PathVariable Long id) {
        return Result.success("任务已结束", taskService.finish(id));
    }

    @GetMapping("/{id}/files")
    public Result<java.util.List<TaskFileVO>> files(@PathVariable Long id) {
        return Result.success(taskFileService.list(id));
    }

    @PostMapping(value = "/{id}/files", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyRole('ADMIN','TEACHER')")
    @OpLog(module = "任务", action = "上传任务资料")
    public Result<TaskFileVO> uploadFile(@PathVariable Long id, @RequestPart("file") MultipartFile file) {
        return Result.success("任务资料已上传", taskFileService.upload(id, file));
    }

    @GetMapping("/{id}/files/{fileId}/download")
    public ResponseEntity<Resource> downloadFile(@PathVariable Long id, @PathVariable Long fileId) {
        return taskFileService.download(id, fileId);
    }

    @DeleteMapping("/{id}/files/{fileId}")
    @PreAuthorize("hasAnyRole('ADMIN','TEACHER')")
    @OpLog(module = "任务", action = "删除任务资料")
    public Result<Void> deleteFile(@PathVariable Long id, @PathVariable Long fileId) {
        taskFileService.delete(id, fileId);
        return Result.success();
    }

    @PutMapping("/{id}/progress")
    @PreAuthorize("hasAnyRole('ADMIN','TEACHER','STUDENT')")
    @OpLog(module = "任务", action = "更新任务进度")
    public Result<TaskDetailVO> progress(@PathVariable Long id, @Valid @RequestBody TaskProgressRequest request) {
        return Result.success("任务进度已更新", taskService.progress(id, request));
    }
}
