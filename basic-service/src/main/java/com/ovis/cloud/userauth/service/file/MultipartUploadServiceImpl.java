package com.ovis.cloud.userauth.service.file;

import com.ovis.cloud.userauth.config.COSConfig;
import com.ovis.cloud.userauth.model.file.dto.MultipartInitDTO;
import com.ovis.cloud.userauth.model.file.vo.MultipartInitVO;
import com.ovis.cloud.userauth.model.file.vo.PartUploadVO;
import com.ovis.cloud.userauth.model.file.vo.UploadProgressVO;
import com.qcloud.cos.COSClient;
import com.qcloud.cos.model.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

/**
 * 分片上传 / 断点续传服务实现
 *
 * Redis key 设计：
 *   cos:multipart:{uploadId}       → Hash { fileKey, bucketName, totalChunks, directory }
 *   cos:multipart:{uploadId}:parts → Hash { partNumber(String) → eTag }
 * TTL：24 小时自动过期
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MultipartUploadServiceImpl implements MultipartUploadServiceI {

    private final COSClient cosClient;
    private final COSConfig cosConfig;
    private final StringRedisTemplate redisTemplate;

    /** 推荐分片大小：5 MB（COS 要求除最后一片外每片 ≥ 1 MB） */
    private static final long CHUNK_SIZE = 5L * 1024 * 1024;

    /** 单次分片上传最大文件总大小：5 GB */
    private static final long MAX_TOTAL_SIZE = 5L * 1024 * 1024 * 1024;

    /** Redis key 前缀 */
    private static final String KEY_PREFIX = "cos:multipart:";

    /** Redis TTL：24 小时 */
    private static final long TTL_HOURS = 24;

    // ───────────────────────────────────── 1. 初始化 ─────────────────────────────────────

    @Override
    public MultipartInitVO initMultipartUpload(MultipartInitDTO dto) {
        if (dto.fileSize() > MAX_TOTAL_SIZE) {
            throw new IllegalArgumentException("文件大小超出限制（最大 5 GB）");
        }

        // 构建对象键
        String extension = "";
        if (dto.filename() != null && dto.filename().contains(".")) {
            extension = dto.filename().substring(dto.filename().lastIndexOf("."));
        }
        String folder = (dto.directory() != null && !dto.directory().isBlank())
                ? cosConfig.getFolderPrefix() + "/" + dto.directory()
                : cosConfig.getFolderPrefix();
        String fileKey = folder + "/" + UUID.randomUUID() + extension;

        // 向 COS 发起分片上传
        InitiateMultipartUploadRequest initRequest =
                new InitiateMultipartUploadRequest(cosConfig.getBucketName(), fileKey);
        ObjectMetadata metadata = new ObjectMetadata();
        metadata.setContentType(dto.contentType());
        initRequest.setObjectMetadata(metadata);

        InitiateMultipartUploadResult initResult = cosClient.initiateMultipartUpload(initRequest);
        String uploadId = initResult.getUploadId();

        // 计算总分片数
        int totalChunks = (int) Math.ceil((double) dto.fileSize() / CHUNK_SIZE);

        // 写入 Redis
        String metaKey = KEY_PREFIX + uploadId;
        String partsKey = KEY_PREFIX + uploadId + ":parts";
        Map<String, String> meta = new HashMap<>();
        meta.put("fileKey", fileKey);
        meta.put("bucketName", cosConfig.getBucketName());
        meta.put("totalChunks", String.valueOf(totalChunks));
        meta.put("directory", dto.directory() == null ? "" : dto.directory());
        redisTemplate.opsForHash().putAll(metaKey, meta);
        redisTemplate.expire(metaKey, TTL_HOURS, TimeUnit.HOURS);
        redisTemplate.opsForHash().put(partsKey, "_init", "1");
        redisTemplate.expire(partsKey, TTL_HOURS, TimeUnit.HOURS);

        log.info("分片上传初始化成功: uploadId={}, fileKey={}, totalChunks={}", uploadId, fileKey, totalChunks);
        return new MultipartInitVO(uploadId, fileKey, CHUNK_SIZE, totalChunks);
    }

    // ───────────────────────────────────── 2. 上传分片 ─────────────────────────────────────

    @Override
    public PartUploadVO uploadPart(String uploadId, String fileKey, int partNumber, MultipartFile chunk) {
        validateUploadContext(uploadId, fileKey);
        if (partNumber < 1 || partNumber > 10000) {
            throw new IllegalArgumentException("分片编号必须在 1 ~ 10000 之间");
        }
        if (chunk == null || chunk.isEmpty()) {
            throw new IllegalArgumentException("分片数据不能为空");
        }

        try {
            UploadPartRequest uploadPartRequest = new UploadPartRequest();
            uploadPartRequest.setBucketName(cosConfig.getBucketName());
            uploadPartRequest.setKey(fileKey);
            uploadPartRequest.setUploadId(uploadId);
            uploadPartRequest.setPartNumber(partNumber);
            uploadPartRequest.setInputStream(chunk.getInputStream());
            uploadPartRequest.setPartSize(chunk.getSize());

            UploadPartResult uploadPartResult = cosClient.uploadPart(uploadPartRequest);
            String eTag = uploadPartResult.getETag();

            // 记录到 Redis，刷新 TTL
            String partsKey = KEY_PREFIX + uploadId + ":parts";
            redisTemplate.opsForHash().put(partsKey, String.valueOf(partNumber), eTag);
            redisTemplate.expire(partsKey, TTL_HOURS, TimeUnit.HOURS);
            redisTemplate.expire(KEY_PREFIX + uploadId, TTL_HOURS, TimeUnit.HOURS);

            log.info("分片上传成功: uploadId={}, partNumber={}, eTag={}", uploadId, partNumber, eTag);
            return new PartUploadVO(partNumber, eTag, chunk.getSize());
        } catch (IOException e) {
            log.error("分片上传失败: {}", e.getMessage(), e);
            throw new RuntimeException("分片上传失败，请重试");
        }
    }

    // ───────────────────────────────────── 3. 查询进度 ─────────────────────────────────────

    @Override
    public UploadProgressVO getUploadProgress(String uploadId, String fileKey) {
        validateUploadContext(uploadId, fileKey);

        String partsKey = KEY_PREFIX + uploadId + ":parts";
        Map<Object, Object> partsMap = redisTemplate.opsForHash().entries(partsKey);

        List<Integer> uploadedParts = partsMap.keySet().stream()
                .map(Object::toString)
                .filter(k -> !k.equals("_init"))
                .map(Integer::parseInt)
                .sorted()
                .collect(Collectors.toList());

        String totalChunksStr = (String) redisTemplate.opsForHash()
                .get(KEY_PREFIX + uploadId, "totalChunks");
        int totalChunks = totalChunksStr != null ? Integer.parseInt(totalChunksStr) : 0;

        return new UploadProgressVO(uploadId, fileKey, uploadedParts, totalChunks);
    }

    // ───────────────────────────────────── 4. 合并分片 ─────────────────────────────────────

    @Override
    public String completeMultipartUpload(String uploadId, String fileKey) {
        validateUploadContext(uploadId, fileKey);

        String partsKey = KEY_PREFIX + uploadId + ":parts";
        Map<Object, Object> partsMap = redisTemplate.opsForHash().entries(partsKey);

        List<PartETag> partETags = partsMap.entrySet().stream()
                .filter(e -> !e.getKey().toString().equals("_init"))
                .map(e -> new PartETag(Integer.parseInt(e.getKey().toString()), e.getValue().toString()))
                .sorted(Comparator.comparingInt(PartETag::getPartNumber))
                .collect(Collectors.toList());

        if (partETags.isEmpty()) {
            throw new IllegalStateException("没有已上传的分片，无法合并");
        }

        CompleteMultipartUploadRequest completeRequest = new CompleteMultipartUploadRequest(
                cosConfig.getBucketName(), fileKey, uploadId, partETags);
        cosClient.completeMultipartUpload(completeRequest);

        cleanRedis(uploadId);

        String url = cosConfig.getBaseUrl() + fileKey;
        log.info("分片合并完成: url={}", url);
        return url;
    }

    // ───────────────────────────────────── 5. 取消上传 ─────────────────────────────────────

    @Override
    public void abortMultipartUpload(String uploadId, String fileKey) {
        validateUploadContext(uploadId, fileKey);

        AbortMultipartUploadRequest abortRequest =
                new AbortMultipartUploadRequest(cosConfig.getBucketName(), fileKey, uploadId);
        cosClient.abortMultipartUpload(abortRequest);

        cleanRedis(uploadId);
        log.info("分片上传已取消: uploadId={}", uploadId);
    }

    // ───────────────────────────────────── 私有工具 ─────────────────────────────────────

    private void validateUploadContext(String uploadId, String fileKey) {
        String metaKey = KEY_PREFIX + uploadId;
        String storedFileKey = (String) redisTemplate.opsForHash().get(metaKey, "fileKey");
        if (storedFileKey == null) {
            throw new IllegalArgumentException("uploadId 不存在或已过期，请重新初始化上传");
        }
        if (!storedFileKey.equals(fileKey)) {
            throw new IllegalArgumentException("fileKey 与 uploadId 不匹配");
        }
    }

    private void cleanRedis(String uploadId) {
        redisTemplate.delete(KEY_PREFIX + uploadId);
        redisTemplate.delete(KEY_PREFIX + uploadId + ":parts");
    }
}

