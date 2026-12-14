package com.bigdata.training.terminal;

import com.bigdata.training.common.AppProperties;
import com.bigdata.training.common.BusinessException;
import com.bigdata.training.common.Constants;
import com.bigdata.training.system.SysConfigService;
import lombok.Data;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

import java.io.PipedOutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class TerminalSessionManager {

    private static final Logger log = LoggerFactory.getLogger(TerminalSessionManager.class);

    private final AppProperties properties;
    private final SysConfigService configService;
    private final Map<String, TerminalSession> sessions = new ConcurrentHashMap<String, TerminalSession>();

    public TerminalSessionManager(AppProperties properties, SysConfigService configService) {
        this.properties = properties;
        this.configService = configService;
    }

    public synchronized void register(TerminalSession session) {
        int maxTotal = properties.getTerminal().getMaxTotalSessions();
        if (sessions.size() >= maxTotal) {
            throw new BusinessException("平台终端会话数已达上限，请稍后重试");
        }
        int maxPerUser = configService.getInt(Constants.CONFIG_TERMINAL_MAX_PER_USER,
                properties.getTerminal().getMaxSessionsPerUser());
        if (userCount(session.getUserId()) >= maxPerUser) {
            throw new BusinessException("当前账号的终端会话数已达上限（" + maxPerUser + " 个）");
        }
        sessions.put(session.getId(), session);
        log.info("终端会话已建立 user={}, node={}, session={}", session.getUsername(),
                session.getNodeName(), session.getId());
    }

    public void remove(String sessionId) {
        TerminalSession session = sessions.remove(sessionId);
        if (session != null) {
            session.closeQuietly();
            log.info("终端会话已关闭 session={}", sessionId);
        }
    }

    public TerminalSession get(String sessionId) {
        return sessions.get(sessionId);
    }

    public int userCount(Long userId) {
        int count = 0;
        for (TerminalSession session : sessions.values()) {
            if (userId.equals(session.getUserId())) {
                count++;
            }
        }
        return count;
    }

    public int totalCount() {
        return sessions.size();
    }

    @Scheduled(fixedDelay = 30000)
    public void cleanupTimeoutSessions() {
        long now = System.currentTimeMillis();
        int idleMinutes = configService.getInt(Constants.CONFIG_TERMINAL_IDLE,
                properties.getTerminal().getIdleMinutes());
        long idleMillis = idleMinutes * 60_000L;
        long maxMillis = properties.getTerminal().getMaxDurationMinutes() * 60_000L;
        List<TerminalSession> expired = new ArrayList<TerminalSession>();
        for (TerminalSession session : sessions.values()) {
            if (session.isClosed()) {
                sessions.remove(session.getId());
                continue;
            }
            boolean idle = now - session.getLastActive() > idleMillis;
            boolean tooLong = now - session.getCreatedAt() > maxMillis;
            if (idle || tooLong) {
                expired.add(session);
            }
        }
        for (TerminalSession session : expired) {
            try {
                session.getWs().sendMessage(new TextMessage(
                        "{\"type\":\"timeout\",\"message\":\"终端会话已超时，请重新连接\"}"));
            } catch (Exception ignored) {
                // 忽略
            }
            sessions.remove(session.getId());
            session.closeQuietly();
        }
        if (!expired.isEmpty()) {
            log.info("清理超时终端会话 {} 个", expired.size());
        }
    }

    public void closeAll() {
        for (TerminalSession session : sessions.values()) {
            session.closeQuietly();
        }
        sessions.clear();
    }

    @Data
    public static class TerminalSession {
        private String id;
        private Long userId;
        private String username;
        private Long clusterId;
        private Long nodeId;
        private String nodeName;
        private String execId;
        private WebSocketSession ws;
        private PipedOutputStream stdin;
        private long createdAt;
        private long lastActive;
        private volatile boolean closed;

        public synchronized void closeQuietly() {
            if (closed) {
                return;
            }
            closed = true;
            try {
                if (stdin != null) {
                    stdin.close();
                }
            } catch (Exception ignored) {
                // 忽略
            }
            try {
                if (ws != null && ws.isOpen()) {
                    ws.close(CloseStatus.NORMAL.withReason("terminal closed"));
                }
            } catch (Exception ignored) {
                // 忽略
            }
        }

        public void touch() {
            this.lastActive = System.currentTimeMillis();
        }
    }
}
