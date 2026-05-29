package wsproxy

import (
	"fmt"
	"io"
	"log/slog"
	"net/http"
	"net/url"
	"strings"
	"sync"
	"time"

	"github.com/gorilla/websocket"
)

// New 构建 WebSocket 反向代理 handler：客户端 <-> gateway <-> upstream
// upstream 形如 ws://Handheld:8086，path/query 透传。
func New(upstream string, extraHeaders map[string]string, log *slog.Logger) (http.Handler, error) {
	target, err := url.Parse(upstream)
	if err != nil {
		return nil, fmt.Errorf("parse upstream %q: %w", upstream, err)
	}
	upgrader := &websocket.Upgrader{
		CheckOrigin:     func(r *http.Request) bool { return true },
		ReadBufferSize:  16 * 1024,
		WriteBufferSize: 16 * 1024,
	}
	dialer := &websocket.Dialer{
		HandshakeTimeout: 15 * time.Second,
		ReadBufferSize:   16 * 1024,
		WriteBufferSize:  16 * 1024,
	}

	return http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		// 拼接上游 URL
		dst := *target
		dst.Path = singleJoiningSlash(target.Path, r.URL.Path)
		dst.RawQuery = r.URL.RawQuery

		// 透传请求头（不能透传 Hop-by-hop 与 WebSocket 握手专属头）
		header := http.Header{}
		copyHeader(header, r.Header)
		for _, h := range wsHopHeaders {
			header.Del(h)
		}
		for k, v := range extraHeaders {
			header.Set(k, v)
		}

		upstreamConn, resp, err := dialer.Dial(dst.String(), header)
		if err != nil {
			if resp != nil {
				copyHeader(w.Header(), resp.Header)
				w.WriteHeader(resp.StatusCode)
				_, _ = io.Copy(w, resp.Body)
				_ = resp.Body.Close()
				return
			}
			log.Warn("ws upstream dial failed", "url", dst.String(), "err", err)
			http.Error(w, "ws upstream unavailable: "+err.Error(), http.StatusBadGateway)
			return
		}
		defer upstreamConn.Close()

		clientConn, err := upgrader.Upgrade(w, r, nil)
		if err != nil {
			log.Warn("ws client upgrade failed", "err", err)
			return
		}
		defer clientConn.Close()

		pipe(clientConn, upstreamConn, log)
	}), nil
}

var wsHopHeaders = []string{
	"Upgrade",
	"Connection",
	"Sec-Websocket-Key",
	"Sec-Websocket-Version",
	"Sec-Websocket-Extensions",
	"Sec-Websocket-Protocol",
	"Sec-Websocket-Accept",
}

func copyHeader(dst, src http.Header) {
	for k, vs := range src {
		for _, v := range vs {
			dst.Add(k, v)
		}
	}
}

func singleJoiningSlash(a, b string) string {
	aslash := strings.HasSuffix(a, "/")
	bslash := strings.HasPrefix(b, "/")
	switch {
	case aslash && bslash:
		return a + b[1:]
	case !aslash && !bslash:
		return a + "/" + b
	}
	return a + b
}

// pipe 在两端 ws 连接之间双向转发消息，任一端断开即关闭。
func pipe(a, b *websocket.Conn, log *slog.Logger) {
	var wg sync.WaitGroup
	wg.Add(2)
	go forward(a, b, &wg, log)
	go forward(b, a, &wg, log)
	wg.Wait()
}

func forward(src, dst *websocket.Conn, wg *sync.WaitGroup, log *slog.Logger) {
	defer wg.Done()
	defer func() {
		// 主动给对端发关闭帧
		_ = dst.WriteControl(websocket.CloseMessage,
			websocket.FormatCloseMessage(websocket.CloseNormalClosure, ""),
			time.Now().Add(time.Second))
	}()
	for {
		mt, msg, err := src.ReadMessage()
		if err != nil {
			if !websocket.IsCloseError(err, websocket.CloseNormalClosure, websocket.CloseGoingAway) {
				log.Debug("ws read end", "err", err)
			}
			return
		}
		if err := dst.WriteMessage(mt, msg); err != nil {
			log.Debug("ws write end", "err", err)
			return
		}
	}
}
