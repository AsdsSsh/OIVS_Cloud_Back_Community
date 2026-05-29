package com.ovis.cloud.pathplanning.repository;

import com.ovis.cloud.pathplanning.model.document.PathPlanDocument;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

/**
 * 路径规划结果 MongoDB 仓库。
 * Spring Data 根据方法名自动实现查询，无需手写语句。
 */
public interface PathPlanRepository extends MongoRepository<PathPlanDocument, String> {

    /** 按租户查询所有规划记录 */
    List<PathPlanDocument> findByTenantId(String tenantId);

    /** 按租户 + 受理时间范围查询（历史回溯）*/
    List<PathPlanDocument> findByTenantIdAndReceivedAtBetween(String tenantId, long from, long to);

    /** 按租户分页查询规划记录 */
    Page<PathPlanDocument> findByTenantId(String tenantId, Pageable pageable);
}
