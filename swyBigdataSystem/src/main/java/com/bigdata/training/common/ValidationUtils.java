package com.bigdata.training.common;

import java.util.regex.Pattern;

/**
 * 用户输入校验。所有 Docker 相关名称、路径、端口都在这里做白名单校验，
 * 禁止用户把任意宿主机路径直接传入 Docker。
 */
public final class ValidationUtils {

    private static final Pattern ENV_KEY = Pattern.compile("^[A-Za-z_][A-Za-z0-9_]{0,63}$");
    private static final Pattern VOLUME_NAME = Pattern.compile("^[a-zA-Z0-9][a-zA-Z0-9_.-]{0,63}$");
    private static final Pattern NODE_NAME = Pattern.compile("^[a-zA-Z0-9][a-zA-Z0-9_.-]{0,31}$");
    private static final Pattern IMAGE_PART = Pattern.compile("^[a-zA-Z0-9][a-zA-Z0-9_.:/@-]{0,190}$");
    private static final Pattern ACCESS_PATH = Pattern.compile("^[a-zA-Z0-9][a-zA-Z0-9/_-]{0,63}$");
    private static final Pattern HEALTH_PATH = Pattern.compile("^/[a-zA-Z0-9._~!$&'()*+,;=:@%/?#-]{0,255}$");

    private ValidationUtils() {
    }

    public static void require(boolean condition, String message) {
        if (!condition) {
            throw new BusinessException(message);
        }
    }

    public static String requireText(String value, String field, int maxLength) {
        if (value == null || value.trim().isEmpty()) {
            throw new BusinessException(field + "不能为空");
        }
        String trimmed = value.trim();
        if (trimmed.length() > maxLength) {
            throw new BusinessException(field + "长度不能超过 " + maxLength + " 个字符");
        }
        return trimmed;
    }

    public static String optionalText(String value, String field, int maxLength) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.length() > maxLength) {
            throw new BusinessException(field + "长度不能超过 " + maxLength + " 个字符");
        }
        return trimmed.isEmpty() ? null : trimmed;
    }

    public static String nodeName(String value) {
        String name = requireText(value, "节点名称", 32);
        require(NODE_NAME.matcher(name).matches(), "节点名称只能包含字母、数字、下划线、点和中划线，且必须以字母或数字开头");
        return name;
    }

    public static String envKey(String key) {
        String value = requireText(key, "环境变量名", 64);
        require(ENV_KEY.matcher(value).matches(), "环境变量名不合法: " + value);
        return value;
    }

    public static String volumeName(String value) {
        String name = requireText(value, "数据卷名称", 64);
        require(VOLUME_NAME.matcher(name).matches(), "数据卷名称只能包含字母、数字、下划线、点和中划线");
        return name;
    }

    public static String containerPath(String value) {
        String path = requireText(value, "容器内路径", 255);
        require(path.startsWith("/"), "容器内路径必须是绝对路径");
        require(!path.contains(".."), "容器内路径不能包含 ..");
        require(path.matches("^/[a-zA-Z0-9._/-]+$"), "容器内路径只能包含字母、数字、点、下划线、中划线和斜杠");
        return path;
    }

    public static String imagePart(String value, String field) {
        String v = requireText(value, field, 191);
        require(IMAGE_PART.matcher(v).matches(), field + "格式不合法: " + v);
        return v;
    }

    public static String accessPath(String value) {
        String path = requireText(value, "访问路径", 64);
        require(ACCESS_PATH.matcher(path).matches(), "访问路径只能包含字母、数字、斜杠、下划线和中划线");
        require(!path.startsWith("/") && !path.endsWith("/"), "访问路径不能以斜杠开头或结尾");
        return path;
    }

    public static String healthPath(String value) {
        String path = requireText(value, "健康检查路径", 255);
        require(HEALTH_PATH.matcher(path).matches(), "健康检查路径必须以 / 开头，且不能包含空格");
        return path;
    }

    public static int port(Integer value, String field) {
        if (value == null) {
            throw new BusinessException(field + "不能为空");
        }
        if (value < 1 || value > 65535) {
            throw new BusinessException(field + "必须在 1-65535 之间");
        }
        return value;
    }

    public static double cpu(Double value, double min, double max) {
        if (value == null) {
            throw new BusinessException("CPU 限制不能为空");
        }
        if (value < min || value > max) {
            throw new BusinessException("CPU 限制必须在 " + min + " - " + max + " 核之间");
        }
        return value;
    }

    public static int memory(Integer value, int min, int max) {
        if (value == null) {
            throw new BusinessException("内存限制不能为空");
        }
        if (value < min || value > max) {
            throw new BusinessException("内存限制必须在 " + min + " - " + max + " MB 之间");
        }
        return value;
    }

    public static int diskGb(Integer value, int min, int max) {
        if (value == null) {
            throw new BusinessException("磁盘容量不能为空");
        }
        if (value < min || value > max) {
            throw new BusinessException("磁盘容量必须在 " + min + " - " + max + " GB 之间");
        }
        return value;
    }

    public static String safeErrorMessage(String message, int maxLength) {
        if (message == null) {
            return null;
        }
        String oneLine = message.replaceAll("[\\r\\n]+", " ").trim();
        return oneLine.length() > maxLength ? oneLine.substring(0, maxLength) : oneLine;
    }
}
