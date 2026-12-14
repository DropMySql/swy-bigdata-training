package com.bigdata.training.dto;

import lombok.Data;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Size;

@Data
public class TaskCreateRequest {

    @NotBlank(message = "任务名称不能为空")
    @Size(max = 100, message = "任务名称不能超过 100 个字符")
    private String taskName;

    @Size(max = 2000, message = "任务描述不能超过 2000 个字符")
    private String taskDesc;

    @NotBlank(message = "任务类型不能为空")
    @Size(max = 32, message = "任务类型不能超过 32 个字符")
    private String taskType;

    @NotNull(message = "必须关联实训集群")
    private Long clusterId;
}
