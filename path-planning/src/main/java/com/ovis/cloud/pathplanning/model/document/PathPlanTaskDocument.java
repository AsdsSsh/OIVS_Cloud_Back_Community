package com.ovis.cloud.pathplanning.model.document;

import lombok.Builder;
import lombok.Data;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.util.Map;

/**
 * 路径规划正式下发任务 MongoDB 文档。
 * 集合：{@code path_plan_tasks} (下发表)
 */
@Data
@Builder
@Document(collection = "path_plan_tasks")
public class PathPlanTaskDocument {

    /** * 任务下发全局唯一 ID（主键）
     * 可以使用分布式 ID（如雪花算法）或 MongoDB 自动生成的 ObjectId
     */
    @Id
    private String dispatchId;

    /** 关联的原始算法规划任务 ID（用于追溯这笔下发是由哪个草稿改出来的） */
    @Indexed
    private String taskId;

    /** 租户 ID */
    @Indexed
    private String tenantId;

    /** 算法版本 */
    private String algorithmVersion;

    /** 算法侧最初规划生成的时间戳 */
    private Long planTimestamp;

    /** * 前端人为干预、微调后的最终扩展元数据（包含最终的路径点等）
     * 此时存储的是真正发给底层机器人/执行机构的数据快照
     */
    private Map<String, Object> metadata;

    /** 真正下发给底层（写入 Redis Stream）的时间戳 */
    private Long dispatchedAt;

    /** * 任务当前的执行状态（可选扩展字段，方便后续做任务生命周期管理）
     * 例如：0-已下发, 1-执行中, 2-已完成, 3-异常挂起, 4-已取消
     */
    private Integer status;
}