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
@TableName("bigdata_cluster_node")
public class BigdataClusterNode implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private Long clusterId;
    private String nodeName;
    private String hostname;
    @TableField(updateStrategy = FieldStrategy.IGNORED)
    private String containerId;
    private String containerName;
    private String imageName;
    private String imageTag;
    private String role;
    private String ipAddress;
    private Integer sshPort;

    /** JSON: [{"containerPort":22,"hostPort":2201,"protocol":"tcp"}] */
    private String hostPorts;

    /** JSON: {"KEY":"VALUE"} */
    private String envJson;

    /** JSON: [{"volumeName":"data","containerPath":"/data","readOnly":false}] */
    private String volumeJson;

    private String startupCommand;
    private BigDecimal cpuLimit;
    private Integer memoryLimitMb;
    private Integer diskGb;
    private Integer diskQuotaApplied;
    private String status;
    @TableField(updateStrategy = FieldStrategy.IGNORED)
    private String errorMessage;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;

    @TableLogic(value = "0", delval = "1")
    @TableField(fill = FieldFill.INSERT)
    private Integer deleted;
}
