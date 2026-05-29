package com.ovis.cloud.pathplanning.model.document;

import lombok.Builder;
import lombok.Data;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.util.Map;

/**
 * 路径规划结果 MongoDB 文档。
 * 集合：{@code path_plan_results}
 */
@Data
@Builder
@Document(collection = "path_plan_results")
public class PathPlanDocument {

    /** 使用算法侧 taskId 作为 _id，保证幂等写入 */
    @Id
    private String taskId;

    @Indexed
    private String tenantId;

    private String algorithmVersion;

    /** 算法侧规划生成时间戳（毫秒） */
    private Long timestamp;

    /** path-planning 服务受理时间戳（毫秒） */
    private Long receivedAt;

    /** 扩展元数据（原样存储）*/
    private Map<String, Object> metadata;

    /** metadata 是否已派发到 message-engine（一次性派发标记） */
    private Boolean metadataDispatched;

    /** metadata 派发时间戳（毫秒） */
    private Long metadataDispatchedAt;
}

