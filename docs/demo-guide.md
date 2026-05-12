# 演示指南

## 1. 编译

```powershell
.\scripts\build.ps1
```

该脚本会把 `src/main/java` 编译到 `out`，并把 `src/main/resources` 复制到 `out`。

## 2. 本地非 RPC 演示

```powershell
.\scripts\run.ps1 com.example.rpc.market.MarketApplicationMain out out\app-local.properties demo
```

这一步用于证明交易业务流程不依赖 RPC 运行时也可以独立执行。

预期现象：

- 应用运行在 `local` 模式。
- 服务调用停留在同一个 JVM 内。
- 输出包含登录、商品搜索、商品详情、订单预览、订单提交和卖家看板。

## 3. 本机 RPC 演示

```powershell
.\scripts\start-rpc-demo.ps1 -KeepAlive demo
```

脚本会启动：

- Registry：`127.0.0.1:18080`
- Provider `node-a`：`127.0.0.1:19091`
- Provider `node-b`：`127.0.0.1:19092`

随后脚本会使用 `out\app-rpc.properties` 通过 `MarketApplicationMain` 运行 RPC 版本交易演示。

如果后续还要打开控制台，使用 `-KeepAlive` 保持 Registry 和 Provider 进程运行。没有该参数时，演示结束后脚本会自动清理本机 RPC 进程。

## 4. 交互式控制台

```powershell
.\scripts\start-rpc-console.ps1
```

推荐演示流程：

1. 查看 Registry 中已注册的服务。
2. 查看 Registry 和 Provider 节点状态。
3. 切换到 `local` 模式，运行完整业务流程。
4. 切换到 `rpc` 模式，运行完整业务流程。
5. 查看最近 RPC 调用日志。
6. 在控制台中停止一个本机模拟 Provider。
7. 再执行一次 RPC 操作，观察请求切换到剩余 Provider。
8. 停止另一个 Provider，确认无可用 Provider 的错误路径。

## 5. 状态检查与清理

查看本机 RPC 状态：

```powershell
.\scripts\status-rpc-demo.ps1
```

查看本机 RPC 进程最近日志：

```powershell
.\scripts\status-rpc-demo.ps1 -ShowLogs
```

停止本机 RPC 进程：

```powershell
.\scripts\stop-rpc-demo.ps1
```

## 6. 远程演示

最终远程 RPC 演示使用如下拓扑：

- 服务器 A 运行 Registry 和 Provider `node-a`。
- 服务器 B 运行 Provider `node-b`。
- 本机使用 `out\client-remote.properties` 运行控制台。

部署细节见 `docs/deployment.md`。
