package httpproxy

import (
	"fmt"
	"net/http"
	"net/http/httputil"
	"net/url"
	"strings"
)

// New 构建反向代理 handler：
//   - 透传原始请求路径与查询串到上游（Spring Cloud Gateway 默认 stripPrefix=0 行为一致）
//   - 注入静态请求头（如 X-Request-Source: gateway）
//   - 保留来自 Auth 中间件注入的 X-User-Id / X-User-Token
func New(upstream string, extraHeaders map[string]string) (http.Handler, error) {
	target, err := url.Parse(upstream)
	if err != nil {
		return nil, fmt.Errorf("parse upstream %q: %w", upstream, err)
	}
	rp := httputil.NewSingleHostReverseProxy(target)
	defaultDirector := rp.Director
	rp.Director = func(r *http.Request) {
		defaultDirector(r)
		// httputil 默认会设置 Host=target.Host，这里保持
		r.Host = target.Host
		for k, v := range extraHeaders {
			r.Header.Set(k, v)
		}
		// 清理 hop-by-hop 头（reverseproxy 已做大部分，这里补 Connection 中列出的）
		stripHopByHop(r.Header)
	}
	rp.ErrorHandler = func(w http.ResponseWriter, r *http.Request, err error) {
		http.Error(w, "bad gateway: "+err.Error(), http.StatusBadGateway)
	}
	return rp, nil
}

func stripHopByHop(h http.Header) {
	for _, k := range strings.Split(h.Get("Connection"), ",") {
		if name := strings.TrimSpace(k); name != "" {
			h.Del(name)
		}
	}
}
