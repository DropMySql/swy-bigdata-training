package com.bigdata.training.common;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.concurrent.ThreadLocalRandom;

public final class IdUtils {

    private IdUtils() {
    }

    /**
     * 业务可读编码，例如 CL20261214103001234。
     */
    public static String clusterCode() {
        String date = new SimpleDateFormat("yyyyMMddHHmmss").format(new Date());
        int random = ThreadLocalRandom.current().nextInt(1000, 9999);
        return "CL" + date + random;
    }

    public static String sanitizeDockerName(String value, String fallback) {
        if (value == null || value.trim().isEmpty()) {
            return fallback;
        }
        String cleaned = value.trim().toLowerCase().replaceAll("[^a-z0-9_.-]", "-");
        cleaned = cleaned.replaceAll("^[^a-z0-9]+", "");
        cleaned = cleaned.replaceAll("[^a-z0-9]+$", "");
        if (cleaned.isEmpty()) {
            return fallback;
        }
        return cleaned.length() > 48 ? cleaned.substring(0, 48) : cleaned;
    }
}
