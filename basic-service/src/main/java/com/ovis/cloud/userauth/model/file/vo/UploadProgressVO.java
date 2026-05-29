package com.ovis.cloud.userauth.model.file.vo;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

/**
 * 断点续传：已上传分片信息
 */
@Schema(description = "已上传分片列表（用于断点续传）")
public record UploadProgressVO(

        @Schema(description = "uploadId")
        String uploadId,

        @Schema(description = "文件对象键")
        String fileKey,

        @Schema(description = "已上传的分片编号列表（1-based）")
        List<Integer> uploadedParts,

        @Schema(description = "总分片数")
        int totalChunks
) {}

