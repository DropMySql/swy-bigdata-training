package com.bigdata.training.terminal;

import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.server.HandshakeInterceptor;
import org.springframework.web.util.UriComponentsBuilder;

import java.util.Map;

@Component
public class TerminalHandshakeInterceptor implements HandshakeInterceptor {

    private final TerminalTicketService ticketService;

    public TerminalHandshakeInterceptor(TerminalTicketService ticketService) {
        this.ticketService = ticketService;
    }

    @Override
    public boolean beforeHandshake(ServerHttpRequest request, ServerHttpResponse response,
                                   WebSocketHandler wsHandler, Map<String, Object> attributes) {
        String ticketValue = UriComponentsBuilder.fromUri(request.getURI()).build()
                .getQueryParams().getFirst("ticket");
        TerminalTicketService.Ticket ticket = ticketService.consume(ticketValue);
        if (ticket == null) {
            return false;
        }
        attributes.put("ticket", ticket);
        attributes.put("userId", ticket.getUserId());
        attributes.put("nodeId", ticket.getNodeId());
        attributes.put("clusterId", ticket.getClusterId());
        return true;
    }

    @Override
    public void afterHandshake(ServerHttpRequest request, ServerHttpResponse response,
                               WebSocketHandler wsHandler, Exception exception) {
        // 无需处理
    }
}
