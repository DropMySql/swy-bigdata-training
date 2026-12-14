package com.bigdata.training.vo;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class TaskUserVO {
    private Long id;
    private Long userId;
    private String userName;
    private Integer progress;
    private String status;
    private LocalDateTime assignTime;
    private LocalDateTime finishTime;
}
