# 先下载依赖

go mod tidy

# 编译为 Linux amd64 静态二进制（服务器常见架构）

$env:CGO_ENABLED="0"
$env:GOOS="linux"
$env:GOARCH="amd64"
go build -trimpath -ldflags="-s -w" -o network-gateway-go ./cmd/gateway
