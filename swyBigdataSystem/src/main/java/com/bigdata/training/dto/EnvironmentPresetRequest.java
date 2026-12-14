package com.bigdata.training.dto;

import lombok.Data;

import javax.validation.constraints.NotNull;
import javax.validation.constraints.Size;

@Data
public class EnvironmentPresetRequest {

    @NotNull(message = "CPU 预设不能为空")
    private Double defaultCpu;

    @NotNull(message = "内存预设不能为空")
    private Integer defaultMemoryMb;

    @NotNull(message = "磁盘预设不能为空")
    private Integer defaultDiskGb;

    @Size(max = 63, message = "主机名不能超过 63 个字符")
    private String defaultHostname;
}
