package com.bigdata.training.log;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.bigdata.training.common.PageResult;
import com.bigdata.training.common.PageUtils;
import com.bigdata.training.common.SecurityUtils;
import com.bigdata.training.entity.BigdataOperationLog;
import com.bigdata.training.mapper.BigdataOperationLogMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;

@Service
public class OperationLogService {

    private static final Logger log = LoggerFactory.getLogger(OperationLogService.class);

    private final BigdataOperationLogMapper logMapper;

    public OperationLogService(BigdataOperationLogMapper logMapper) {
        this.logMapper = logMapper;
    }

    @Async("logExecutor")
    public void saveAsync(BigdataOperationLog entry) {
        try {
            logMapper.insert(entry);
        } catch (Exception e) {
            log.warn("写入操作日志失败: {}", e.getMessage());
        }
    }

    public void save(BigdataOperationLog entry) {
        try {
            logMapper.insert(entry);
        } catch (Exception e) {
            log.warn("写入操作日志失败: {}", e.getMessage());
        }
    }

    public PageResult<BigdataOperationLog> page(Long page, Long size, String module, String keyword,
                                                 String status, LocalDateTime startTime, LocalDateTime endTime) {
        LambdaQueryWrapper<BigdataOperationLog> wrapper = new LambdaQueryWrapper<BigdataOperationLog>();
        if (!SecurityUtils.isAdmin()) {
            wrapper.eq(BigdataOperationLog::getUsername, SecurityUtils.username());
        }
        if (StringUtils.hasText(module)) {
            wrapper.eq(BigdataOperationLog::getModule, module.trim());
        }
        if (StringUtils.hasText(status)) {
            wrapper.eq(BigdataOperationLog::getStatus, status.trim());
        }
        if (StringUtils.hasText(keyword)) {
            String value = keyword.trim();
            wrapper.and(w -> w.like(BigdataOperationLog::getAction, value)
                    .or().like(BigdataOperationLog::getDescription, value)
                    .or().like(BigdataOperationLog::getUsername, value)
                    .or().like(BigdataOperationLog::getRequestUri, value));
        }
        if (startTime != null) {
            wrapper.ge(BigdataOperationLog::getCreateTime, startTime);
        }
        if (endTime != null) {
            wrapper.le(BigdataOperationLog::getCreateTime, endTime);
        }
        wrapper.orderByDesc(BigdataOperationLog::getCreateTime);
        Page<BigdataOperationLog> result = logMapper.selectPage(
                new Page<BigdataOperationLog>(PageUtils.page(page), PageUtils.size(size, 10, 100)), wrapper);
        return PageResult.of(result.getRecords(), result.getTotal(), result.getCurrent(), result.getSize());
    }
}
