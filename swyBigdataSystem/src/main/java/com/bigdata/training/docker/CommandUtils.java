package com.bigdata.training.docker;

import com.bigdata.training.common.BusinessException;

import java.util.ArrayList;
import java.util.List;

/**
 * 将界面输入的启动命令拆分为参数列表，避免经过 shell 执行用户输入。
 */
public final class CommandUtils {

    private CommandUtils() {
    }

    public static List<String> parse(String command) {
        List<String> args = new ArrayList<String>();
        if (command == null || command.trim().isEmpty()) {
            return args;
        }
        StringBuilder current = new StringBuilder();
        char quote = 0;
        boolean escape = false;
        for (int i = 0; i < command.length(); i++) {
            char c = command.charAt(i);
            if (escape) {
                current.append(c);
                escape = false;
                continue;
            }
            if (c == '\\') {
                escape = true;
                continue;
            }
            if (quote != 0) {
                if (c == quote) {
                    quote = 0;
                } else {
                    current.append(c);
                }
                continue;
            }
            if (c == '\'' || c == '"') {
                quote = c;
                continue;
            }
            if (Character.isWhitespace(c)) {
                if (current.length() > 0) {
                    args.add(current.toString());
                    current.setLength(0);
                }
            } else {
                current.append(c);
            }
        }
        if (quote != 0) {
            throw new BusinessException("启动命令引号未闭合");
        }
        if (current.length() > 0) {
            args.add(current.toString());
        }
        return args;
    }
}
