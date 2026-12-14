package com.bigdata.training.controller;

import com.bigdata.training.cluster.ClusterService;
import com.bigdata.training.common.PageResult;
import com.bigdata.training.common.Result;
import com.bigdata.training.dto.ClusterCreateRequest;
import com.bigdata.training.dto.ClusterUpdateRequest;
import com.bigdata.training.log.OpLog;
import com.bigdata.training.vo.ClusterDetailVO;
import com.bigdata.training.vo.ClusterEnvironmentVO;
import com.bigdata.training.vo.ClusterVO;
import com.bigdata.training.vo.ContainerStatsVO;
import com.bigdata.training.vo.NetworkInfoVO;
import com.bigdata.training.vo.NodeVO;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.validation.Valid;
import java.util.List;

@RestController
@RequestMapping("/api/clusters")
public class ClusterController {

    private final ClusterService clusterService;

    public ClusterController(ClusterService clusterService) {
        this.clusterService = clusterService;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN','TEACHER','STUDENT')")
    public Result<PageResult<ClusterVO>> page(@RequestParam(required = false) Long page,
                                               @RequestParam(required = false) Long size,
                                               @RequestParam(required = false) String keyword,
                                               @RequestParam(required = false) String status) {
        return Result.success(clusterService.page(page, size, keyword, status));
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN','TEACHER')")
    @OpLog(module = "集群", action = "创建集群")
    public Result<ClusterDetailVO> create(@Valid @RequestBody ClusterCreateRequest request) {
        return Result.success("集群创建成功", clusterService.create(request));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','TEACHER','STUDENT')")
    public Result<ClusterDetailVO> detail(@PathVariable Long id) {
        return Result.success(clusterService.detail(id));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','TEACHER')")
    @OpLog(module = "集群", action = "修改集群")
    public Result<ClusterDetailVO> update(@PathVariable Long id, @Valid @RequestBody ClusterUpdateRequest request) {
        return Result.success("集群已更新", clusterService.update(id, request));
    }

    @PostMapping("/{id}/start")
    @PreAuthorize("hasAnyRole('ADMIN','TEACHER')")
    @OpLog(module = "集群", action = "启动集群")
    public Result<ClusterDetailVO> start(@PathVariable Long id) {
        return Result.success("集群已启动", clusterService.start(id));
    }

    @PostMapping("/{id}/stop")
    @PreAuthorize("hasAnyRole('ADMIN','TEACHER')")
    @OpLog(module = "集群", action = "停止集群")
    public Result<ClusterDetailVO> stop(@PathVariable Long id) {
        return Result.success("集群已停止", clusterService.stop(id));
    }

    @PostMapping("/{id}/restart")
    @PreAuthorize("hasAnyRole('ADMIN','TEACHER')")
    @OpLog(module = "集群", action = "重启集群")
    public Result<ClusterDetailVO> restart(@PathVariable Long id) {
        return Result.success("集群已重启", clusterService.restart(id));
    }

    @PostMapping("/{id}/refresh")
    @PreAuthorize("hasAnyRole('ADMIN','TEACHER','STUDENT')")
    public Result<ClusterDetailVO> refresh(@PathVariable Long id) {
        return Result.success(clusterService.refresh(id));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','TEACHER')")
    @OpLog(module = "集群", action = "删除集群")
    public Result<Void> delete(@PathVariable Long id) {
        clusterService.delete(id);
        return Result.success();
    }

    @GetMapping("/{id}/nodes")
    @PreAuthorize("hasAnyRole('ADMIN','TEACHER','STUDENT')")
    public Result<List<NodeVO>> nodes(@PathVariable Long id) {
        return Result.success(clusterService.nodes(id));
    }

    @GetMapping("/{id}/nodes/{nodeId}/logs")
    @PreAuthorize("hasAnyRole('ADMIN','TEACHER','STUDENT')")
    public Result<String> nodeLogs(@PathVariable Long id, @PathVariable Long nodeId,
                                   @RequestParam(defaultValue = "200") int tail) {
        return Result.success(clusterService.nodeLogs(id, nodeId, tail));
    }

    @GetMapping("/{id}/nodes/{nodeId}/stats")
    @PreAuthorize("hasAnyRole('ADMIN','TEACHER','STUDENT')")
    public Result<ContainerStatsVO> nodeStats(@PathVariable Long id, @PathVariable Long nodeId) {
        return Result.success(clusterService.nodeStats(id, nodeId));
    }

    @GetMapping("/{id}/nodes/{nodeId}/network")
    @PreAuthorize("hasAnyRole('ADMIN','TEACHER','STUDENT')")
    public Result<NetworkInfoVO> nodeNetwork(@PathVariable Long id, @PathVariable Long nodeId) {
        return Result.success(clusterService.nodeNetwork(id, nodeId));
    }

    @GetMapping("/{id}/environment-check")
    @PreAuthorize("hasAnyRole('ADMIN','TEACHER','STUDENT')")
    public Result<ClusterEnvironmentVO> environmentCheck(@PathVariable Long id) {
        return Result.success(clusterService.environmentCheck(id));
    }

    @GetMapping("/{id}/nodes/{nodeId}/environment-check")
    @PreAuthorize("hasAnyRole('ADMIN','TEACHER','STUDENT')")
    public Result<com.bigdata.training.vo.EnvironmentCheckVO> nodeEnvironment(@PathVariable Long id,
                                                                              @PathVariable Long nodeId) {
        return Result.success(clusterService.nodeEnvironment(id, nodeId));
    }
}
