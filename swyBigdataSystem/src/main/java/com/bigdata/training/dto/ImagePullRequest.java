package com.bigdata.training.dto;

import lombok.Data;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Pattern;

@Data
public class ImagePullRequest {

    @NotBlank(message = "镜像名称不能为空")
    @Pattern(regexp = "^[a-zA-Z0-9][a-zA-Z0-9_.:/@-]{0,190}$", message = "镜像名称格式不正确")
    private String imageName;

    @Pattern(regexp = "^[a-zA-Z0-9_][a-zA-Z0-9_.-]{0,127}$", message = "镜像 Tag 格式不正确")
    private String imageTag;
}
