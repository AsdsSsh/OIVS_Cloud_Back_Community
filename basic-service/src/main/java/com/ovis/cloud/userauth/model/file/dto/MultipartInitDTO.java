package com.ovis.cloud.userauth.model.file.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/**
 * 初始化分片上传请求 DTO
 */
@Schema(description = "初始化分片上传请求")
public record MultipartInitDTO(

        @Schema(description = "原始文件名（含扩展名）", requiredMode = Schema.RequiredMode.REQUIRED, example = "video.mp4")
        @NotBlank(message = "文件名不能为空")
        String filename,

        @Schema(description = "文件总大小（字节）", requiredMode = Schema.RequiredMode.REQUIRED, example = "104857600")
        @NotNull(message = "文件大小不能为空")
        @Positive(message = "文件大小必须大于 0")
        Long fileSize,

        @Schema(description = "文件 MIME 类型", requiredMode = Schema.RequiredMode.REQUIRED, example = "video/mp4")
        @NotBlank(message = "文件类型不能为空")
        String contentType,

        @Schema(description = "存储子目录（如 avatar、doc、video），可选", example = "video")
        String directory
) {}

