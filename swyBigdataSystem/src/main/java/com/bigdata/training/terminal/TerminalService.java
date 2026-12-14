package com.bigdata.training.terminal;

import com.bigdata.training.cluster.ClusterAccessService;
import com.bigdata.training.common.BusinessException;
import com.bigdata.training.common.Constants;
import com.bigdata.training.docker.DockerService;
import com.bigdata.training.entity.BigdataCluster;
import com.bigdata.training.entity.BigdataClusterNode;
import com.bigdata.training.mapper.BigdataClusterMapper;
import com.bigdata.training.mapper.BigdataClusterNodeMapper;
import com.bigdata.training.security.LoginUser;
import com.bigdata.training.vo.TerminalNodeVO;
import com.bigdata.training.vo.TicketVO;
import com.github.dockerjava.api.command.InspectContainerResponse;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

@Service
public class TerminalService {

    private final BigdataClusterMapper clusterMapper;
    private final BigdataClusterNodeMapper nodeMapper;
    private final ClusterAccessService accessService;
    private final DockerService dockerService;
    private final TerminalTicketService ticketService;

    public TerminalService(BigdataClusterMapper clusterMapper, BigdataClusterNodeMapper nodeMapper,
                           ClusterAccessService accessService, DockerService dockerService,
                           TerminalTicketService ticketService) {
        this.clusterMapper = clusterMapper;
        this.nodeMapper = nodeMapper;
        this.accessService = accessService;
        this.dockerService = dockerService;
        this.ticketService = ticketService;
    }

    public List<TerminalNodeVO> accessibleNodes(LoginUser user) {
        List<BigdataCluster> clusters = accessibleClusters(user);
        List<TerminalNodeVO> result = new ArrayList<TerminalNodeVO>();
        for (BigdataCluster cluster : clusters) {
            for (BigdataClusterNode node : nodeMapper.selectByClusterId(cluster.getId())) {
                TerminalNodeVO vo = new TerminalNodeVO();
                vo.setNodeId(node.getId());
                vo.setClusterId(cluster.getId());
                vo.setNodeName(node.getNodeName());
                vo.setClusterName(cluster.getClusterName());
                vo.setClusterMode(cluster.getMode());
                vo.setRole(node.getRole());
                vo.setStatus(node.getStatus());
                vo.setContainerId(node.getContainerId());
                vo.setImage(node.getImageName() + ":" + node.getImageTag());
                boolean running = isRunning(node.getContainerId());
                vo.setLiveStatus(running ? Constants.STATUS_RUNNING : node.getStatus());
                vo.setTerminalAllowed(running);
                result.add(vo);
            }
        }
        result.sort(Comparator.comparing(TerminalNodeVO::getClusterId).reversed()
                .thenComparing(TerminalNodeVO::getNodeName));
        return result;
    }

    public TicketVO ticket(LoginUser user, Long nodeId) {
        BigdataClusterNode node = nodeMapper.selectById(nodeId);
        if (node == null) {
            throw BusinessException.notFound("节点不存在");
        }
        BigdataCluster cluster = accessService.requireView(node.getClusterId(), user);
        if (!StringUtils.hasText(node.getContainerId())) {
            throw BusinessException.conflict("节点没有关联容器，无法打开终端");
        }
        if (!isRunning(node.getContainerId())) {
            throw BusinessException.conflict("节点容器未运行，请先启动集群");
        }
        TerminalTicketService.Ticket ticket = ticketService.create(user.getUserId(), node.getId(),
                cluster.getId(), node.getNodeName(), cluster.getClusterName());
        TicketVO vo = new TicketVO();
        vo.setTicket(ticket.getToken());
        vo.setExpiresIn(60);
        vo.setWsPath("/ws/terminal");
        vo.setNodeName(node.getNodeName());
        vo.setClusterName(cluster.getClusterName());
        return vo;
    }

    private List<BigdataCluster> accessibleClusters(LoginUser user) {
        com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<BigdataCluster> wrapper =
                new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<BigdataCluster>();
        wrapper.ne(BigdataCluster::getStatus, Constants.STATUS_DELETED);
        if (user.hasRole(Constants.ROLE_ADMIN)) {
            // 管理员可访问全部
        } else if (user.hasRole(Constants.ROLE_TEACHER)) {
            wrapper.eq(BigdataCluster::getOwnerId, user.getUserId());
        } else {
            wrapper.inSql(BigdataCluster::getId,
                    "SELECT t.cluster_id FROM bigdata_task t JOIN bigdata_task_user tu ON tu.task_id = t.id " +
                            "WHERE t.deleted = 0 AND tu.deleted = 0 AND t.status = 'RUNNING' AND tu.user_id = "
                            + user.getUserId());
        }
        wrapper.orderByDesc(BigdataCluster::getCreateTime);
        List<BigdataCluster> clusters = clusterMapper.selectList(wrapper);
        return clusters == null ? Collections.<BigdataCluster>emptyList() : clusters;
    }

    private boolean isRunning(String containerId) {
        if (!StringUtils.hasText(containerId)) {
            return false;
        }
        try {
            InspectContainerResponse inspect = dockerService.inspectContainer(containerId);
            return inspect.getState() != null && Boolean.TRUE.equals(inspect.getState().getRunning());
        } catch (Exception e) {
            return false;
        }
    }
}
