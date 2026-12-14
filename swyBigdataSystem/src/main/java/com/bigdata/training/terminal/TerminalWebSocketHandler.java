package com.bigdata.training.terminal;

import com.bigdata.training.cluster.ClusterAccessService;
import com.bigdata.training.common.JsonUtils;
import com.bigdata.training.docker.DockerService;
import com.bigdata.training.entity.BigdataCluster;
import com.bigdata.training.entity.BigdataClusterNode;
import com.bigdata.training.mapper.BigdataClusterMapper;
import com.bigdata.training.mapper.BigdataClusterNodeMapper;
import com.bigdata.training.security.LoginUser;
import com.bigdata.training.security.UserDetailsServiceImpl;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.github.dockerjava.api.command.InspectContainerResponse;
import com.github.dockerjava.core.command.ExecStartResultCallback;
import com.github.dockerjava.api.model.Frame;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import java.io.PipedInputStream;
import java.io.PipedOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.Map;

@Component
public class TerminalWebSocketHandler extends TextWebSocketHandler {

    private static final Logger log = LoggerFactory.getLogger(TerminalWebSocketHandler.class);
    private static final int MAX_INPUT_LENGTH = 128 * 1024;

    private final DockerService dockerService;
    private final ClusterAccessService accessService;
    private final BigdataClusterNodeMapper nodeMapper;
    private final BigdataClusterMapper clusterMapper;
    private final UserDetailsServiceImpl userDetailsService;
    private final TerminalSessionManager sessionManager;
    private final ThreadPoolTaskExecutor terminalExecutor;

    public TerminalWebSocketHandler(DockerService dockerService, ClusterAccessService accessService,
                                    BigdataClusterNodeMapper nodeMapper, BigdataClusterMapper clusterMapper,
                                    UserDetailsServiceImpl userDetailsService,
                                    TerminalSessionManager sessionManager,
                                    @Qualifier("terminalExecutor") ThreadPoolTaskExecutor terminalExecutor) {
        this.dockerService = dockerService;
        this.accessService = accessService;
        this.nodeMapper = nodeMapper;
        this.clusterMapper = clusterMapper;
        this.userDetailsService = userDetailsService;
        this.sessionManager = sessionManager;
        this.terminalExecutor = terminalExecutor;
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession session) {
        Long userId = (Long) session.getAttributes().get("userId");
        Long nodeId = (Long) session.getAttributes().get("nodeId");
        Long clusterId = (Long) session.getAttributes().get("clusterId");
        if (userId == null || nodeId == null || clusterId == null) {
            sendErrorAndClose(session, "终端票据无效");
            return;
        }
        if (sessionManager.totalCount() >= 50) {
            sendErrorAndClose(session, "平台终端会话数已达上限");
            return;
        }
        try {
            LoginUser user = userDetailsService.loadById(userId);
            if (!user.isEnabled()) {
                sendErrorAndClose(session, "账号已被禁用");
                return;
            }
            BigdataCluster cluster = accessService.requireView(clusterId, user);
            BigdataClusterNode node = accessService.requireNode(clusterId, nodeId);
            if (!StringUtils.hasText(node.getContainerId())) {
                sendErrorAndClose(session, "节点没有关联容器");
                return;
            }
            InspectContainerResponse inspect = dockerService.inspectContainer(node.getContainerId());
            if (inspect.getState() == null || !Boolean.TRUE.equals(inspect.getState().getRunning())) {
                sendErrorAndClose(session, "节点容器未运行，请先启动集群");
                return;
            }
            String shell = dockerService.detectShell(node.getContainerId());
            String execId = dockerService.createExec(node.getContainerId(), true,
                    Collections.singletonList(shell));

            PipedOutputStream stdin = new PipedOutputStream();
            PipedInputStream stdinStream = new PipedInputStream(stdin, 16 * 1024);

            TerminalSessionManager.TerminalSession terminalSession = new TerminalSessionManager.TerminalSession();
            terminalSession.setId(session.getId());
            terminalSession.setUserId(user.getUserId());
            terminalSession.setUsername(user.getUsername());
            terminalSession.setClusterId(clusterId);
            terminalSession.setNodeId(nodeId);
            terminalSession.setNodeName(node.getNodeName());
            terminalSession.setExecId(execId);
            terminalSession.setWs(session);
            terminalSession.setStdin(stdin);
            terminalSession.setCreatedAt(System.currentTimeMillis());
            terminalSession.setLastActive(System.currentTimeMillis());
            terminalSession.setClosed(false);
            sessionManager.register(terminalSession);
            session.getAttributes().put("terminalSession", terminalSession);

            ExecStartResultCallback callback = new ExecStartResultCallback() {
                @Override
                public void onNext(Frame frame) {
                    if (terminalSession.isClosed() || !session.isOpen()) {
                        return;
                    }
                    terminalSession.touch();
                    String data = new String(frame.getPayload(), StandardCharsets.UTF_8);
                    ObjectNode message = JsonUtils.mapper().createObjectNode();
                    message.put("type", "output");
                    message.put("data", data);
                    sendText(session, message.toString());
                }

                @Override
                public void onComplete() {
                    completeTerminal(terminalSession, "远程 shell 已退出");
                    super.onComplete();
                }

                @Override
                public void onError(Throwable throwable) {
                    log.debug("终端执行流错误: {}", throwable.getMessage());
                    completeTerminal(terminalSession, "终端连接已断开: " + throwable.getMessage());
                    super.onError(throwable);
                }
            };

            terminalExecutor.execute(() -> {
                try {
                    dockerService.startExec(execId, stdinStream, callback);
                    callback.awaitCompletion();
                } catch (Exception e) {
                    log.debug("终端执行线程结束: {}", e.getMessage());
                    completeTerminal(terminalSession, "终端执行失败: " + e.getMessage());
                }
            });

            ObjectNode ready = JsonUtils.mapper().createObjectNode();
            ready.put("type", "ready");
            ready.put("sessionId", session.getId());
            ready.put("shell", shell);
            ready.put("node", node.getNodeName());
            ready.put("cluster", cluster.getClusterName());
            sendText(session, ready.toString());
            dockerService.resizeExec(execId, 120, 32);
        } catch (Exception e) {
            log.info("终端建立失败: {}", e.getMessage());
            sendErrorAndClose(session, e.getMessage() == null ? "终端建立失败" : e.getMessage());
        }
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) {
        TerminalSessionManager.TerminalSession terminalSession =
                (TerminalSessionManager.TerminalSession) session.getAttributes().get("terminalSession");
        if (terminalSession == null || terminalSession.isClosed()) {
            sendErrorAndClose(session, "终端会话已失效");
            return;
        }
        if (message.getPayloadLength() > MAX_INPUT_LENGTH) {
            sendErrorAndClose(session, "终端输入过长");
            return;
        }
        terminalSession.touch();
        try {
            JsonNode node = JsonUtils.mapper().readTree(message.getPayload());
            String type = node.path("type").asText("");
            if ("input".equals(type)) {
                String data = node.path("data").asText("");
                if (!data.isEmpty()) {
                    terminalSession.getStdin().write(data.getBytes(StandardCharsets.UTF_8));
                    terminalSession.getStdin().flush();
                }
            } else if ("resize".equals(type)) {
                int cols = node.path("cols").asInt(120);
                int rows = node.path("rows").asInt(32);
                dockerService.resizeExec(terminalSession.getExecId(), cols, rows);
            } else if ("ping".equals(type)) {
                ObjectNode pong = JsonUtils.mapper().createObjectNode();
                pong.put("type", "pong");
                pong.put("time", System.currentTimeMillis());
                sendText(session, pong.toString());
            }
        } catch (Exception e) {
            log.debug("处理终端消息失败: {}", e.getMessage());
        }
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        TerminalSessionManager.TerminalSession terminalSession =
                (TerminalSessionManager.TerminalSession) session.getAttributes().get("terminalSession");
        if (terminalSession != null) {
            sessionManager.remove(terminalSession.getId());
        }
    }

