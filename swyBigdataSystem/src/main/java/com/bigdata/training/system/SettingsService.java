package com.bigdata.training.system;

import com.bigdata.training.common.BusinessException;
import com.bigdata.training.common.Constants;
import com.bigdata.training.common.ValidationUtils;
import org.springframework.stereotype.Service;

import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

@Service
public class SettingsService {

    private static final Set<String> ALLOWED = new HashSet<String>(Arrays.asList(
            Constants.CONFIG_PLATFORM_NAME,
            Constants.CONFIG_TERMINAL_IDLE,
            Constants.CONFIG_TERMINAL_MAX_PER_USER,
            Constants.CONFIG_TASK_DEFAULT_TYPE));

    private final SysConfigService configService;

    public SettingsService(SysConfigService configService) {
        this.configService = configService;
    }

    public Map<String, String> all() {
        Map<String, String> result = new LinkedHashMap<String, String>();
        for (Map.Entry<String, String> entry : configService.all().entrySet()) {
            if (ALLOWED.contains(entry.getKey())) {
                result.put(entry.getKey(), entry.getValue());
            }
        }
        return result;
    }

    public String platformName() {
        return configService.get(Constants.CONFIG_PLATFORM_NAME, "轻量化大数据实训管理系统");
    }

    public void update(Map<String, String> values) {
        if (values == null || values.isEmpty()) {
            throw new BusinessException("没有需要保存的配置");
        }
        for (Map.Entry<String, String> entry : values.entrySet()) {
            String key = entry.getKey();
            String value = entry.getValue() == null ? "" : entry.getValue().trim();
            if (!ALLOWED.contains(key)) {
                throw new BusinessException("不允许修改的配置项: " + key);
            }
            if (Constants.CONFIG_PLATFORM_NAME.equals(key)) {
                String name = ValidationUtils.requireText(value, "平台名称", 100);
                configService.set(key, name, "平台显示名称");
            } else if (Constants.CONFIG_TERMINAL_IDLE.equals(key)) {
                int minutes = parseInt(value, "终端空闲超时");
                if (minutes < 5 || minutes > 240) {
                    throw new BusinessException("终端空闲超时必须在 5-240 分钟之间");
                }
                configService.set(key, String.valueOf(minutes), "终端空闲超时时间（分钟）");
            } else if (Constants.CONFIG_TERMINAL_MAX_PER_USER.equals(key)) {
                int count = parseInt(value, "单用户终端会话上限");
                if (count < 1 || count > 20) {
                    throw new BusinessException("单用户终端会话上限必须在 1-20 之间");
                }
                configService.set(key, String.valueOf(count), "单用户最大终端会话数");
            } else if (Constants.CONFIG_TASK_DEFAULT_TYPE.equals(key)) {
                String type = ValidationUtils.requireText(value, "默认任务类型", 32);
                configService.set(key, type, "新建任务默认类型");
            }
        }
    }

    private int parseInt(String value, String field) {
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException e) {
            throw new BusinessException(field + "必须是整数");
        }
    }
}
