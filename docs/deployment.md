# 部署说明

## 部署拓扑

远程 RPC 演示使用两台服务器和一台本地客户端机器。

- 服务器 A：`10.100.164.32`，运行 Registry 和 Provider `node-a`
- 服务器 B：`10.100.164.33`，运行 Provider `node-b`
- 本机：运行交互式控制台或 RPC 客户端

默认端口：

- Registry：`18080`
- Provider `node-a`：`19091`
- Provider `node-b`：`19092`

防火墙需要允许本机和服务器 B 访问服务器 A 的 `18080` 端口。本机还需要能访问 `10.100.164.32:19091` 和 `10.100.164.33:19092`。

## 部署脚本

在本机 Windows PowerShell 中执行：

```powershell
$env:RPC_DEPLOY_PASSWORD="your-server-password"
.\scripts\deploy-servers.ps1
```

脚本会完成：

1. 在本机编译项目。
2. 将编译产物和脚本复制到 `.runtime\deploy\bundle`。
3. 用服务器 A/B 的地址更新远程配置模板。
4. 将部署包上传到两台服务器的 `/root/distributed_2`。
5. 在服务器 A 启动 Registry 和 Provider `node-a`。
6. 在服务器 B 启动 Provider `node-b`。
7. 打印远程 Java 进程状态。

可以覆盖默认参数：

```powershell
.\scripts\deploy-servers.ps1 -ServerA 10.100.164.32 -ServerB 10.100.164.33 -RemoteDir /root/distributed_2
```

## 远程客户端控制台

部署完成后执行：

```powershell
.\scripts\start-rpc-console.ps1 -RpcConfig out\client-remote.properties
```

推荐检查：

1. 查看 Registry 服务列表，确认每个交易服务都注册了两个节点。
2. 在 `rpc` 模式下运行完整业务流程。
3. 停止一个 Provider，再执行 RPC 操作，验证故障切换。
4. 停止两个 Provider，确认无可用 Provider 的错误路径。

## 停止远程进程

```powershell
$env:RPC_DEPLOY_PASSWORD="your-server-password"
.\scripts\stop-servers.ps1
```

也可以按组件停止：

```powershell
.\scripts\stop-servers.ps1 -Components registry,provider-node-a
.\scripts\stop-servers.ps1 -Components provider-node-b
```

## 服务器手动命令

服务器 A：

```bash
cd /root/distributed_2
chmod +x scripts/remote-start-server-a.sh scripts/remote-stop.sh
scripts/remote-start-server-a.sh
```

服务器 B：

```bash
cd /root/distributed_2
chmod +x scripts/remote-start-server-b.sh scripts/remote-stop.sh
scripts/remote-start-server-b.sh
```

在任意服务器停止本项目进程：

```bash
cd /root/distributed_2
scripts/remote-stop.sh
```

## 配置注意事项

- `client-remote.properties` 指向服务器 A 上的 Registry。
- `provider-server-a.properties` 使用 `provider.host=10.100.164.32` 注册 Provider `node-a`。
- `provider-server-b.properties` 使用 `provider.host=10.100.164.33` 注册 Provider `node-b`。
- 本教学项目中的 Registry 是单点。如果 Registry 不可用，且客户端没有可用缓存 Provider，新的服务发现将无法成功。
