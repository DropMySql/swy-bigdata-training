package com.bigdata.training.dto;

import lombok.Data;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Pattern;
import javax.validation.constraints.Size;

@Data
public class HarborPullRequest {

    /** 项目内镜像名，例如 hadoop/base；不要带 Harbor 地址和项目前缀 */
    @NotBlank(message = "镜像名称不能为空")
    @Pattern(regexp = "^[a-zA-Z0-9][a-zA-Z0-9._/-]{0,170}$", message = "镜像名称格式不正确")
    private String imageName;

    @Pattern(regexp = "^[a-zA-Z0-9_][a-zA-Z0-9_.-]{0,127}$", message = "镜像 Tag 格式不正确")
    private String imageTag;

    /** 可选：覆盖 Harbor 配置中的项目；管理员可在拉取时指定其他项目 */
    @Size(max = 100, message = "项目名称过长")
    private String project;
}
