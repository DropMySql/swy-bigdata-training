package com.bigdata.training.dto;

import lombok.Data;

import javax.validation.constraints.Size;

@Data
public class HarborConfigRequest {

    private Boolean enabled;

    @Size(max = 255, message = "Harbor 地址过长")
    private String url;

    @Size(max = 100, message = "Harbor 项目名过长")
    private String project;

    @Size(max = 100, message = "Harbor 用户名过长")
    private String username;

    /** 留空表示保持原密码不变 */
    @Size(max = 200, message = "Harbor 密码过长")
    private String password;
}
