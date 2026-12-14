package com.bigdata.training.vo;

import lombok.Data;

import java.util.List;

@Data
public class LogPageVO {
    private List<?> records;
    private long total;
    private long page;
    private long size;
}
