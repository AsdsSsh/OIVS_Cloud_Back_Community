package com.ovis.cloud.equipment.tools;

import cn.hutool.json.JSONUtil;
import com.ovis.cloud.equipment.model.dao.EquipmentInstanceDAO;
import com.ovis.cloud.equipment.model.dao.EquipmentTemplateDAO;
import com.ovis.cloud.equipment.model.vo.EquipmentInstanceVO;
import com.ovis.cloud.equipment.model.vo.EquipmentTemplateVO;
import model.constants.ProtocolType;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 装备实体转换工具类
 * 统一管理 DAO -> VO 的转换逻辑
 */
@Component
public final class EquipmentConvertHelper {

    private EquipmentConvertHelper() {}

    /**
     * EquipmentTemplateDAO -> EquipmentTemplateVO（不含设备统计）
     */
    public static EquipmentTemplateVO toTemplateVO(EquipmentTemplateDAO dao) {
        return EquipmentTemplateVO.builder()
                .id(dao.getId())
                .name(dao.getName())
                .type(dao.getType())
                .description(dao.getDescription())
                .protocol(parseProtocols(dao.getProtocol()))
                .image(dao.getImage())
                .dataModel(dao.getDataModel())
                .tenantId(dao.getTenantId())
                .createdAt(dao.getCreatedAt())
                .updatedAt(dao.getUpdatedAt())
                .deviceCount(0L)
                .onlineCount(0L)
                .offlineCount(0L)
                .warningCount(0L)
                .build();
    }

    /**
     * EquipmentTemplateDAO -> EquipmentTemplateVO（含设备统计）
     */
    public static EquipmentTemplateVO toTemplateVO(EquipmentTemplateDAO dao,
                                                    Long deviceCount,
                                                    Long onlineCount,
                                                    Long offlineCount,
                                                    Long warningCount) {
        return EquipmentTemplateVO.builder()
                .id(dao.getId())
                .name(dao.getName())
                .type(dao.getType())
                .description(dao.getDescription())
                .protocol(parseProtocols(dao.getProtocol()))
                .image(dao.getImage())
                .dataModel(dao.getDataModel())
                .tenantId(dao.getTenantId())
                .createdAt(dao.getCreatedAt())
                .updatedAt(dao.getUpdatedAt())
                .deviceCount(deviceCount)
                .onlineCount(onlineCount)
                .offlineCount(offlineCount)
                .warningCount(warningCount)
                .build();
    }

    /**
     * EquipmentInstanceDAO -> EquipmentInstanceVO
     *
     * @param dao          实例 DAO
     * @param templateName 所属模板名称（可为null）
     */
    public static EquipmentInstanceVO toInstanceVO(EquipmentInstanceDAO dao, String templateName) {
        return EquipmentInstanceVO.builder()
                .id(dao.getId())
                .name(dao.getName())
                .templateId(dao.getTemplateId())
                .templateName(templateName)
                .type(dao.getType())
                .description(dao.getDescription())
                .protocol(parseProtocols(dao.getProtocol()))
                .image(dao.getImage())
                .dataModel(dao.getDataModel())
                .currentData(dao.getCurrentData())
                .location(dao.getLocation())
                .tags(dao.getTags())
                .tenantId(dao.getTenantId())
                .lastOnlineTime(dao.getLastOnlineTime())
                .createdAt(dao.getCreatedAt())
                .updatedAt(dao.getUpdatedAt())
                .build();
    }

    /**
     * List<ProtocolType> -> JSON 字符串
     */
    public static String toProtocolJson(List<ProtocolType> protocols) {
        if (protocols == null || protocols.isEmpty()) {
            return null;
        }
        List<String> codes = protocols.stream()
                .map(ProtocolType::getCode)
                .collect(Collectors.toList());
        return JSONUtil.toJsonStr(codes);
    }

    private static List<ProtocolType> parseProtocols(String json) {
        if (json == null || json.isBlank()) {
            return Collections.emptyList();
        }
        try {
            List<String> list = JSONUtil.toList(JSONUtil.parseArray(json), String.class);
            return list.stream()
                    .map(ProtocolType::fromCode)
                    .collect(Collectors.toList());
        } catch (Exception e) {
            // 解析失败时返回空列表，避免影响主流程
            return Collections.emptyList();
        }
    }
}
