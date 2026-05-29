package config

import (
	"encoding/base64"
	"fmt"
	"os"
	"time"

	"gopkg.in/yaml.v3"
)

type ServerCfg struct {
	Address      string        `yaml:"address"`
	ReadTimeout  time.Duration `yaml:"read_timeout"`
	WriteTimeout time.Duration `yaml:"write_timeout"`
	IdleTimeout  time.Duration `yaml:"idle_timeout"`
}

type JWTCfg struct {
	Secret string `yaml:"secret"`
	Issuer string `yaml:"issuer"`
}

type AuthCfg struct {
	JWT JWTCfg `yaml:"jwt"`
}

type RedisCfg struct {
	Addr            string        `yaml:"addr"`
	Password        string        `yaml:"password"`
	DB              int           `yaml:"db"`
	DialTimeout     time.Duration `yaml:"dial_timeout"`
	ReadTimeout     time.Duration `yaml:"read_timeout"`
	WriteTimeout    time.Duration `yaml:"write_timeout"`
	PoolSize        int           `yaml:"pool_size"`
	MinIdleConns    int           `yaml:"min_idle_conns"`
	LoginTTLSeconds int           `yaml:"login_ttl_seconds"`
	LoginKeyPrefix  string        `yaml:"login_key_prefix"`
}

type CORSCfg struct {
	AllowOriginPatterns []string `yaml:"allow_origin_patterns"`
	AllowCredentials    bool     `yaml:"allow_credentials"`
	MaxAgeSeconds       int      `yaml:"max_age_seconds"`
}

type RouteCfg struct {
	ID             string            `yaml:"id"`
	Prefix         string            `yaml:"prefix"`
	Upstream       string            `yaml:"upstream"`
	Websocket      bool              `yaml:"websocket"`
	RequestHeaders map[string]string `yaml:"request_headers"`
}

type GatewayAuthCfg struct {
	WhiteList []string `yaml:"white_list"`
}

type Config struct {
	Server  ServerCfg  `yaml:"server"`
	Auth    AuthCfg    `yaml:"auth"`
	Redis   RedisCfg   `yaml:"redis"`
	CORS    CORSCfg    `yaml:"cors"`
	Routes  []RouteCfg `yaml:"routes"`
	Gateway struct {
		Auth GatewayAuthCfg `yaml:"auth"`
	} `yaml:"gateway"`
}

// Load 读取并解析 YAML 配置。
func Load(path string) (*Config, error) {
	raw, err := os.ReadFile(path)
	if err != nil {
		return nil, fmt.Errorf("read config: %w", err)
	}
	var c Config
	if err := yaml.Unmarshal(raw, &c); err != nil {
		return nil, fmt.Errorf("parse config: %w", err)
	}
	return &c, nil
}

// SecretBytes 与 Java JwtHelper.normalizeSecret 行为一致：
// 先尝试 Base64 解码，失败则按 UTF-8 字节使用。
func (c *Config) SecretBytes() ([]byte, error) {
	if c.Auth.JWT.Secret == "" {
		return nil, fmt.Errorf("jwt secret must not be empty")
	}
	if b, err := base64.StdEncoding.DecodeString(c.Auth.JWT.Secret); err == nil {
		return b, nil
	}
	return []byte(c.Auth.JWT.Secret), nil
}
