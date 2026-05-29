package com.ovis.cloud.pathplanning.service;

import com.ovis.cloud.pathplanning.model.document.PathPlanTaskDocument;
import com.ovis.cloud.pathplanning.model.dto.PathPlanReceiveDTO;
import com.ovis.cloud.pathplanning.model.vo.PathPlanDispatchVO;
import com.ovis.cloud.pathplanning.model.vo.PathPlanItemVO;
import com.ovis.cloud.pathplanning.model.vo.PathPlanReceiveVO;
import model.statics.PageResult;
import model.statics.Result;

/**
 * 路径规划业务入口。
 */
public interface PathPlanServiceI {

    /**
     * 接收算法侧上报的路径规划结果。
     *
     * @param dto 规划结果数据
     * @return 受理结果（含任务 ID 与路径点数量）
     */
    Result<PathPlanReceiveVO> receivePlanResult(PathPlanReceiveDTO dto);

    /**
     * 按租户分页查询路径规划结果（按受理时间倒序）。
     */
    Result<PageResult<PathPlanItemVO>> listByTenant(String tenantId, Integer page, Integer size);

    /**
     * 按 taskId 派发 metadata 到 Redis Stream。
     * <p>
     * metadata 选择规则：
     * <ul>
     *   <li>若 {@code metadata} 参数为 {@code null} 或空串：使用数据库中已落库的 {@code doc.metadata}</li>
     *   <li>若 {@code metadata} 参数已传：必须是合法 JSON 对象，否则直接返回错误（不回退数据库默认值）</li>
     * </ul>
     * 最终选定的 metadata 必须包含非空的 {@code ros_task_payloads} 数组，
     * 数组每个元素代表一个设备的独立规划，必须含 {@code robot.hardware_id}。
     * 服务会为数组中的每个元素分别生成一条下发记录与一条 Redis Stream 消息，
     * 任一元素缺少 {@code robot.hardware_id} 时整体拒绝派发，避免脏数据。
     * 写 Stream 失败也返回失败给用户。
     *
     * @param tenantId 租户 ID
     * @param taskId   任务 ID
     * @param metadata 可选的 metadata JSON 字符串；为空时使用数据库中的值
     */
    Result<PathPlanDispatchVO> dispatchMetadata(String tenantId, String taskId, String metadata);


    /**
     *
     * @param deviceId 设备ID
     * @return 返回设备GPS数据json
     */
    Result<String> getState(String deviceId);


    /**
     * 根据租户 ID 和 任务 ID 删除路径规划记录。
     *
     * @param tenantId 租户 ID（用于越权校验）
     * @param taskId   任务 ID
     * @return 是否删除成功
     */
    Result<Boolean> deletePlanResult(String tenantId, String taskId);


    /**
     * 按租户分页查询已下发的正式任务历史（按派发时间倒序）。
     *
     * @param tenantId 租户 ID
     * @param page     页码
     * @param size     每页大小
     * @return 分页的正式任务实体列表
     */
    Result<PageResult<PathPlanTaskDocument>> listTasksByTenant(String tenantId, Integer page, Integer size);

    /**
     * 根据租户 ID 和 下发唯一 ID (dispatchId) 删除正式下发历史记录。
     *
     * @param tenantId   租户 ID（防止越权）
     * @param dispatchId 正式任务下发流水 ID
     * @return 是否删除成功
     */
    Result<Boolean> deleteTaskResult(String tenantId, String dispatchId);
}
