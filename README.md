# 透明 RPC 校园二手交易系统

本项目是一个基于纯 JDK 21 实现的透明 RPC 框架演示项目，业务场景是校园二手交易。项目重点展示服务注册、服务发现、动态代理、Socket 远程调用、JSON 编解码、Provider 故障切换，以及同一套业务在本地直连模式和 RPC 模式下的运行差异。

## 项目内容

- Registry 注册中心：接收服务注册、心跳、服务发现和服务列表查询请求。
- Provider 服务节点：`node-a` 和 `node-b` 在不同端口暴露同一组交易服务。
- RPC 客户端：通过 `@RpcReference` 注入远程服务代理。
- 本地模式：同一套业务服务在单 JVM 内运行，用于和 RPC 模式对照。
- 交互式控制台：支持查看注册服务、查看节点状态、查看 RPC 调用日志、切换 local/RPC 模式、执行业务操作、演示 Provider 故障。
- 交易业务服务：
  - `UserAccountService`
  - `MarketplaceCatalogService`
  - `TradeWorkflowService`
  - `SellerCenterService`

项目没有依赖 Spring、Netty、第三方 JSON 库或测试框架。

## 环境要求

- JDK 21
- 本机脚本使用 Windows PowerShell
- 远程部署脚本可选依赖 `ssh` 和 `scp`

## 快速开始

编译：

```powershell
.\scripts\build.ps1
```

运行本地非 RPC 业务演示：

```powershell
.\scripts\run.ps1 com.example.rpc.market.MarketApplicationMain out out\app-local.properties demo
```

启动本机 RPC 演示，并让 Registry/Provider 进程保持运行：

```powershell
.\scripts\start-rpc-demo.ps1 -KeepAlive demo
```

打开交互式控制台：

```powershell
.\scripts\start-rpc-console.ps1
```

查看本机 RPC 进程状态：

```powershell
.\scripts\status-rpc-demo.ps1
```

停止本机 RPC 进程：

```powershell
.\scripts\stop-rpc-demo.ps1
```

运行自动化测试：

```powershell
.\scripts\test.ps1
```

## 主要入口类

- 注册中心：`com.example.rpc.framework.bootstrap.RegistryMain`
- 服务提供者：`com.example.rpc.market.provider.ProviderMain`
- 统一演示入口：`com.example.rpc.market.MarketApplicationMain`
- RPC 客户端入口：`com.example.rpc.market.client.MarketClientMain`
- 本地业务入口：`com.example.rpc.market.local.LocalMarketMain`
- 交互式控制台：`com.example.rpc.market.console.MarketConsoleMain`

## 运行端口

- Registry：`18080`
- Provider `node-a`：`19091`
- Provider `node-b`：`19092`

## 配置文件

配置模板位于 `src/main/resources`，执行 `build.ps1` 后会复制到 `out` 目录。

- 本地模式：`app-local.properties`
- 本机 RPC 客户端模式：`app-rpc.properties` 或 `client.properties`
- 本机 Provider 节点：`provider-node-a.properties`、`provider-node-b.properties`
- 远程 Registry/Provider/Client 模板：
  - `registry-server-a.properties`
  - `provider-server-a.properties`
  - `provider-server-b.properties`
  - `client-remote.properties`

## 远程部署

远程演示使用两台服务器：

- 服务器 A：Registry + Provider `node-a`
- 服务器 B：Provider `node-b`
- 本机：交互式控制台或 RPC 客户端

脚本和配置中的默认地址：

- 服务器 A：`10.100.164.32`
- 服务器 B：`10.100.164.33`

部署：

```powershell
$env:RPC_DEPLOY_PASSWORD="your-server-password"
.\scripts\deploy-servers.ps1
```

连接远程 Registry 打开控制台：

```powershell
.\scripts\start-rpc-console.ps1 -RpcConfig out\client-remote.properties
```

停止远程进程：

```powershell
$env:RPC_DEPLOY_PASSWORD="your-server-password"
.\scripts\stop-servers.ps1
```

## 文档

- `docs/architecture.md`：框架与业务架构
- `docs/demo-guide.md`：本地与 RPC 演示流程
- `docs/deployment.md`：远程部署说明
- `docs/verification.md`：自动化与手工验证清单
