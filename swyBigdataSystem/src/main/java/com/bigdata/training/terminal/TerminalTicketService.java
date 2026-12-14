package com.bigdata.training.terminal;

import com.bigdata.training.common.AppProperties;
import lombok.Data;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 一次性终端票据：浏览器先用 JWT 换取短期票据，再建立 WebSocket，
 * 避免把长期 JWT 暴露在 WebSocket URL / 代理日志中。
 */
@Service
public class TerminalTicketService {

    private final AppProperties properties;
    private final Map<String, Ticket> tickets = new ConcurrentHashMap<String, Ticket>();

    public TerminalTicketService(AppProperties properties) {
        this.properties = properties;
    }

    public Ticket create(Long userId, Long nodeId, Long clusterId, String nodeName, String clusterName) {
        Ticket ticket = new Ticket();
        ticket.setToken(UUID.randomUUID().toString().replace("-", ""));
        ticket.setUserId(userId);
        ticket.setNodeId(nodeId);
        ticket.setClusterId(clusterId);
        ticket.setNodeName(nodeName);
        ticket.setClusterName(clusterName);
        ticket.setExpiresAt(System.currentTimeMillis() + properties.getTerminal().getTicketTtlSeconds() * 1000L);
        tickets.put(ticket.getToken(), ticket);
        return ticket;
    }

    public Ticket consume(String token) {
        if (token == null) {
            return null;
        }
        Ticket ticket = tickets.remove(token);
        if (ticket == null || ticket.getExpiresAt() < System.currentTimeMillis()) {
            return null;
        }
        return ticket;
    }

    @Scheduled(fixedDelay = 60000)
    public void cleanup() {
        long now = System.currentTimeMillis();
        for (Map.Entry<String, Ticket> entry : tickets.entrySet()) {
            if (entry.getValue().getExpiresAt() < now) {
                tickets.remove(entry.getKey());
            }
        }
    }

    @Data
    public static class Ticket {
        private String token;
        private Long userId;
        private Long nodeId;
        private Long clusterId;
        private String nodeName;
        private String clusterName;
        private long expiresAt;
    }
}
