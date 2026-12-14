package com.bigdata.training.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

@Data
@TableName("bigdata_task_file")
public class BigdataTaskFile implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private Long taskId;
    private String originalName;
    private String storedName;
    private String contentType;
    private Long fileSize;
    private Long uploaderId;
    private String uploaderName;
    private LocalDateTime createTime;
}
