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
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("bigdata_cluster")
public class BigdataCluster implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private String clusterName;
    private String clusterCode;

    /** PREINSTALLED / PRACTICE */
    private String mode;

    private String status;
    private String description;
    private Long ownerId;
    private String ownerName;

    @TableField(updateStrategy = FieldStrategy.IGNORED)
    private String networkId;
    private String networkName;
    private Integer nodeCount;
    private BigDecimal cpuLimit;
    private Integer memoryLimitMb;

    /** 是否自动配置节点 SSH 互信：1 是，0 否 */
    private Integer sshTrust;

    @TableField(updateStrategy = FieldStrategy.IGNORED)
    private String errorMessage;
    private LocalDateTime startTime;
    private LocalDateTime stopTime;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;

    @TableLogic(value = "0", delval = "1")
    @TableField(fill = FieldFill.INSERT)
    private Integer deleted;
}
