package com.bigdata.training.monitor;

import com.bigdata.training.common.AppProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.io.File;
import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

@Component
public class HostMetrics {

    private static final Logger log = LoggerFactory.getLogger(HostMetrics.class);

    private final AppProperties properties;

    public HostMetrics(AppProperties properties) {
        this.properties = properties;
    }

    public double cpuUsage() {
        try {
            java.lang.management.OperatingSystemMXBean bean = ManagementFactory.getOperatingSystemMXBean();
            if (bean instanceof com.sun.management.OperatingSystemMXBean) {
                double load = ((com.sun.management.OperatingSystemMXBean) bean).getSystemCpuLoad();
                if (load >= 0) {
                    return round(load * 100);
                }
            }
            double load = bean.getSystemLoadAverage();
            if (load >= 0) {
                int cpus = bean.getAvailableProcessors();
                return round(Math.min(100, load / Math.max(1, cpus) * 100));
            }
        } catch (Exception e) {
            log.debug("读取 CPU 使用率失败: {}", e.getMessage());
        }
        return 0;
    }

    public long totalMemory() {
        try {
            java.lang.management.OperatingSystemMXBean bean = ManagementFactory.getOperatingSystemMXBean();
            if (bean instanceof com.sun.management.OperatingSystemMXBean) {
                return ((com.sun.management.OperatingSystemMXBean) bean).getTotalPhysicalMemorySize();
            }
        } catch (Exception e) {
            log.debug("读取物理内存失败: {}", e.getMessage());
        }
        return Runtime.getRuntime().maxMemory();
    }

    public long freeMemory() {
        try {
            java.lang.management.OperatingSystemMXBean bean = ManagementFactory.getOperatingSystemMXBean();
            if (bean instanceof com.sun.management.OperatingSystemMXBean) {
                return ((com.sun.management.OperatingSystemMXBean) bean).getFreePhysicalMemorySize();
            }
        } catch (Exception e) {
            log.debug("读取空闲内存失败: {}", e.getMessage());
        }
        return Runtime.getRuntime().freeMemory();
    }

    public long diskTotal() {
        try {
            return fileStore().getTotalSpace();
        } catch (Exception e) {
            log.warn("读取磁盘总量失败: {}", e.getMessage());
            return 0;
        }
    }

    public long diskUsable() {
        try {
            return fileStore().getUsableSpace();
        } catch (Exception e) {
            log.warn("读取磁盘可用空间失败: {}", e.getMessage());
            return 0;
        }
    }

    private java.nio.file.FileStore fileStore() throws Exception {
        Path path = Paths.get(properties.getMonitor().getDiskPath());
        if (!Files.exists(path)) {
            path = Paths.get("/");
        }
        return Files.getFileStore(path);
    }

    public String osName() {
        return System.getProperty("os.name") + " " + System.getProperty("os.version");
    }

    public double round(double value) {
        return Math.round(value * 100.0) / 100.0;
    }
}
