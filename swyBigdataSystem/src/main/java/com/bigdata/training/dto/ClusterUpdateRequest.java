package com.bigdata.training.dto;

import lombok.Data;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Size;

@Data
public class ClusterUpdateRequest {

    @NotBlank(message = "集群名称不能为空")
    @Size(max = 64, message = "集群名称不能超过 64 个字符")
    private String clusterName;

    @Size(max = 500, message = "描述不能超过 500 个字符")
    private String description;
}
