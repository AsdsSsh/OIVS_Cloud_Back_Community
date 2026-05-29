package com.ovis.cloud.userauth.service.file;

import org.springframework.web.multipart.MultipartFile;

/**
 * 文件上传服务接口
 */
public interface FileUploadServiceI {

    /**
     * 上传单个文件到 COS
     *
     * @param file       上传的文件
     * @param directory  存储子目录（如 "avatar"、"doc"），为 null 则使用默认前缀
     * @return 文件的访问 URL
     */
    String uploadFile(MultipartFile file, String directory);

    /**
     * 通过文件 URL 删除 COS 中的文件
     *
     * @param fileUrl 文件完整访问 URL
     */
    void deleteFile(String fileUrl);
}

