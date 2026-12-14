package com.bigdata.training.vo;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class TaskFileVO {
    private Long id;
    private Long taskId;
    private String originalName;
    private String contentType;
    private Long fileSize;
    private String fileSizeText;
    private String uploaderName;
    private LocalDateTime createTime;
}
