package com.bigdata.training.cluster;

import com.bigdata.training.common.BusinessException;
import com.bigdata.training.common.Constants;
import com.bigdata.training.entity.BigdataCluster;
import com.bigdata.training.entity.BigdataClusterNode;
import com.bigdata.training.mapper.BigdataClusterMapper;
import com.bigdata.training.mapper.BigdataClusterNodeMapper;
import com.bigdata.training.mapper.BigdataTaskUserMapper;
import com.bigdata.training.security.LoginUser;
import org.springframework.stereotype.Service;

@Service
public class ClusterAccessService {

    private final BigdataClusterMapper clusterMapper;
    private final BigdataClusterNodeMapper nodeMapper;
    private final BigdataTaskUserMapper taskUserMapper;

    public ClusterAccessService(BigdataClusterMapper clusterMapper, BigdataClusterNodeMapper nodeMapper,
                                BigdataTaskUserMapper taskUserMapper) {
        this.clusterMapper = clusterMapper;
        this.nodeMapper = nodeMapper;
        this.taskUserMapper = taskUserMapper;
    }

    public BigdataCluster requireCluster(Long clusterId) {
        BigdataCluster cluster = clusterMapper.selectById(clusterId);
        if (cluster == null) {
            throw BusinessException.notFound("实训集群不存在");
        }
        return cluster;
    }

    public BigdataClusterNode requireNode(Long clusterId, Long nodeId) {
        BigdataClusterNode node = nodeMapper.selectById(nodeId);
        if (node == null || !clusterId.equals(node.getClusterId())) {
            throw BusinessException.notFound("集群节点不存在");
        }
        return node;
    }

    public boolean canView(LoginUser user, BigdataCluster cluster) {
        if (user == null) {
            return false;
        }
        if (user.hasRole(Constants.ROLE_ADMIN)) {
            return true;
        }
        if (user.hasRole(Constants.ROLE_TEACHER) && user.getUserId().equals(cluster.getOwnerId())) {
            return true;
        }
        return user.hasRole(Constants.ROLE_STUDENT)
                && taskUserMapper.countActiveClusterAccess(user.getUserId(), cluster.getId()) > 0;
    }

    public boolean canManage(LoginUser user, BigdataCluster cluster) {
        if (user == null) {
            return false;
        }
        if (user.hasRole(Constants.ROLE_ADMIN)) {
            return true;
        }
        return user.hasRole(Constants.ROLE_TEACHER) && user.getUserId().equals(cluster.getOwnerId());
    }

    public BigdataCluster requireView(Long clusterId, LoginUser user) {
        BigdataCluster cluster = requireCluster(clusterId);
        if (!canView(user, cluster)) {
            throw BusinessException.forbidden("无权访问该实训集群");
        }
        return cluster;
    }

    public BigdataCluster requireManage(Long clusterId, LoginUser user) {
        BigdataCluster cluster = requireCluster(clusterId);
        if (!canManage(user, cluster)) {
            throw BusinessException.forbidden("无权管理该实训集群");
        }
        return cluster;
    }

    public BigdataClusterNode requireNodeView(Long clusterId, Long nodeId, LoginUser user) {
        BigdataCluster cluster = requireView(clusterId, user);
        BigdataClusterNode node = requireNode(clusterId, nodeId);
        return node;
    }
}
