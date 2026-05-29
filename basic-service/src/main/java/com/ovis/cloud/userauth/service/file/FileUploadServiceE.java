package com.ovis.cloud.userauth.service.file;

import com.ovis.cloud.userauth.config.COSConfig;
import com.qcloud.cos.COSClient;
import com.qcloud.cos.exception.CosClientException;
import com.qcloud.cos.model.ObjectMetadata;
import com.qcloud.cos.model.PutObjectRequest;
import lombok.extern.slf4j.Slf4j;
import org.checkerframework.checker.nullness.qual.NonNull;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.UUID;

/**
 * COS 文件上传服务实现
 */
@Slf4j
@Service
public class FileUploadServiceE implements FileUploadServiceI {

    private final COSClient cosClient;
    private final COSConfig cosConfig;

    @Autowired
    public FileUploadServiceE(COSClient cosClient, COSConfig cosConfig) {
        this.cosClient = cosClient;
        this.cosConfig = cosConfig;
    }

    /** 允许上传的文件类型 */
    private static final java.util.Set<String> ALLOWED_TYPES = java.util.Set.of(
            "image/jpeg", "image/png", "image/gif", "image/webp",
            "application/pdf",
            "application/msword",
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            "video/mp4"
    );

    /** 单文件最大 50 MB */
    private static final long MAX_FILE_SIZE = 50L * 1024 * 1024;

    @Override
    public String uploadFile(MultipartFile file, String directory) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("上传文件不能为空");
        }
        String contentType = file.getContentType();

        // 验证文件类型和大小，获取文件后缀
        String extension = getExtension(file, contentType);


        String folder = (directory != null && !directory.isBlank())
                ? cosConfig.getFolderPrefix() + "/" + directory
                : cosConfig.getFolderPrefix();
        String objectKey = folder + "/" + UUID.randomUUID() + extension;

        try {
            // 构建COS上传请求
            ObjectMetadata metadata = new ObjectMetadata();
            metadata.setContentType(contentType);
            metadata.setContentLength(file.getSize());

            PutObjectRequest putRequest = new PutObjectRequest(
                    cosConfig.getBucketName(), objectKey, file.getInputStream(), metadata);
            cosClient.putObject(putRequest);

            String url = cosConfig.getBaseUrl() + objectKey;
            log.info("文件上传成功: {}", url);
            return url;
        } catch (IOException | CosClientException e) {
            log.error("文件上传失败: {}", e.getMessage(), e);
            throw new RuntimeException("文件上传失败，请稍后重试");
        }
    }


    // 提取文件后缀
    private static @NonNull String getExtension(MultipartFile file, String contentType) {
        if (contentType == null || !ALLOWED_TYPES.contains(contentType)) {
            throw new IllegalArgumentException("不支持的文件类型: " + contentType);
        }
        if (file.getSize() > MAX_FILE_SIZE) {
            throw new IllegalArgumentException("文件大小超出限制（最大 50 MB）");
        }

        // 构建 COS 对象键: /oivs/{directory}/{uuid}.{ext}
        String originalFilename = file.getOriginalFilename();
        String extension = "";
        if (originalFilename != null && originalFilename.contains(".")) {
            extension = originalFilename.substring(originalFilename.lastIndexOf("."));
        }
        return extension;
    }

    @Override
    public void deleteFile(String fileUrl) {
        if (fileUrl == null || fileUrl.isBlank()) {
            throw new IllegalArgumentException("文件 URL 不能为空");
        }
        String baseUrl = cosConfig.getBaseUrl();
        if (!fileUrl.startsWith(baseUrl)) {
            throw new IllegalArgumentException("非法的文件 URL");
        }
        // 截取 objectKey，例如 /oivs/avatar/xxx.jpg
        String objectKey = fileUrl.substring(baseUrl.length());
        try {
            cosClient.deleteObject(cosConfig.getBucketName(), objectKey);
            log.info("文件删除成功: {}", objectKey);
        } catch (CosClientException e) {
            log.error("文件删除失败: {}", e.getMessage(), e);
            throw new RuntimeException("文件删除失败，请稍后重试");
        }
    }
}

