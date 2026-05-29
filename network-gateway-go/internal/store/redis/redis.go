package redis

import (
	"context"
	"time"

	"github.com/ovis/cloud/network-gateway-go/internal/config"
	rdb "github.com/redis/go-redis/v9"
)

// Client 封装登录态相关的 Redis 操作，键格式与 RedisDefaultConfig 一致：
//
//	gateway:login:token + <userId>
type Client struct {
	c        *rdb.Client
	prefix   string
	loginTTL time.Duration
}

func New(cfg config.RedisCfg) *Client {
	c := rdb.NewClient(&rdb.Options{
		Addr:         cfg.Addr,
		Password:     cfg.Password,
		DB:           cfg.DB,
		DialTimeout:  cfg.DialTimeout,
		ReadTimeout:  cfg.ReadTimeout,
		WriteTimeout: cfg.WriteTimeout,
		PoolSize:     cfg.PoolSize,
		MinIdleConns: cfg.MinIdleConns,
	})
	return &Client{
		c:        c,
		prefix:   cfg.LoginKeyPrefix,
		loginTTL: time.Duration(cfg.LoginTTLSeconds) * time.Second,
	}
}

func (c *Client) key(userID string) string { return c.prefix + userID }

func (c *Client) GetLoginToken(ctx context.Context, userID string) (string, error) {
	v, err := c.c.Get(ctx, c.key(userID)).Result()
	if err == rdb.Nil {
		return "", nil
	}
	return v, err
}

func (c *Client) SetLoginToken(ctx context.Context, userID, token string) error {
	return c.c.Set(ctx, c.key(userID), token, c.loginTTL).Err()
}

func (c *Client) DelLoginToken(ctx context.Context, userID string) error {
	return c.c.Del(ctx, c.key(userID)).Err()
}

func (c *Client) Ping(ctx context.Context) error { return c.c.Ping(ctx).Err() }

func (c *Client) Close() error { return c.c.Close() }
