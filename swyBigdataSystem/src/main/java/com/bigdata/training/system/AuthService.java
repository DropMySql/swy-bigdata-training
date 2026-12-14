package com.bigdata.training.system;

import com.bigdata.training.common.BusinessException;
import com.bigdata.training.common.Constants;
import com.bigdata.training.dto.ChangePasswordRequest;
import com.bigdata.training.dto.LoginRequest;
import com.bigdata.training.entity.BigdataOperationLog;
import com.bigdata.training.log.OperationLogService;
import com.bigdata.training.security.JwtTokenProvider;
import com.bigdata.training.security.LoginUser;
import com.bigdata.training.vo.LoginVO;
import com.bigdata.training.vo.UserVO;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

@Service
public class AuthService {

    private final AuthenticationManager authenticationManager;
    private final JwtTokenProvider tokenProvider;
    private final UserService userService;
    private final OperationLogService operationLogService;

    public AuthService(AuthenticationManager authenticationManager, JwtTokenProvider tokenProvider,
                       UserService userService, OperationLogService operationLogService) {
        this.authenticationManager = authenticationManager;
        this.tokenProvider = tokenProvider;
        this.userService = userService;
        this.operationLogService = operationLogService;
    }

    public LoginVO login(LoginRequest request) {
        try {
            Authentication authentication = authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(request.getUsername().trim(), request.getPassword()));
            LoginUser loginUser = (LoginUser) authentication.getPrincipal();
            if (!loginUser.isEnabled()) {
                throw new BusinessException(401, "账号已被禁用");
            }
            String token = tokenProvider.createToken(loginUser);
            userService.updateLastLogin(loginUser.getUserId());
            UserVO userVO = userService.getVO(loginUser.getUserId());
            LoginVO vo = new LoginVO();
            vo.setToken(token);
            vo.setExpiresIn(tokenProvider.getExpirationSeconds());
            vo.setUser(userVO);
            recordLogin(loginUser.getUserId(), loginUser.getUsername(), "SUCCESS", null);
            return vo;
        } catch (BusinessException e) {
            recordLogin(null, request.getUsername(), "FAIL", e.getMessage());
            throw e;
        } catch (org.springframework.security.authentication.DisabledException e) {
            recordLogin(null, request.getUsername(), "FAIL", "账号已被禁用");
            throw new BusinessException(401, "账号已被禁用");
        } catch (org.springframework.security.authentication.BadCredentialsException e) {
            recordLogin(null, request.getUsername(), "FAIL", "用户名或密码错误");
            throw new BusinessException(401, "用户名或密码错误");
        } catch (Exception e) {
            recordLogin(null, request.getUsername(), "FAIL", "用户名或密码错误");
            throw new BusinessException(401, "用户名或密码错误");
        }
    }

    public UserVO me(Long userId) {
        return userService.getVO(userId);
    }

    public void changePassword(Long userId, ChangePasswordRequest request) {
        userService.changePassword(userId, request.getOldPassword(), request.getNewPassword());
    }

    private void recordLogin(Long userId, String username, String status, String error) {
        BigdataOperationLog entry = new BigdataOperationLog();
        entry.setUserId(userId);
        entry.setUsername(username);
        entry.setModule("认证");
        entry.setAction("用户登录");
        entry.setDescription("用户登录");
        entry.setMethod("AuthService#login");
        entry.setRequestUri("/api/auth/login");
        entry.setRequestMethod("POST");
        entry.setStatus(status);
        entry.setErrorMessage(error);
        entry.setDurationMs(0L);
        entry.setCreateTime(LocalDateTime.now());
        operationLogService.save(entry);
    }

    public String roleLabel(String role) {
        if (Constants.ROLE_ADMIN.equals(role)) {
            return "管理员";
        }
        if (Constants.ROLE_TEACHER.equals(role)) {
            return "教师";
        }
        return "学生";
    }
}
