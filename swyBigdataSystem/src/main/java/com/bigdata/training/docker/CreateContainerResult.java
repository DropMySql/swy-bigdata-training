package com.bigdata.training.docker;

import lombok.Data;

/**
 * 容器创建结果。磁盘配额依赖 Docker 存储驱动；不支持时会自动降级并返回 warning。
 */
@Data
public class CreateContainerResult {
    private String containerId;
    private boolean diskQuotaApplied;
    private String warning;

    public CreateContainerResult() {
    }

    public CreateContainerResult(String containerId, boolean diskQuotaApplied, String warning) {
        this.containerId = containerId;
        this.diskQuotaApplied = diskQuotaApplied;
        this.warning = warning;
    }
}
