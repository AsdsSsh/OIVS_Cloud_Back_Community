package com.ovis.cloud.userauth.controller;

import com.ovis.cloud.userauth.model.file.dto.MultipartInitDTO;
import com.ovis.cloud.userauth.model.file.vo.MultipartInitVO;
import com.ovis.cloud.userauth.model.file.vo.PartUploadVO;
import com.ovis.cloud.userauth.model.file.vo.UploadProgressVO;
import com.ovis.cloud.userauth.service.file.MultipartUploadServiceI;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import model.statics.Result;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

/**
 * 分片上传 / 断点续传接口
 *
 * 典型上传流程：
 *   POST /auth/file/multipart/init        → 获取 uploadId + fileKey
 *   POST /auth/file/multipart/upload-part → 循环上传每个分片
 *   GET  /auth/file/multipart/progress    → （断点续传）查询已上传分片
 *   POST /auth/file/multipart/complete    → 合并，获取最终 URL
 *   POST /auth/file/multipart/abort       → （取消）中止上传
 */
@Tag(name = "分片上传", description = "大文件分片上传与断点续传接口")
@RestController
@RequestMapping("/auth/file/multipart")
@RequiredArgsConstructor
public class MultipartUploadController {

    private final MultipartUploadServiceI multipartUploadService;

    // ─────────────── 1. 初始化 ───────────────

    @Operation(
            summary = "初始化分片上传",
            description = "客户端在上传大文件前调用此接口，服务端向 COS 申请 uploadId 并将上传状态写入 Redis。" +
                    "返回 uploadId、fileKey、推荐分片大小（5MB）和总分片数。"
    )
    @PostMapping("/init")
    public Result<MultipartInitVO> init(@Valid @RequestBody MultipartInitDTO dto) {
        try {
            return new Result<MultipartInitVO>().success(multipartUploadService.initMultipartUpload(dto));
        } catch (IllegalArgumentException e) {
            return new Result<MultipartInitVO>().error(e.getMessage());
        }
    }

    // ─────────────── 2. 上传分片 ───────────────

    @Operation(
            summary = "上传单个分片",
            description = "将文件切割后按 partNumber（从 1 开始）依次上传。" +
                    "除最后一片外，每片大小须 ≥ 1 MB。上传成功返回该片的 ETag，可用于断点续传校验。"
    )
    @PostMapping(value = "/upload-part", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Result<PartUploadVO> uploadPart(
            @Parameter(description = "初始化返回的 uploadId", required = true)
            @RequestParam("uploadId") String uploadId,

            @Parameter(description = "初始化返回的 fileKey（对象键）", required = true)
            @RequestParam("fileKey") String fileKey,

            @Parameter(description = "分片编号，从 1 开始，最大 10000", required = true)
            @RequestParam("partNumber") int partNumber,

            @Parameter(description = "分片文件数据", required = true)
            @RequestPart("chunk") MultipartFile chunk) {
        try {
            return new Result<PartUploadVO>().success(
                    multipartUploadService.uploadPart(uploadId, fileKey, partNumber, chunk));
        } catch (IllegalArgumentException e) {
            return new Result<PartUploadVO>().error(e.getMessage());
        } catch (Exception e) {
            return new Result<PartUploadVO>().error("分片上传失败：" + e.getMessage());
        }
    }

    // ─────────────── 3. 查询进度（断点续传） ───────────────

    @Operation(
            summary = "查询上传进度（断点续传）",
            description = "返回该 uploadId 下已成功上传的分片编号列表及总分片数。" +
                    "网络中断后重新上传时，跳过已上传的分片编号即可实现断点续传。"
    )
    @GetMapping("/progress")
    public Result<UploadProgressVO> progress(
            @Parameter(description = "uploadId", required = true)
            @RequestParam("uploadId") String uploadId,

            @Parameter(description = "fileKey", required = true)
            @RequestParam("fileKey") String fileKey) {
        try {
            return new Result<UploadProgressVO>().success(
                    multipartUploadService.getUploadProgress(uploadId, fileKey));
        } catch (IllegalArgumentException e) {
            return new Result<UploadProgressVO>().error(e.getMessage());
        }
    }

    // ─────────────── 4. 完成合并 ───────────────

    @Operation(
            summary = "完成分片上传（合并）",
            description = "所有分片上传完毕后调用，服务端通知 COS 合并分片。返回文件最终访问 URL。"
    )
    @PostMapping("/complete")
    public Result<String> complete(
            @Parameter(description = "uploadId", required = true)
            @RequestParam("uploadId") String uploadId,

            @Parameter(description = "fileKey", required = true)
            @RequestParam("fileKey") String fileKey) {
        try {
            return new Result<String>().success(
                    multipartUploadService.completeMultipartUpload(uploadId, fileKey));
        } catch (IllegalArgumentException | IllegalStateException e) {
            return new Result<String>().error(e.getMessage());
        } catch (Exception e) {
            return new Result<String>().error("分片合并失败：" + e.getMessage());
        }
    }

    // ─────────────── 5. 取消上传 ───────────────

    @Operation(
            summary = "取消分片上传",
            description = "中止上传并释放 COS 已暂存的分片，同时清理 Redis 中的上传状态。"
    )
    @PostMapping("/abort")
    public Result<Void> abort(
            @Parameter(description = "uploadId", required = true)
            @RequestParam("uploadId") String uploadId,

            @Parameter(description = "fileKey", required = true)
            @RequestParam("fileKey") String fileKey) {
        try {
            multipartUploadService.abortMultipartUpload(uploadId, fileKey);
            return new Result<Void>().success(null);
        } catch (IllegalArgumentException e) {
            return new Result<Void>().error(e.getMessage());
        } catch (Exception e) {
            return new Result<Void>().error("取消上传失败：" + e.getMessage());
        }
    }
}

