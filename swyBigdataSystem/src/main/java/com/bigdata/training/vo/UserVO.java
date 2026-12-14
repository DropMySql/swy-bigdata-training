package com.bigdata.training.vo;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Data
public class UserVO {
    private Long id;
    private String username;
    private String realName;
    private String email;
    private String phone;
    private Integer status;
    private List<String> roles;
    private String primaryRole;
    private LocalDateTime lastLoginTime;
    private LocalDateTime createTime;
}
