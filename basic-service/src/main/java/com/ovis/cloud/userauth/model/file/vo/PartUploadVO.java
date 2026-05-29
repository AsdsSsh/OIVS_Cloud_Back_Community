package com.ovis.cloud.userauth.model.file.vo;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 分片上传结果 VO
 */
@Schema(description = "分片上传结果")
public record PartUploadVO(

        @Schema(description = "分片编号（1-based）")
        int partNumber,

        @Schema(description = "COS 返回的 ETag，合并时使用")
        String eTag,

        @Schema(description = "此分片大小（字节）")
        long partSize
) {}

