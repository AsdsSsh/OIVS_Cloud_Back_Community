package auth

import (
	"context"
	"encoding/json"
	"errors"
	"log/slog"
	"net/http"
	"path"
	"strings"
	"time"

	"github.com/golang-jwt/jwt/v5"
	"github.com/ovis/cloud/network-gateway-go/internal/config"
	redisstore "github.com/ovis/cloud/network-gateway-go/internal/store/redis"
)

// 与 Java 网关透传给下游的请求头保持一致。
const (
	HeaderUserID    = "X-User-Id"
	HeaderUserToken = "X-User-Token"
)

// Result 与 common/model/statics/Result 的 JSON 字段对齐。
type Result struct {
	State       int    `json:"state"`
	Description string `json:"description"`
	Receive     any    `json:"receive"`
}

type Middleware struct {
	secret    []byte
	issuer    string
	whiteList []string
	store     *redisstore.Client
	log       *slog.Logger
}

func New(cfg *config.Config, store *redisstore.Client, log *slog.Logger) (*Middleware, error) {
	secret, err := cfg.SecretBytes()
	if err != nil {
		return nil, err
	}
	return &Middleware{
		secret:    secret,
		issuer:    cfg.Auth.JWT.Issuer,
		whiteList: cfg.Gateway.Auth.WhiteList,
		store:     store,
		log:       log,
	}, nil
}

// Handler 复刻 AuthGlobalFilter 的过滤顺序：
//  1. 白名单 -> 放行
//  2. 缺 Authorization -> 401
//  3. JWT 解析失败 / 过期 -> 401
//  4. 通过 -> 注入 X-User-Id / X-User-Token，写入 Redis 登录态
func (m *Middleware) Handler(next http.Handler) http.Handler {
	return http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		reqPath := r.URL.Path
		if m.isWhiteListed(reqPath) {
			next.ServeHTTP(w, r)
			return
		}

		authHeader := r.Header.Get("Authorization")
		if strings.TrimSpace(authHeader) == "" {
			m.log.Warn("missing Authorization", "path", reqPath)
			m.unauthorized(w, "未提供认证令牌")
			return
		}
		token := strings.TrimSpace(authHeader)
		if strings.HasPrefix(token, "Bearer ") {
			token = strings.TrimSpace(token[7:])
		}

		claims, err := m.parse(token)
		if err != nil {
			if errors.Is(err, jwt.ErrTokenExpired) {
				m.log.Warn("token expired", "path", reqPath)
				m.unauthorized(w, "认证令牌已过期")
				return
			}
			m.log.Warn("token invalid", "path", reqPath, "err", err)
			m.unauthorized(w, "认证令牌无效")
			return
		}

		userID, _ := claims.GetSubject()
		r.Header.Set(HeaderUserID, userID)
		r.Header.Set(HeaderUserToken, token)

		// 检查重复登录：若 Redis 中存在不同 token 则下线旧会话，再写入当前 token。
		go m.refreshLoginState(userID, token)

		next.ServeHTTP(w, r)
	})
}

func (m *Middleware) refreshLoginState(userID, token string) {
	ctx, cancel := context.WithTimeout(context.Background(), 3*time.Second)
	defer cancel()
	if existing, err := m.store.GetLoginToken(ctx, userID); err == nil && existing != "" && existing != token {
		m.log.Info("duplicate login, kicking previous", "userId", userID)
		_ = m.store.DelLoginToken(ctx, userID)
	}
	if err := m.store.SetLoginToken(ctx, userID, token); err != nil {
		m.log.Warn("redis set login state failed", "userId", userID, "err", err)
	}
}

func (m *Middleware) parse(token string) (jwt.Claims, error) {
	parsed, err := jwt.ParseWithClaims(token, jwt.MapClaims{}, func(t *jwt.Token) (interface{}, error) {
		if _, ok := t.Method.(*jwt.SigningMethodHMAC); !ok {
			return nil, errors.New("unexpected signing method")
		}
		return m.secret, nil
	}, jwt.WithIssuer(m.issuer))
	if err != nil {
		return nil, err
	}
	if !parsed.Valid {
		return nil, errors.New("invalid token")
	}
	return parsed.Claims, nil
}

// isWhiteListed 实现与 Spring AntPathMatcher 等价的子集：支持单段 * 与跨段 **。
func (m *Middleware) isWhiteListed(p string) bool {
	for _, pattern := range m.whiteList {
		if antMatch(pattern, p) {
			return true
		}
	}
	return false
}

func (m *Middleware) unauthorized(w http.ResponseWriter, msg string) {
	w.Header().Set("Content-Type", "application/json;charset=UTF-8")
	w.WriteHeader(http.StatusUnauthorized)
	_ = json.NewEncoder(w).Encode(Result{State: 401, Description: "Authorization invalid.", Receive: msg})
}

// antMatch 支持 Ant 风格通配：
//   - **  匹配任意多段（含 0 段）
//   - *   仅匹配单段中的任意字符
//
// 通过递归回溯实现，足以覆盖 application.yml 中的白名单形态。
func antMatch(pattern, p string) bool {
	patSegs := splitPath(pattern)
	pSegs := splitPath(p)
	return matchSegs(patSegs, pSegs)
}

func splitPath(s string) []string {
	s = strings.Trim(s, "/")
	if s == "" {
		return nil
	}
	return strings.Split(s, "/")
}

func matchSegs(pat, in []string) bool {
	switch {
	case len(pat) == 0:
		return len(in) == 0
	case pat[0] == "**":
		// ** 吸收 0..N 段
		for i := 0; i <= len(in); i++ {
			if matchSegs(pat[1:], in[i:]) {
				return true
			}
		}
		return false
	case len(in) == 0:
		return false
	default:
		ok, _ := path.Match(pat[0], in[0])
		if !ok {
			return false
		}
		return matchSegs(pat[1:], in[1:])
	}
}
