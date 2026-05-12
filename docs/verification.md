# 验证说明

## 自动化测试

执行：

```powershell
.\scripts\test.ps1
```

测试脚本会：

1. 将主代码编译到 `out`。
2. 将测试代码编译到 `out-test`。
3. 启用断言运行 `com.example.rpc.tests.FrameworkTestMain`。

当前覆盖内容：

- 本地组件扫描与依赖注入。
- 在本地上下文中误用 `@RpcReference` 时的错误提示。
- 服务发现缓存回退。
- 真实 Registry + Provider + Client 的 RPC 调用链路。

## 本地演示检查

执行：

```powershell
.\scripts\run.ps1 com.example.rpc.market.MarketApplicationMain out out\app-local.properties demo
```

预期结果：

- 应用运行在 `local` 模式。
- 输出包含登录、搜索、详情、预览、提交和看板等交易操作。
- Provider 标识为 `local-app`。

## 本机 RPC 检查

执行：

```powershell
.\scripts\start-rpc-demo.ps1 -KeepAlive demo
.\scripts\status-rpc-demo.ps1
```

预期结果：

- Registry 监听 `18080`。
- Provider `node-a` 监听 `19091`。
- Provider `node-b` 监听 `19092`。
- RPC 演示输出中可以看到远程 Provider 节点返回的结果。

结束后停止本机演示进程：

```powershell
.\scripts\stop-rpc-demo.ps1
```

## 故障切换检查

1. 使用 `-KeepAlive` 启动本机 RPC 演示。
2. 执行 `.\scripts\start-rpc-console.ps1` 打开控制台。
3. 切换到 `rpc` 模式。
4. 成功执行一次业务操作。
5. 在控制台中停止一个本机模拟 Provider。
6. 再执行一次 RPC 操作。

预期结果：

- 只要还剩一个 Provider，业务操作仍然成功。
- 最近 RPC 日志显示调用切换到了剩余 Provider。
- 如果两个 Provider 都停止，控制台会提示没有可用 Provider。

## Registry 失效感知检查

Provider 故障有两个可观察时间点：

- 客户端侧的重试和故障切换会在传输失败后立即发生。
- Registry 侧的清理会延迟到 `registry.expiry-ms` 之后。

默认时间配置：

- `registry.heartbeat-ms=3000`
- `registry.expiry-ms=10000`

停止一个 Provider 后，通常需要等待约 10 到 12 秒，才适合观察它是否从 Registry 服务列表中消失。
