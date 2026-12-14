package com.bigdata.training.dto;

import lombok.Data;

import javax.validation.constraints.NotNull;
import java.util.List;

@Data
public class TaskAssignRequest {

    @NotNull(message = "学生列表不能为空")
    private List<Long> userIds;
}
