package logging

import (
	"log/slog"
	"net/http"
	"time"
)

// responseWriter 包装 http.ResponseWriter，捕获状态码和响应字节数。
type responseWriter struct {
	http.ResponseWriter
	status int
	bytes  int
}

func (rw *responseWriter) WriteHeader(code int) {
	rw.status = code
	rw.ResponseWriter.WriteHeader(code)
}

func (rw *responseWriter) Write(b []byte) (int, error) {
	n, err := rw.ResponseWriter.Write(b)
	rw.bytes += n
	return n, err
}

// New 返回访问日志中间件，每个请求记录：
//
//	method / path / query / remote-addr / status / latency / bytes / user-id
//
// 字段与 nginx access_log 风格对齐，便于后续导入日志系统。
func New(log *slog.Logger) func(http.Handler) http.Handler {
	return func(next http.Handler) http.Handler {
		return http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
			start := time.Now()
			rw := &responseWriter{ResponseWriter: w, status: http.StatusOK}

			next.ServeHTTP(rw, r)

			latency := time.Since(start)
			args := []any{
				"method", r.Method,
				"path", r.URL.Path,
				"remote", r.RemoteAddr,
				"status", rw.status,
				"latency_ms", latency.Milliseconds(),
				"bytes", rw.bytes,
			}
			// 如果 auth 中间件已注入 X-User-Id，一并记录（便于追溯用户行为）
			if uid := r.Header.Get("X-User-Id"); uid != "" {
				args = append(args, "user_id", uid)
			}
			if q := r.URL.RawQuery; q != "" {
				args = append(args, "query", q)
			}

			switch {
			case rw.status >= 500:
				log.Error("access", args...)
			case rw.status >= 400:
				log.Warn("access", args...)
			default:
				log.Info("access", args...)
			}
		})
	}
}
