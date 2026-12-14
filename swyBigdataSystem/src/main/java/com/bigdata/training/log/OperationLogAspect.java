package com.bigdata.training.log;

import com.bigdata.training.common.JsonUtils;
import com.bigdata.training.common.SecurityUtils;
import com.bigdata.training.entity.BigdataOperationLog;
import com.bigdata.training.security.LoginUser;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.multipart.MultipartFile;

import javax.servlet.ServletRequest;
import javax.servlet.ServletResponse;
import javax.servlet.http.HttpServletRequest;
import java.util.LinkedHashMap;
import java.util.Map;

@Aspect
@Component
@Order(10)
public class OperationLogAspect {

    private static final Logger log = LoggerFactory.getLogger(OperationLogAspect.class);

    private final OperationLogService operationLogService;

    public OperationLogAspect(OperationLogService operationLogService) {
        this.operationLogService = operationLogService;
    }

    @Around("@annotation(opLog)")
    public Object around(ProceedingJoinPoint joinPoint, OpLog opLog) throws Throwable {
        long start = System.currentTimeMillis();
        String error = null;
        try {
            return joinPoint.proceed();
        } catch (Throwable throwable) {
            error = throwable.getMessage() == null ? throwable.getClass().getSimpleName() : throwable.getMessage();
            throw throwable;
        } finally {
            try {
                save(joinPoint, opLog, error, System.currentTimeMillis() - start);
            } catch (Exception e) {
                log.warn("记录操作日志失败: {}", e.getMessage());
            }
        }
    }

    private void save(ProceedingJoinPoint joinPoint, OpLog opLog, String error, long duration) {
        BigdataOperationLog entry = new BigdataOperationLog();
        LoginUser user = SecurityUtils.currentUserOrNull();
        if (user != null) {
            entry.setUserId(user.getUserId());
            entry.setUsername(user.getUsername());
        }
        entry.setModule(opLog.module());
        entry.setAction(opLog.action());
        entry.setDescription(opLog.description());
        MethodSignature signature = (MethodSignature) joinPoint.getSignature();
        entry.setMethod(signature.getDeclaringTypeName() + "#" + signature.getName());
        HttpServletRequest request = currentRequest();
        if (request != null) {
            entry.setRequestUri(request.getRequestURI());
            entry.setRequestMethod(request.getMethod());
            entry.setIp(clientIp(request));
        }
        entry.setRequestParams(serializeArgs(joinPoint, signature));
        entry.setStatus(error == null ? "SUCCESS" : "FAIL");
        entry.setErrorMessage(error == null ? null : truncate(error, 900));
        entry.setDurationMs(duration);
        operationLogService.saveAsync(entry);
    }

    private HttpServletRequest currentRequest() {
        RequestContextHolder.getRequestAttributes();
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes) {
            return ((ServletRequestAttributes) RequestContextHolder.getRequestAttributes()).getRequest();
        }
        return null;
    }

    private String serializeArgs(ProceedingJoinPoint joinPoint, MethodSignature signature) {
        Object[] args = joinPoint.getArgs();
        if (args == null || args.length == 0) {
            return null;
        }
        String[] names = signature.getParameterNames();
        Map<String, Object> values = new LinkedHashMap<String, Object>();
        for (int i = 0; i < args.length; i++) {
            Object arg = args[i];
            if (arg instanceof ServletRequest || arg instanceof ServletResponse || arg instanceof MultipartFile) {
                continue;
            }
            String name = names != null && i < names.length ? names[i] : ("arg" + i);
            if (name.toLowerCase().contains("password")) {
                values.put(name, "***");
            } else {
                values.put(name, arg);
            }
        }
        try {
            String json = JsonUtils.toJson(values);
            return truncate(json, 3900);
        } catch (Exception e) {
            return "参数序列化失败";
        }
    }

    private String clientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.trim().isEmpty()) {
            return forwarded.split(",")[0].trim();
        }
        String realIp = request.getHeader("X-Real-IP");
        if (realIp != null && !realIp.trim().isEmpty()) {
            return realIp.trim();
        }
        return request.getRemoteAddr();
    }

    private String truncate(String value, int max) {
        if (value == null) {
            return null;
        }
        return value.length() > max ? value.substring(0, max) : value;
    }
}
