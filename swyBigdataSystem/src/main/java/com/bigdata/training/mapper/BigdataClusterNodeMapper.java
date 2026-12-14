package com.bigdata.training.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.bigdata.training.entity.BigdataClusterNode;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

public interface BigdataClusterNodeMapper extends BaseMapper<BigdataClusterNode> {

    @Select("SELECT * FROM bigdata_cluster_node WHERE cluster_id = #{clusterId} AND deleted = 0 ORDER BY id")
    List<BigdataClusterNode> selectByClusterId(@Param("clusterId") Long clusterId);

    @Select("SELECT * FROM bigdata_cluster_node WHERE container_id = #{containerId} AND deleted = 0 LIMIT 1")
    BigdataClusterNode selectByContainerId(@Param("containerId") String containerId);
}