    @Override
    public void handleTransportError(WebSocketSession session, Throwable exception) {
        log.debug("终端 WebSocket 传输错误: {}", exception.getMessage());
        TerminalSessionManager.TerminalSession terminalSession =
                (TerminalSessionManager.TerminalSession) session.getAttributes().get("terminalSession");
        if (terminalSession != null) {
            sessionManager.remove(terminalSession.getId());
        }
        try {
            if (session.isOpen()) {
                session.close(CloseStatus.SERVER_ERROR);
            }
        } catch (Exception ignored) {
            // 忽略
        }
    }

    private void completeTerminal(TerminalSessionManager.TerminalSession terminalSession, String message) {
        if (terminalSession.isClosed()) {
            return;
        }
        ObjectNode exit = JsonUtils.mapper().createObjectNode();
        exit.put("type", "exit");
        exit.put("message", message == null ? "终端已退出" : message);
        sendText(terminalSession.getWs(), exit.toString());
        sessionManager.remove(terminalSession.getId());
    }

    private void sendErrorAndClose(WebSocketSession session, String message) {
        ObjectNode error = JsonUtils.mapper().createObjectNode();
        error.put("type", "error");
        error.put("message", message == null ? "终端连接失败" : message);
        sendText(session, error.toString());
        try {
            if (session.isOpen()) {
                session.close(CloseStatus.NORMAL.withReason("terminal error"));
            }
        } catch (Exception ignored) {
            // 忽略
        }
    }

    private void sendText(WebSocketSession session, String text) {
        if (session == null || !session.isOpen()) {
            return;
        }
        try {
            synchronized (session) {
                if (session.isOpen()) {
                    session.sendMessage(new TextMessage(text));
                }
            }
        } catch (Exception e) {
            log.debug("发送终端消息失败: {}", e.getMessage());
        }
    }
}
