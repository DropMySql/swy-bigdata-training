package com.bigdata.training.docker;

import lombok.Data;

@Data
public class ExecResult {
    private int exitCode;
    private String output;

    public ExecResult() {
    }

    public ExecResult(int exitCode, String output) {
        this.exitCode = exitCode;
        this.output = output;
    }

    public boolean isSuccess() {
        return exitCode == 0;
    }
}
