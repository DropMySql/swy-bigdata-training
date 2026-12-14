package com.bigdata.training.vo;

import lombok.Data;
import lombok.EqualsAndHashCode;

import java.util.List;

@Data
@EqualsAndHashCode(callSuper = true)
public class TaskDetailVO extends TaskVO {
    private List<TaskUserVO> assignees;
}
