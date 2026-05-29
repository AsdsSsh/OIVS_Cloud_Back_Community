package config;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtBuilder;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.security.Keys;
import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.Map;

/**
 * JWT 工具类（公共模块）
 * <p>
 * 各微服务通过 application.yml 中的 auth.jwt.* 配置来初始化。
 * 需要生成令牌的服务配置 expiration-seconds；只做校验的服务可不配置。
 */
@Component
public class JwtHelper {

    @Value("${auth.jwt.secret}")
    private String secret;

    @Value("${auth.jwt.expiration-seconds:0}")
    private long expirationSeconds;

    @Value("${auth.jwt.issuer}")
    private String issuer;

    private SecretKey secretKey;

    @PostConstruct
    public void init() {
        byte[] keyBytes = normalizeSecret(secret);
        this.secretKey = Keys.hmacShaKeyFor(keyBytes);
    }

    /**
     * 生成 JWT（仅 subject，无额外 claims）
     */
    public String generateToken(String subject) {
        return generateToken(subject, Map.of());
    }

    /**
     * 生成 JWT（带额外 claims）
     */
    public String generateToken(String subject, Map<String, Object> claims) {
        Instant now = Instant.now();
        JwtBuilder builder = Jwts.builder()
                .setSubject(subject)
                .setIssuer(issuer)
                .setIssuedAt(Date.from(now))
                .setExpiration(Date.from(now.plusSeconds(expirationSeconds)))
                .signWith(secretKey, SignatureAlgorithm.HS256);
        if (claims != null && !claims.isEmpty()) {
            builder.addClaims(claims);
        }
        return builder.compact();
    }

    /**
     * 解析 JWT 并返回 Claims
     */
    public Claims parseClaims(String token) {
        return Jwts.parserBuilder()
                .setSigningKey(secretKey)
                .requireIssuer(issuer)
                .build()
                .parseClaimsJws(token)
                .getBody();
    }

    /**
     * 从令牌中提取 subject（通常为 userId）
     */
    public String getSubject(String token) {
        return parseClaims(token).getSubject();
    }

    /**
     * 校验令牌是否有效
     */
    public boolean isTokenValid(String token, String expectedSubject) {
        try {
            Claims claims = parseClaims(token);
            boolean subjectMatches = expectedSubject == null || expectedSubject.equals(claims.getSubject());
            return subjectMatches && !isExpired(claims);
        } catch (Exception ex) {
            return false;
        }
    }

    /**
     * 判断令牌是否已过期
     */
    public boolean isExpired(Claims claims) {
        Date exp = claims.getExpiration();
        return exp == null || exp.before(new Date());
    }

    /**
     * 标准化 secret：先尝试 Base64 解码，失败则使用 UTF-8 字节
     */
    private static byte[] normalizeSecret(String secret) {
        if (secret == null || secret.isEmpty()) {
            throw new IllegalArgumentException("JWT secret must not be empty");
        }
        try {
            return Base64.getDecoder().decode(secret);
        } catch (IllegalArgumentException ex) {
            return secret.getBytes(StandardCharsets.UTF_8);
        }
    }
}

