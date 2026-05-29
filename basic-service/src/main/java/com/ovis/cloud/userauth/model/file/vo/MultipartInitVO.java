package com.ovis.cloud.userauth.model.file.vo;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 初始化分片上传响应 VO
 */
@Schema(description = "初始化分片上传响应")
public record MultipartInitVO(

        @Schema(description = "COS 返回的 uploadId，后续上传分片和合并时必须携带")
        String uploadId,

        @Schema(description = "文件在 COS 中的对象键（objectKey）")
        String fileKey,

        @Schema(description = "推荐的每片大小（字节），默认 5MB")
        long chunkSize,

        @Schema(description = "根据文件总大小和分片大小计算出的总分片数")
        int totalChunks
) {}

