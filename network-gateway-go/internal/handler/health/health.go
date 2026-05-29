package health

import (
	"encoding/json"
	"net/http"
	"time"
)

// 路由：GET /network-gateway/health
// 对齐 Java HealthController 返回的 Result<String> 结构。
type result struct {
	State       int    `json:"state"`
	Description string `json:"description"`
	Receive     string `json:"receive"`
}

func Handler() http.Handler {
	return http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		w.Header().Set("Content-Type", "application/json;charset=UTF-8")
		_ = json.NewEncoder(w).Encode(result{
			State:       200,
			Description: "success",
			Receive:     time.Now().Format("2006-01-02T15:04:05.000000000"),
		})
	})
}
