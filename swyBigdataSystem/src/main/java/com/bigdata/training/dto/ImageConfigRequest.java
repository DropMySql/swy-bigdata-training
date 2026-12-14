package com.bigdata.training.dto;

import lombok.Data;

import javax.validation.constraints.Size;

@Data
public class ImageConfigRequest {

    @Size(max = 191, message = "镜像名称过长")
    private String imageName;

    @Size(max = 128, message = "镜像 Tag 过长")
    private String imageTag;

    @Size(max = 100, message = "显示名称过长")
    private String displayName;

    private String purpose;
    private String nodeRole;

    @Size(max = 500, message = "描述不能超过 500 个字符")
    private String description;

    @Size(max = 500, message = "启动命令不能超过 500 个字符")
    private String startupCommand;
}
