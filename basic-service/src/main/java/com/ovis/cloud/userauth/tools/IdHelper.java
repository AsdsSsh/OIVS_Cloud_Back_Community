package com.ovis.cloud.userauth.tools;

import java.security.SecureRandom;

/**
 * 短 ID 生成器，用于租户 ID
 * <p>格式：时间戳（base36，6-7位）+ 随机字母数字（9位），总长 ≈ 16 字符，全小写字母+数字。</p>
 */
public final class IdHelper {

    private static final String ALPHABET = "0123456789abcdefghijklmnopqrstuvwxyz";
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final int RANDOM_PART_LENGTH = 9;

    private IdHelper() {}

    /**
     * 生成一个短唯一 ID（约 16 个字符）
     */
    public static String nextId() {
        String timePart = Long.toString(System.currentTimeMillis(), 36);
        StringBuilder sb = new StringBuilder(timePart);
        for (int i = 0; i < RANDOM_PART_LENGTH; i++) {
            sb.append(ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length())));
        }
        return sb.toString();
    }
}
