package com.ovis.cloud.userauth.controller;

import com.ovis.cloud.userauth.service.file.FileUploadServiceI;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import model.statics.Result;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.ArrayList;
import java.util.List;

@Tag(name = "文件上传", description = "文件上传与删除接口")
@RestController
@RequestMapping("/auth/file")
@RequiredArgsConstructor
public class FileUploadController {

    private final FileUploadServiceI fileUploadService;

    /**
     * 上传单个文件
     * directory 可选：avatar / doc / video 等子目录，不传则使用默认目录
     */
    @Operation(summary = "上传单个文件", description = "将文件上传至腾讯云 COS，返回文件访问 URL")
    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Result<String> upload(
            @Parameter(description = "上传的文件", required = true)
            @RequestPart("file") MultipartFile file,
            @Parameter(description = "存储子目录（如 avatar、doc、video），可选")
            @RequestParam(value = "directory", required = false) String directory) {
        try {
            String url = fileUploadService.uploadFile(file, directory);
            return new Result<String>().success(url);
        } catch (IllegalArgumentException e) {
            return new Result<String>().error(e.getMessage());
        } catch (Exception e) {
            return new Result<String>().error("文件上传失败：" + e.getMessage());
        }
    }

    /**
     * 批量上传文件（最多 10 个）
     */
    @Operation(summary = "批量上传文件", description = "一次最多上传 10 个文件，返回所有成功上传的 URL 列表")
    @PostMapping(value = "/upload/batch", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Result<List<String>> uploadBatch(
            @Parameter(description = "上传的文件列表（最多 10 个）", required = true)
            @RequestPart("files") List<MultipartFile> files,
            @Parameter(description = "存储子目录（如 avatar、doc、video），可选")
            @RequestParam(value = "directory", required = false) String directory) {
        if (files == null || files.isEmpty()) {
            return new Result<List<String>>().error("文件列表不能为空");
        }
        if (files.size() > 10) {
            return new Result<List<String>>().error("单次最多上传 10 个文件");
        }
        List<String> urls = new ArrayList<>();
        for (MultipartFile file : files) {
            try {
                urls.add(fileUploadService.uploadFile(file, directory));
            } catch (IllegalArgumentException e) {
                return new Result<List<String>>().error("文件 [" + file.getOriginalFilename() + "] 上传失败：" + e.getMessage());
            }
        }
        return new Result<List<String>>().success(urls);
    }

    /**
     * 删除文件
     */
    @Operation(summary = "删除文件", description = "通过文件完整访问 URL 从 COS 删除文件")
    @DeleteMapping("/delete")
    public Result<Void> delete(
            @Parameter(description = "文件完整访问 URL", required = true)
            @RequestParam("fileUrl") String fileUrl) {
        try {
            fileUploadService.deleteFile(fileUrl);
            return new Result<Void>().success(null);
        } catch (IllegalArgumentException e) {
            return new Result<Void>().error(e.getMessage());
        } catch (Exception e) {
            return new Result<Void>().error("文件删除失败：" + e.getMessage());
        }
    }
}

