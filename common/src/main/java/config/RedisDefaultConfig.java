package config;

public final class RedisDefaultConfig {


        public static final String REDIS_KEY_PREFIX_FOR_LOGIN = "gateway:login:token";
        public static final String REDIS_KEY_PREFIX = "gateway:route:";
        public static final String REDIS_KEY_ALL_ROUTES = "gateway:routes";

        // 用户在线信息缓存,存储最新 Redis Stream 异步消息, TODO 过期时间暂时设置的很长
        public static final String REDIS_KEY_DEVICE_ID = "core-equipement:deviceid:";

        public static final Integer REDIS_EXPIRE_SECONDS_FOR_LOGIN = 60 * 60 * 24; // 24小时过期
}
