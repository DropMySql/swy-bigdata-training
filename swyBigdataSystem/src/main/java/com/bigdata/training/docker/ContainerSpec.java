package com.bigdata.training.docker;

import lombok.Data;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Data
public class ContainerSpec {

    private String name;
    private String image;
    private String hostname;
    private String networkName;
    private List<String> aliases = new ArrayList<String>();
    private List<String> env = new ArrayList<String>();
    private Map<String, String> labels = new HashMap<String, String>();
    private List<PortMapping> ports = new ArrayList<PortMapping>();
    private List<VolumeMapping> volumes = new ArrayList<VolumeMapping>();
    private double cpu = 1.0;
    private int memoryMb = 1024;
    private Integer diskGb;
    private String startupCommand;
    private boolean tty = false;
    private boolean stdinOpen = false;
    private boolean autoRemove = false;
    private List<String> securityOpts = new ArrayList<String>();

    @Data
    public static class PortMapping {
        private int containerPort;
        private Integer hostPort;
        private String protocol = "tcp";

        public PortMapping() {
        }

        public PortMapping(int containerPort, Integer hostPort) {
            this.containerPort = containerPort;
            this.hostPort = hostPort;
        }
    }

    @Data
    public static class VolumeMapping {
        private String volumeName;
        private String containerPath;
        private boolean readOnly;

        public VolumeMapping() {
        }

        public VolumeMapping(String volumeName, String containerPath, boolean readOnly) {
            this.volumeName = volumeName;
            this.containerPath = containerPath;
            this.readOnly = readOnly;
        }
    }
}
