package com.bigdata.training.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.bigdata.training.entity.BigdataTaskUser;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;
import java.util.List;

public interface BigdataTaskUserMapper extends BaseMapper<BigdataTaskUser> {

    @Select("SELECT * FROM bigdata_task_user WHERE task_id = #{taskId} AND deleted = 0 ORDER BY id")
    List<BigdataTaskUser> selectByTaskId(@Param("taskId") Long taskId);

    @Select("SELECT * FROM bigdata_task_user WHERE task_id = #{taskId} AND user_id = #{userId} AND deleted = 0 LIMIT 1")
    BigdataTaskUser selectByTaskAndUser(@Param("taskId") Long taskId, @Param("userId") Long userId);

    @Select("SELECT COUNT(*) FROM bigdata_task_user tu JOIN bigdata_task t ON t.id = tu.task_id " +
            "WHERE tu.user_id = #{userId} AND tu.deleted = 0 AND t.deleted = 0 " +
            "AND t.cluster_id = #{clusterId} AND t.status = 'RUNNING'")
    int countActiveClusterAccess(@Param("userId") Long userId, @Param("clusterId") Long clusterId);

    @Select("SELECT COUNT(*) FROM bigdata_task_user tu JOIN bigdata_task t ON t.id = tu.task_id " +
            "WHERE tu.user_id = #{userId} AND tu.deleted = 0 AND t.deleted = 0 " +
            "AND t.status = 'RUNNING' AND t.cluster_id IN " +
            "(SELECT service_cluster.cluster_id FROM bigdata_service_cluster service_cluster WHERE service_cluster.service_id = #{serviceId})")
    int countActiveServiceAccess(@Param("userId") Long userId, @Param("serviceId") Long serviceId);

    @Select("SELECT COALESCE(AVG(progress), 0) FROM bigdata_task_user WHERE task_id = #{taskId} AND deleted = 0")
    int avgProgress(@Param("taskId") Long taskId);

    @Select("SELECT COUNT(*) FROM bigdata_task_user WHERE task_id = #{taskId} AND deleted = 0 AND status = 'FINISHED'")
    int countFinished(@Param("taskId") Long taskId);

    @Insert("INSERT INTO bigdata_task_user (id, task_id, user_id, user_name, assign_time, progress, status, create_time, update_time, deleted) " +
            "VALUES (#{id}, #{taskId}, #{userId}, #{userName}, #{assignTime}, #{progress}, #{status}, NOW(), NOW(), 0) " +
            "ON DUPLICATE KEY UPDATE deleted = 0, user_name = VALUES(user_name), assign_time = VALUES(assign_time), " +
            "progress = VALUES(progress), status = VALUES(status), update_time = NOW()")
    int upsert(@Param("id") Long id,
               @Param("taskId") Long taskId,
               @Param("userId") Long userId,
               @Param("userName") String userName,
               @Param("assignTime") LocalDateTime assignTime,
               @Param("progress") Integer progress,
               @Param("status") String status);

    @Update("<script>UPDATE bigdata_task_user SET deleted = 1, update_time = NOW() WHERE task_id = #{taskId} AND deleted = 0 " +
            "AND user_id NOT IN (<foreach collection='userIds' item='userId' separator=','>#{userId}</foreach>)</script>")
    int removeUnassigned(@Param("taskId") Long taskId, @Param("userIds") List<Long> userIds);

    @Update("UPDATE bigdata_task_user SET deleted = 1, update_time = NOW() WHERE task_id = #{taskId} AND deleted = 0")
    int removeAll(@Param("taskId") Long taskId);
}
