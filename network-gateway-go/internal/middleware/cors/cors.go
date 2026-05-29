package cors

import (
	"net/http"
	"strconv"

	"github.com/ovis/cloud/network-gateway-go/internal/config"
)

// New 复刻 Spring CorsGlobalConfig 的等价行为：
//   - allowedOriginPatterns: "*"
//   - allowed methods/headers: "*"
//   - allowCredentials: true
//   - exposedHeaders: "*"
//   - maxAge: 3600
//
// 由于 allowCredentials=true 时不能用 "*"，回显 Origin。
func New(cfg config.CORSCfg) func(http.Handler) http.Handler {
	maxAge := strconv.Itoa(cfg.MaxAgeSeconds)
	return func(next http.Handler) http.Handler {
		return http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
			origin := r.Header.Get("Origin")
			h := w.Header()
			if origin != "" {
				h.Set("Access-Control-Allow-Origin", origin)
				h.Add("Vary", "Origin")
			}
			if cfg.AllowCredentials {
				h.Set("Access-Control-Allow-Credentials", "true")
			}
			if r.Method == http.MethodOptions {
				if reqMethod := r.Header.Get("Access-Control-Request-Method"); reqMethod != "" {
					h.Set("Access-Control-Allow-Methods", "GET,POST,PUT,DELETE,PATCH,HEAD,OPTIONS")
				}
				if reqHeaders := r.Header.Get("Access-Control-Request-Headers"); reqHeaders != "" {
					h.Set("Access-Control-Allow-Headers", reqHeaders)
				} else {
					h.Set("Access-Control-Allow-Headers", "*")
				}
				h.Set("Access-Control-Max-Age", maxAge)
				h.Set("Access-Control-Expose-Headers", "*")
				w.WriteHeader(http.StatusNoContent)
				return
			}
			h.Set("Access-Control-Expose-Headers", "*")
			next.ServeHTTP(w, r)
		})
	}
}
