package com.bigdata.training.monitor;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.bigdata.training.common.Constants;
import com.bigdata.training.common.SecurityUtils;
import com.bigdata.training.docker.DockerService;
import com.bigdata.training.entity.BigdataCluster;
import com.bigdata.training.entity.BigdataTask;
import com.bigdata.training.mapper.BigdataClusterMapper;
import com.bigdata.training.mapper.BigdataTaskMapper;
import com.bigdata.training.security.LoginUser;
import com.bigdata.training.vo.DashboardVO;
import com.bigdata.training.vo.DockerInfoVO;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

@Service
public class DashboardService {

    private final DockerService dockerService;
    private final BigdataClusterMapper clusterMapper;
    private final BigdataTaskMapper taskMapper;
    private final HostMetrics hostMetrics;

    public DashboardService(DockerService dockerService, BigdataClusterMapper clusterMapper,
                            BigdataTaskMapper taskMapper, HostMetrics hostMetrics) {
        this.dockerService = dockerService;
        this.clusterMapper = clusterMapper;
        this.taskMapper = taskMapper;
        this.hostMetrics = hostMetrics;
    }

    public DashboardVO dashboard() {
        LoginUser user = SecurityUtils.currentUser();
        DashboardVO vo = new DashboardVO();
        DockerInfoVO docker = dockerService.info();
        vo.setDockerConnected(docker.isConnected());
        vo.setDockerMessage(docker.getError());
        vo.setDockerVersion(docker.getDockerVersion());
        vo.setImageCount(docker.getImages());
        vo.setContainerTotal(docker.getContainers());
        vo.setContainerRunning(docker.getContainersRunning());

        LambdaQueryWrapper<BigdataCluster> clusterWrapper = new LambdaQueryWrapper<BigdataCluster>();
        LambdaQueryWrapper<BigdataTask> taskWrapper = new LambdaQueryWrapper<BigdataTask>();
        if (!user.hasRole(Constants.ROLE_ADMIN)) {
            if (user.hasRole(Constants.ROLE_TEACHER)) {
                clusterWrapper.eq(BigdataCluster::getOwnerId, user.getUserId());
                taskWrapper.eq(BigdataTask::getCreatorId, user.getUserId());
            } else {
                clusterWrapper.inSql(BigdataCluster::getId,
                        "SELECT t.cluster_id FROM bigdata_task t JOIN bigdata_task_user tu ON tu.task_id = t.id " +
                                "WHERE t.deleted = 0 AND tu.deleted = 0 AND t.status = 'RUNNING' AND tu.user_id = "
                                + user.getUserId());
                taskWrapper.inSql(BigdataTask::getId,
                        "SELECT tu.task_id FROM bigdata_task_user tu WHERE tu.deleted = 0 AND tu.user_id = "
                                + user.getUserId());
            }
        }
        Long clusterCount = clusterMapper.selectCount(clusterWrapper);
        Long taskCount = taskMapper.selectCount(taskWrapper);
        vo.setClusterCount(clusterCount == null ? 0 : clusterCount);
        vo.setTaskCount(taskCount == null ? 0 : taskCount);

        LambdaQueryWrapper<BigdataCluster> runningClusterWrapper = clusterWrapper.clone();
        runningClusterWrapper.eq(BigdataCluster::getStatus, Constants.STATUS_RUNNING);
        Long runningClusters = clusterMapper.selectCount(runningClusterWrapper);
        vo.setClusterRunning(runningClusters == null ? 0 : runningClusters);

        LambdaQueryWrapper<BigdataTask> runningTaskWrapper = taskWrapper.clone();
        runningTaskWrapper.eq(BigdataTask::getStatus, Constants.TASK_RUNNING);
        Long runningTasks = taskMapper.selectCount(runningTaskWrapper);
        vo.setTaskRunning(runningTasks == null ? 0 : runningTasks);

        vo.setCpuUsage(hostMetrics.cpuUsage());
        long total = hostMetrics.totalMemory();
        long free = hostMetrics.freeMemory();
        long used = Math.max(0, total - free);
        vo.setMemoryTotalMb(total / (1024 * 1024));
        vo.setMemoryUsedMb(used / (1024 * 1024));
        vo.setMemoryUsage(total > 0 ? hostMetrics.round(used * 100.0 / total) : 0);

        long diskTotal = hostMetrics.diskTotal();
        long diskUsable = hostMetrics.diskUsable();
        long diskUsed = Math.max(0, diskTotal - diskUsable);
        vo.setDiskTotalGb(diskTotal / (1024L * 1024L * 1024L));
        vo.setDiskUsedGb(diskUsed / (1024L * 1024L * 1024L));
        vo.setDiskUsage(diskTotal > 0 ? hostMetrics.round(diskUsed * 100.0 / diskTotal) : 0);
        vo.setHostOs(hostMetrics.osName());
        vo.setSampledAt(LocalDateTime.now());
        return vo;
    }
}
