package com.bigdata.training.dto;

import lombok.Data;

import javax.validation.constraints.NotNull;

@Data
public class EnvironmentPresetRequest {

    @NotNull(message = "CPU 预设不能为空")
    private Double defaultCpu;

    @NotNull(message = "内存预设不能为空")
    private Integer defaultMemoryMb;

    @NotNull(message = "磁盘预设不能为空")
    private Integer defaultDiskGb;
}
