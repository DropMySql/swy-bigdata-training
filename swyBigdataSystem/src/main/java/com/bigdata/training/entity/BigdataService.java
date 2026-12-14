package com.bigdata.training.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

@Data
@TableName("bigdata_service")
public class BigdataService implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private String serviceName;
    private String imageName;
    private String imageTag;
    @TableField(updateStrategy = FieldStrategy.IGNORED)
    private String containerId;
    private String containerName;

    /** 主关联集群，多集群关联见 bigdata_service_cluster */
    private Long clusterId;

    /** 创建人 */
    private Long ownerId;

    /** 创建人名称快照 */
    private String ownerName;

    private Integer internalPort;
    private Integer hostPort;
    private String accessPath;
    private String healthPath;

    /** HEALTHY / UNHEALTHY / UNKNOWN */
    private String healthStatus;

    /** CREATING / RUNNING / STOPPED / ERROR */
    private String status;

    private String envJson;
    private String volumeJson;
    private String startupCommand;
    private Integer proxyEnabled;
    @TableField(updateStrategy = FieldStrategy.IGNORED)
    private String errorMessage;
    private LocalDateTime lastHealthCheck;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;

    @TableLogic(value = "0", delval = "1")
    @TableField(fill = FieldFill.INSERT)
    private Integer deleted;
}
