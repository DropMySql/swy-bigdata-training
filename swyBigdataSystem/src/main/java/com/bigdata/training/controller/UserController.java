package com.bigdata.training.controller;

import com.bigdata.training.common.PageResult;
import com.bigdata.training.common.Result;
import com.bigdata.training.dto.ResetPasswordRequest;
import com.bigdata.training.dto.UserCreateRequest;
import com.bigdata.training.dto.UserUpdateRequest;
import com.bigdata.training.log.OpLog;
import com.bigdata.training.system.UserService;
import com.bigdata.training.vo.UserVO;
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
import java.util.Map;

@RestController
@RequestMapping("/api/users")
public class UserController {

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    public Result<PageResult<UserVO>> page(@RequestParam(required = false) Long page,
                                            @RequestParam(required = false) Long size,
                                            @RequestParam(required = false) String keyword,
                                            @RequestParam(required = false) String role,
                                            @RequestParam(required = false) Integer status) {
        return Result.success(userService.page(page, size, keyword, role, status));
    }

    @GetMapping("/students")
    @PreAuthorize("hasAnyRole('ADMIN','TEACHER')")
    public Result<List<UserVO>> students(@RequestParam(required = false) String keyword) {
        return Result.success(userService.students(keyword));
    }

    @GetMapping("/roles")
    @PreAuthorize("hasAnyRole('ADMIN','TEACHER')")
    public Result<List<Map<String, Object>>> roles() {
        return Result.success(userService.roleOptions());
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public Result<UserVO> detail(@PathVariable Long id) {
        return Result.success(userService.getVO(id));
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    @OpLog(module = "用户", action = "创建用户")
    public Result<UserVO> create(@Valid @RequestBody UserCreateRequest request) {
        return Result.success("用户创建成功", userService.create(request));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @OpLog(module = "用户", action = "修改用户")
    public Result<UserVO> update(@PathVariable Long id, @Valid @RequestBody UserUpdateRequest request) {
        return Result.success("用户修改成功", userService.update(id, request));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @OpLog(module = "用户", action = "删除用户")
    public Result<Void> delete(@PathVariable Long id) {
        userService.delete(id);
        return Result.success();
    }

    @PostMapping("/{id}/reset-password")
    @PreAuthorize("hasRole('ADMIN')")
    @OpLog(module = "用户", action = "重置密码")
    public Result<Void> resetPassword(@PathVariable Long id, @Valid @RequestBody ResetPasswordRequest request) {
        userService.resetPassword(id, request);
        return Result.success();
    }
}
