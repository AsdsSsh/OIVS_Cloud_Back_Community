package router

import (
	"fmt"
	"log/slog"
	"net/http"
	"strings"

	"github.com/go-chi/chi/v5"
	"github.com/ovis/cloud/network-gateway-go/internal/config"
	"github.com/ovis/cloud/network-gateway-go/internal/handler/health"
	authmw "github.com/ovis/cloud/network-gateway-go/internal/middleware/auth"
	corsmw "github.com/ovis/cloud/network-gateway-go/internal/middleware/cors"
	logmw "github.com/ovis/cloud/network-gateway-go/internal/middleware/logging"
	httpproxy "github.com/ovis/cloud/network-gateway-go/internal/proxy/http"
	wsproxy "github.com/ovis/cloud/network-gateway-go/internal/proxy/ws"
	redisstore "github.com/ovis/cloud/network-gateway-go/internal/store/redis"
)

// Build 组装根 mux：
//
//	middleware: CORS -> Auth(JWT + Redis 登录态)
//	routes:     /network-gateway/health + 配置驱动的 prefix 路由
func Build(cfg *config.Config, store *redisstore.Client, log *slog.Logger) (http.Handler, error) {
	r := chi.NewRouter()

	authMW, err := authmw.New(cfg, store, log)
	if err != nil {
		return nil, err
	}

	r.Use(logmw.New(log)) // 最外层：记录所有请求（含 4xx/5xx）
	r.Use(corsmw.New(cfg.CORS))
	r.Use(authMW.Handler)

	// 健康检查（同时被白名单覆盖）
	r.Handle("/network-gateway/health", health.Handler())

	for _, rt := range cfg.Routes {
		prefix := rt.Prefix
		if !strings.HasSuffix(prefix, "/") {
			prefix += "/"
		}
		var h http.Handler
		if rt.Websocket {
			h, err = wsproxy.New(rt.Upstream, rt.RequestHeaders, log)
		} else {
			h, err = httpproxy.New(rt.Upstream, rt.RequestHeaders)
		}
		if err != nil {
			return nil, fmt.Errorf("route %s: %w", rt.ID, err)
		}
		// chi 的 Handle("/auth/*", ...) 形态：保留完整 URL.Path 透传给上游
		pattern := prefix + "*"
		log.Info("register route", "id", rt.ID, "pattern", pattern, "upstream", rt.Upstream, "ws", rt.Websocket)
		r.Handle(pattern, h)
	}
	return r, nil
}
