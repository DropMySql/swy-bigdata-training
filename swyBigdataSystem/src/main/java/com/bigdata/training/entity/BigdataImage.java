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

/**
 * 预置镜像配置。image_name/image_tag 是平台配置的逻辑引用，
 * resolved_name 是 Docker 本地实际探测到的引用（例如 bigdata1_images:latest）。
 */
@Data
@TableName("bigdata_image")
public class BigdataImage implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private String imageName;
    private String imageTag;
    @TableField(updateStrategy = FieldStrategy.IGNORED)
    private String resolvedName;
    @TableField(updateStrategy = FieldStrategy.IGNORED)
    private String imageId;
    private String displayName;

    /** BIGDATA / PRACTICE / QUESTION */
    private String purpose;

    /** 预装模式下由管理员配置的默认节点角色，可为空 */
    private String nodeRole;

    /** PREINSTALLED / PRACTICE / QUESTION */
    private String clusterMode;

    /** 是否七个预置镜像之一 */
    private Integer preset;

    private String description;

    /** 镜像内启动命令覆盖，为空表示使用镜像默认 Cmd */
    private String startupCommand;

    /** 创建环境时预设主机名 */
    private String defaultHostname;

    /** 可视化镜像预设内部端口 */
    private Integer serviceInternalPort;

    /** 可视化镜像预设健康检查路径 */
    private String serviceHealthPath;

    /** 环境配置中心：预设 CPU 核数 */
    private BigDecimal defaultCpu;

    /** 环境配置中心：预设内存 MB */
    private Integer defaultMemoryMb;

    /** 环境配置中心：预设磁盘容量 GB */
    private Integer defaultDiskGb;

    private Long size;
    private LocalDateTime imageCreatedAt;
    private Integer existsStatus;
    private LocalDateTime lastCheckTime;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;

    @TableLogic(value = "0", delval = "1")
    @TableField(fill = FieldFill.INSERT)
    private Integer deleted;
}
