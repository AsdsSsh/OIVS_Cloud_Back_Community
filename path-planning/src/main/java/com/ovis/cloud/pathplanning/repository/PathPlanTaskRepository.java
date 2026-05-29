package com.ovis.cloud.pathplanning.repository;

import com.ovis.cloud.pathplanning.model.document.PathPlanTaskDocument;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

/**
 * 路径规划下发任务 MongoDB 仓库。
 */
public interface PathPlanTaskRepository extends MongoRepository<PathPlanTaskDocument, String> {

    /** 按租户查询所有正式下发的任务历史 */
    List<PathPlanTaskDocument> findByTenantId(String tenantId);

    /** 按原始规划 taskId 查询下发记录（看一个草稿被正式下发过几次） */
    List<PathPlanTaskDocument> findByTaskId(String taskId);

    /** 按租户分页查询下发任务历史（通常用于“下发历史日志”模块的展示） */
    Page<PathPlanTaskDocument> findByTenantId(String tenantId, Pageable pageable);
}