package com.bigdata.training.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.bigdata.training.entity.BigdataTask;
import com.baomidou.mybatisplus.core.metadata.IPage;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

public interface BigdataTaskMapper extends BaseMapper<BigdataTask> {

    @Select("<script>" +
            "SELECT t.* FROM bigdata_task t " +
            "JOIN bigdata_task_user tu ON tu.task_id = t.id AND tu.deleted = 0 " +
            "WHERE t.deleted = 0 AND tu.user_id = #{userId} " +
            "<if test='keyword != null and keyword != \"\"'> AND t.task_name LIKE CONCAT('%', #{keyword}, '%') </if>" +
            "<if test='status != null and status != \"\"'> AND t.status = #{status} </if>" +
            "ORDER BY t.create_time DESC" +
            "</script>")
    IPage<BigdataTask> selectStudentTaskPage(IPage<BigdataTask> page,
                                             @Param("userId") Long userId,
                                             @Param("keyword") String keyword,
                                             @Param("status") String status);

    @Select("SELECT COUNT(*) FROM bigdata_task t JOIN bigdata_task_user tu ON tu.task_id = t.id " +
            "WHERE tu.user_id = #{userId} AND tu.deleted = 0 AND t.deleted = 0")
    long countStudentTasks(@Param("userId") Long userId);
}
