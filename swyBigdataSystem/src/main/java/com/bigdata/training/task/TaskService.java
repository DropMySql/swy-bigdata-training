package com.bigdata.training.task;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.bigdata.training.cluster.ClusterAccessService;
import com.bigdata.training.common.BusinessException;
import com.bigdata.training.common.Constants;
import com.bigdata.training.common.PageResult;
import com.bigdata.training.common.PageUtils;
import com.bigdata.training.common.SecurityUtils;
import com.bigdata.training.common.ValidationUtils;
import com.bigdata.training.dto.TaskAssignRequest;
import com.bigdata.training.dto.TaskCreateRequest;
import com.bigdata.training.dto.TaskProgressRequest;
import com.bigdata.training.dto.TaskUpdateRequest;
import com.bigdata.training.entity.BigdataCluster;
import com.bigdata.training.entity.BigdataTask;
import com.bigdata.training.entity.BigdataTaskUser;
import com.bigdata.training.entity.SysUser;
import com.bigdata.training.mapper.BigdataClusterMapper;
import com.bigdata.training.mapper.BigdataTaskMapper;
import com.bigdata.training.mapper.BigdataTaskUserMapper;
import com.bigdata.training.mapper.SysUserMapper;
import com.bigdata.training.security.LoginUser;
import com.bigdata.training.vo.TaskDetailVO;
import com.bigdata.training.vo.TaskUserVO;
import com.bigdata.training.vo.TaskVO;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class TaskService {

    private final BigdataTaskMapper taskMapper;
    private final BigdataTaskUserMapper taskUserMapper;
    private final BigdataClusterMapper clusterMapper;
    private final SysUserMapper userMapper;
    private final ClusterAccessService clusterAccessService;

    public TaskService(BigdataTaskMapper taskMapper, BigdataTaskUserMapper taskUserMapper,
                       BigdataClusterMapper clusterMapper, SysUserMapper userMapper,
                       ClusterAccessService clusterAccessService) {
        this.taskMapper = taskMapper;
        this.taskUserMapper = taskUserMapper;
        this.clusterMapper = clusterMapper;
        this.userMapper = userMapper;
        this.clusterAccessService = clusterAccessService;
    }

    public PageResult<TaskVO> page(Long page, Long size, String keyword, String status) {
        LoginUser user = SecurityUtils.currentUser();
        long current = PageUtils.page(page);
        long pageSize = PageUtils.size(size, 10, 100);
        if (user.hasRole(Constants.ROLE_STUDENT) && !user.hasRole(Constants.ROLE_ADMIN)) {
            IPage<BigdataTask> result = taskMapper.selectStudentTaskPage(
                    new Page<BigdataTask>(current, pageSize), user.getUserId(), keyword, status);
            List<TaskVO> records = new ArrayList<TaskVO>();
            for (BigdataTask task : result.getRecords()) {
                records.add(toVO(task));
            }
            return PageResult.of(records, result.getTotal(), result.getCurrent(), result.getSize());
        }
        LambdaQueryWrapper<BigdataTask> wrapper = new LambdaQueryWrapper<BigdataTask>();
        if (user.hasRole(Constants.ROLE_TEACHER) && !user.hasRole(Constants.ROLE_ADMIN)) {
            wrapper.eq(BigdataTask::getCreatorId, user.getUserId());
        }
        if (StringUtils.hasText(keyword)) {
            String value = keyword.trim();
            wrapper.and(w -> w.like(BigdataTask::getTaskName, value)
                    .or().like(BigdataTask::getTaskType, value)
                    .or().like(BigdataTask::getCreatorName, value));
        }
        if (StringUtils.hasText(status)) {
            wrapper.eq(BigdataTask::getStatus, status.trim());
        }
        wrapper.orderByDesc(BigdataTask::getCreateTime);
        Page<BigdataTask> result = taskMapper.selectPage(new Page<BigdataTask>(current, pageSize), wrapper);
        List<TaskVO> records = new ArrayList<TaskVO>();
        for (BigdataTask task : result.getRecords()) {
            records.add(toVO(task));
        }
        return PageResult.of(records, result.getTotal(), result.getCurrent(), result.getSize());
    }

    public TaskDetailVO detail(Long id) {
        LoginUser user = SecurityUtils.currentUser();
        BigdataTask task = requireView(id, user);
        TaskDetailVO vo = new TaskDetailVO();
        copy(task, vo);
        vo.setFinishedCount(taskUserMapper.countFinished(id));
        List<TaskUserVO> assignees = new ArrayList<TaskUserVO>();
        for (BigdataTaskUser relation : taskUserMapper.selectByTaskId(id)) {
            if (user.hasRole(Constants.ROLE_STUDENT) && !user.hasRole(Constants.ROLE_ADMIN)
                    && !relation.getUserId().equals(user.getUserId())) {
                continue;
            }
            TaskUserVO item = new TaskUserVO();
            item.setId(relation.getId());
            item.setUserId(relation.getUserId());
            item.setUserName(relation.getUserName());
            item.setProgress(relation.getProgress());
            item.setStatus(relation.getStatus());
            item.setAssignTime(relation.getAssignTime());
            item.setFinishTime(relation.getFinishTime());
            assignees.add(item);
        }
        vo.setAssignees(assignees);
        return vo;
    }

    @Transactional
    public TaskDetailVO create(TaskCreateRequest request) {
        LoginUser user = SecurityUtils.currentUser();
        BigdataCluster cluster = requireClusterForTask(request.getClusterId(), user);
        BigdataTask task = new BigdataTask();
        task.setTaskName(ValidationUtils.requireText(request.getTaskName(), "任务名称", 100));
        task.setTaskDesc(ValidationUtils.optionalText(request.getTaskDesc(), "任务描述", 2000));
        task.setTaskType(ValidationUtils.requireText(request.getTaskType(), "任务类型", 32));
        task.setClusterId(cluster.getId());
        task.setCreatorId(user.getUserId());
        task.setCreatorName(StringUtils.hasText(user.getRealName()) ? user.getRealName() : user.getUsername());
        task.setStatus(Constants.TASK_DRAFT);
        task.setProgress(0);
        task.setAssignCount(0);
        taskMapper.insert(task);
        return detail(task.getId());
    }

    @Transactional
    public TaskDetailVO update(Long id, TaskUpdateRequest request) {
        LoginUser user = SecurityUtils.currentUser();
        BigdataTask task = requireManage(id, user);
        BigdataCluster cluster = requireClusterForTask(request.getClusterId(), user);
        if (!cluster.getId().equals(task.getClusterId()) && task.getAssignCount() != null && task.getAssignCount() > 0) {
            throw BusinessException.conflict("任务已分配学生，不能更换关联集群；请先清空分配名单");
        }
        task.setTaskName(ValidationUtils.requireText(request.getTaskName(), "任务名称", 100));
        task.setTaskDesc(ValidationUtils.optionalText(request.getTaskDesc(), "任务描述", 2000));
        task.setTaskType(ValidationUtils.requireText(request.getTaskType(), "任务类型", 32));
        task.setClusterId(cluster.getId());
        taskMapper.updateById(task);
        return detail(id);
    }

    @Transactional
    public void delete(Long id) {
        LoginUser user = SecurityUtils.currentUser();
        BigdataTask task = requireManage(id, user);
        if (Constants.TASK_RUNNING.equals(task.getStatus())) {
            throw BusinessException.conflict("进行中的任务不能删除，请先结束任务");
        }
        taskMapper.deleteById(id);
        LambdaQueryWrapper<BigdataTaskUser> wrapper = new LambdaQueryWrapper<BigdataTaskUser>();
        wrapper.eq(BigdataTaskUser::getTaskId, id);
        taskUserMapper.delete(wrapper);
    }

    @Transactional
    public TaskDetailVO assign(Long id, TaskAssignRequest request) {
        LoginUser user = SecurityUtils.currentUser();
        BigdataTask task = requireManage(id, user);
        if (Constants.TASK_FINISHED.equals(task.getStatus())) {
            throw new BusinessException("已结束的任务不能再分配学生");
        }
        List<Long> userIds = request.getUserIds() == null ? new ArrayList<Long>() : request.getUserIds();
        Set<Long> unique = new HashSet<Long>();
        Map<Long, BigdataTaskUser> existing = new LinkedHashMap<Long, BigdataTaskUser>();
        for (BigdataTaskUser relation : taskUserMapper.selectByTaskId(id)) {
            existing.put(relation.getUserId(), relation);
        }
        LocalDateTime now = LocalDateTime.now();
        for (Long userId : userIds) {
            if (userId == null || !unique.add(userId)) {
                continue;
            }
            SysUser student = userMapper.selectById(userId);
            if (student == null || student.getStatus() == null || student.getStatus() != Constants.USER_ENABLED) {
                throw new BusinessException("学生不存在或已被禁用: " + userId);
            }
            if (userMapper.countByRole(userId, Constants.ROLE_STUDENT) == 0) {
                throw new BusinessException("用户 " + student.getUsername() + " 不是学生角色");
            }
            BigdataTaskUser old = existing.get(userId);
            int progress = old == null || old.getProgress() == null ? 0 : old.getProgress();
            String status = old == null || old.getStatus() == null ? "ASSIGNED" : old.getStatus();
            LocalDateTime assignTime = old == null || old.getAssignTime() == null ? now : old.getAssignTime();
            taskUserMapper.upsert(IdWorker.getId(), id, userId, student.getRealName() == null
                    ? student.getUsername() : student.getRealName(), assignTime, progress, status);
        }
        if (unique.isEmpty()) {
            taskUserMapper.removeAll(id);
        } else {
            taskUserMapper.removeUnassigned(id, new ArrayList<Long>(unique));
        }
        int count = taskUserMapper.selectByTaskId(id).size();
        task.setAssignCount(count);
        if (count > 0 && Constants.TASK_DRAFT.equals(task.getStatus())) {
            task.setStatus(Constants.TASK_RUNNING);
            task.setStartTime(now);
        }
        task.setProgress(taskUserMapper.avgProgress(id));
        taskMapper.updateById(task);
        return detail(id);
    }

    @Transactional
    public TaskDetailVO finish(Long id) {
        LoginUser user = SecurityUtils.currentUser();
        BigdataTask task = requireManage(id, user);
        LocalDateTime now = LocalDateTime.now();
        task.setStatus(Constants.TASK_FINISHED);
        task.setEndTime(now);
        task.setProgress(100);
        taskMapper.updateById(task);
        LambdaUpdateWrapper<BigdataTaskUser> wrapper = new LambdaUpdateWrapper<BigdataTaskUser>();
        wrapper.eq(BigdataTaskUser::getTaskId, id)
                .set(BigdataTaskUser::getStatus, "FINISHED")
                .set(BigdataTaskUser::getProgress, 100)
                .set(BigdataTaskUser::getFinishTime, now);
        taskUserMapper.update(null, wrapper);
        return detail(id);
    }

    @Transactional
    public TaskDetailVO progress(Long id, TaskProgressRequest request) {
        LoginUser user = SecurityUtils.currentUser();
        BigdataTask task = requireClusterAccessTask(id, user);
        List<BigdataTaskUser> targets = new ArrayList<BigdataTaskUser>();
        if (user.hasRole(Constants.ROLE_STUDENT) && !user.hasRole(Constants.ROLE_ADMIN)
                && !user.hasRole(Constants.ROLE_TEACHER)) {
            BigdataTaskUser own = taskUserMapper.selectByTaskAndUser(id, user.getUserId());
            if (own == null) {
                throw BusinessException.forbidden("该任务未分配给你");
            }
            targets.add(own);
        } else if (request.getUserId() != null) {
            BigdataTaskUser target = taskUserMapper.selectByTaskAndUser(id, request.getUserId());
            if (target == null) {
                throw BusinessException.notFound("该学生未分配到任务");
            }
            targets.add(target);
        } else {
            targets.addAll(taskUserMapper.selectByTaskId(id));
        }
        if (targets.isEmpty()) {
            throw new BusinessException("任务还没有分配学生，无法更新进度");
        }
        LocalDateTime now = LocalDateTime.now();
        for (BigdataTaskUser target : targets) {
            target.setProgress(request.getProgress());
            target.setStatus(request.getProgress() >= 100 ? "FINISHED" : "ASSIGNED");
            target.setFinishTime(request.getProgress() >= 100 ? now : null);
            taskUserMapper.updateById(target);
        }
        task.setProgress(taskUserMapper.avgProgress(id));
        taskMapper.updateById(task);
        return detail(id);
    }

    // ------------------------------------------------------------
    // 权限
    // ------------------------------------------------------------

    private BigdataTask requireTask(Long id) {
        BigdataTask task = taskMapper.selectById(id);
        if (task == null) {
            throw BusinessException.notFound("实训任务不存在");
        }
        return task;
    }

    public BigdataTask requireView(Long id, LoginUser user) {
        BigdataTask task = requireTask(id);
        if (user.hasRole(Constants.ROLE_ADMIN)) {
            return task;
        }
        if (user.hasRole(Constants.ROLE_TEACHER) && user.getUserId().equals(task.getCreatorId())) {
            return task;
        }
        BigdataTaskUser relation = taskUserMapper.selectByTaskAndUser(id, user.getUserId());
        if (relation == null) {
            throw BusinessException.forbidden("无权访问该实训任务");
        }
        return task;
    }

    private BigdataTask requireManage(Long id, LoginUser user) {
        BigdataTask task = requireTask(id);
        if (user.hasRole(Constants.ROLE_ADMIN)) {
            return task;
        }
        if (user.hasRole(Constants.ROLE_TEACHER) && user.getUserId().equals(task.getCreatorId())) {
            return task;
        }
        throw BusinessException.forbidden("无权管理该实训任务");
    }

    private BigdataTask requireClusterAccessTask(Long id, LoginUser user) {
        BigdataTask task = requireView(id, user);
        if (user.hasRole(Constants.ROLE_STUDENT) && !user.hasRole(Constants.ROLE_ADMIN)
                && !user.hasRole(Constants.ROLE_TEACHER)
                && !Constants.TASK_RUNNING.equals(task.getStatus())) {
            throw new BusinessException("任务未开始或已结束，不能更新进度");
        }
        return task;
    }

    private BigdataCluster requireClusterForTask(Long clusterId, LoginUser user) {
        BigdataCluster cluster = clusterAccessService.requireCluster(clusterId);
        if (!clusterAccessService.canManage(user, cluster)) {
            throw BusinessException.forbidden("只能为本人负责的实训集群创建任务");
        }
        if (Constants.STATUS_DELETED.equals(cluster.getStatus())) {
            throw new BusinessException("不能为已删除的集群创建任务");
        }
        return cluster;
    }

    // ------------------------------------------------------------
    // 组装
    // ------------------------------------------------------------

    private TaskVO toVO(BigdataTask task) {
        TaskVO vo = new TaskVO();
        copy(task, vo);
        vo.setFinishedCount(taskUserMapper.countFinished(task.getId()));
        return vo;
    }

    private void copy(BigdataTask task, TaskVO vo) {
        vo.setId(task.getId());
        vo.setTaskName(task.getTaskName());
        vo.setTaskDesc(task.getTaskDesc());
        vo.setTaskType(task.getTaskType());
        vo.setClusterId(task.getClusterId());
        BigdataCluster cluster = task.getClusterId() == null ? null : clusterMapper.selectById(task.getClusterId());
        if (cluster != null) {
            vo.setClusterName(cluster.getClusterName());
            vo.setClusterMode(cluster.getMode());
        } else {
            vo.setClusterName("集群已删除");
        }
        vo.setCreatorId(task.getCreatorId());
        vo.setCreatorName(task.getCreatorName());
        vo.setStatus(task.getStatus());
        vo.setProgress(task.getProgress());
        vo.setAssignCount(task.getAssignCount());
        vo.setStartTime(task.getStartTime());
        vo.setEndTime(task.getEndTime());
        vo.setCreateTime(task.getCreateTime());
        vo.setUpdateTime(task.getUpdateTime());
    }
}
