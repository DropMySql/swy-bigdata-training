package com.bigdata.training.vo;

import lombok.Data;

import java.util.List;

@Data
public class NetworkInfoVO {
    private Long nodeId;
    private String nodeName;
    private String containerId;
    private String networkName;
    private String networkId;
    private String ipAddress;
    private String gateway;
    private String macAddress;
    private List<String> aliases;
    private List<NetworkPeerVO> peers;

    @Data
    public static class NetworkPeerVO {
        private Long nodeId;
        private String nodeName;
        private String ipAddress;
        private String hostname;
    }
}
