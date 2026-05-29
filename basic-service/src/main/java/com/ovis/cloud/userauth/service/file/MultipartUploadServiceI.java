package com.ovis.cloud.userauth.service.file;

import com.ovis.cloud.userauth.model.file.dto.MultipartInitDTO;
import com.ovis.cloud.userauth.model.file.vo.MultipartInitVO;
import com.ovis.cloud.userauth.model.file.vo.PartUploadVO;
import com.ovis.cloud.userauth.model.file.vo.UploadProgressVO;
import org.springframework.web.multipart.MultipartFile;

/**
 * 分片上传 / 断点续传服务接口
 *
 * 上传流程：
 *   1. initMultipartUpload  → 获取 uploadId 和 fileKey
 *   2. uploadPart           → 逐片上传（可断点续传）
 *   3. getUploadProgress    → 查询已上传分片（断点续传时调用）
 *   4. completeMultipartUpload → 合并分片，获取文件 URL
 *   5. abortMultipartUpload → 取消上传（可选）
 */
public interface MultipartUploadServiceI {

    /**
     * 初始化分片上传，返回 uploadId、fileKey、推荐分片大小、总分片数
     */
    MultipartInitVO initMultipartUpload(MultipartInitDTO dto);

    /**
     * 上传单个分片（partNumber 从 1 开始，最大 10000）
     */
    PartUploadVO uploadPart(String uploadId, String fileKey, int partNumber, MultipartFile chunk);

    /**
     * 查询上传进度（返回已上传的分片编号列表，用于断点续传）
     */
    UploadProgressVO getUploadProgress(String uploadId, String fileKey);

    /**
     * 完成分片上传，合并所有分片，返回文件最终访问 URL
     */
    String completeMultipartUpload(String uploadId, String fileKey);

    /**
     * 取消分片上传，释放 COS 临时存储，清理 Redis 状态
     */
    void abortMultipartUpload(String uploadId, String fileKey);
}

