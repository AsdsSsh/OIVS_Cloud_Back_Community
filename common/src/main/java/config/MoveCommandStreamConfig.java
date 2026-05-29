package config;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.jedis.JedisClientConfiguration;
import org.springframework.data.redis.connection.jedis.JedisConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.time.Duration;

/**
 * Redis Stream 基础设施配置。
 * <p>
 * 创建专用于 Stream 的 {@link JedisConnectionFactory} 和 {@link StringRedisTemplate}，
 * 使得不同模块即使使用不同 Redis database，也能共享同一个 Stream 通道。
 * <p>
 * <b>Redis DB 分配规范：</b>
 * <ul>
 *   <li>DB 10 — Redis Stream 消息总线，所有服务共用，禁止在此 DB 写入业务 Key</li>
 *   <li>DB 11 — core-equipment 业务数据（device:online:*  device:cameras:*）</li>
 *   <li>DB 12 — network-gateway 业务数据（gateway:login:token:*  gateway:route:*）</li>
 *   <li>DB 13 — user-auth 业务数据（预留）</li>
 *   <li>DB 14 — handheld-terminal 业务数据</li>
 *   <li>DB 15 — message-engine 业务数据</li>
 * </ul>
 * <p>
 * Stream 统一写入 {@code redis.stream.database}（默认 10），保证生产者和消费者操作同一个 Stream。
 * <p>
 * 同时创建 {@code @Primary} 的默认连接工厂和模板，供各服务自身业务使用
 * （读取 {@code spring.data.redis.database}，每个服务配置自己的业务 DB 编号）。
 */
@Configuration
public class MoveCommandStreamConfig {

    @Value("${spring.data.redis.host:localhost}")
    private String host;

    @Value("${spring.data.redis.port:6379}")
    private int port;

    @Value("${spring.data.redis.password:}")
    private String password;

    @Value("${spring.data.redis.database:0}")
    private int defaultDatabase;

    @Value("${redis.stream.database:10}")
    private int streamDatabase;

    @Value("${redis.equipment.database:11}")
    private int equipmentDatabase;

    // ==================== 默认（Primary）连接 ====================

    /**
     * 默认 RedisConnectionFactory，标记为 @Primary。
     * Spring Boot 的 RedisAutoConfiguration 会基于此自动创建 stringRedisTemplate。
     */
    @Primary
    @Bean("defaultRedisConnectionFactory")
    public JedisConnectionFactory defaultRedisConnectionFactory() {
        return buildConnectionFactory(defaultDatabase);
    }

    /**
     * 默认 StringRedisTemplate，标记为 @Primary。
     * 所有未加 @Qualifier 的 StringRedisTemplate 注入都会使用此 Bean。
     * 使用独立名称避免与 Spring Boot 自动配置的 stringRedisTemplate 冲突。
     */
    @Primary
    @Bean("defaultStringRedisTemplate")
    public StringRedisTemplate defaultStringRedisTemplate(
            @Qualifier("defaultRedisConnectionFactory") JedisConnectionFactory factory) {
        return new StringRedisTemplate(factory);
    }


    // ==================== Stream 专用连接 ====================

    @Bean("streamRedisConnectionFactory")
    public JedisConnectionFactory streamRedisConnectionFactory() {
        return buildConnectionFactory(streamDatabase);
    }

    @Bean("streamRedisTemplate")
    public StringRedisTemplate streamRedisTemplate(
            @Qualifier("streamRedisConnectionFactory") JedisConnectionFactory factory) {
        return new StringRedisTemplate(factory);
    }

    // ==================== core-equipment 业务连接（DB 11） ====================

    /**
     * 连接 core-equipment 业务 Redis（DB 11），
     * 用于跨模块读取 device:online:*、device:cameras:* 等 Key。
     */
    @Bean("equipmentRedisConnectionFactory")
    public JedisConnectionFactory equipmentRedisConnectionFactory() {
        return buildConnectionFactory(equipmentDatabase);
    }

    @Bean("equipmentRedisTemplate")
    public StringRedisTemplate equipmentRedisTemplate(
            @Qualifier("equipmentRedisConnectionFactory") JedisConnectionFactory factory) {
        return new StringRedisTemplate(factory);
    }

    // ==================== 内部方法 ====================

    private JedisConnectionFactory buildConnectionFactory(int database) {
        RedisStandaloneConfiguration standaloneConfig = new RedisStandaloneConfiguration();
        standaloneConfig.setHostName(host);
        standaloneConfig.setPort(port);
        if (password != null && !password.isBlank()) {
            standaloneConfig.setPassword(password);
        }
        standaloneConfig.setDatabase(database);

        JedisClientConfiguration clientConfig = JedisClientConfiguration.builder()
                .connectTimeout(Duration.ofSeconds(5))
                .readTimeout(Duration.ofSeconds(5))
                .usePooling()
                .build();

        return new JedisConnectionFactory(standaloneConfig, clientConfig);
    }
}
