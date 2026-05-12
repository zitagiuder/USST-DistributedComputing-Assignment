# 架构说明

## 运行角色

RPC 运行时分为三个角色。

Registry 注册中心：

- 保存 `serviceKey -> provider endpoint` 映射。
- 处理 `REGISTER`、`HEARTBEAT`、`LOOKUP` 和服务列表查询请求。
- 超过 `registry.expiry-ms` 后清理失效 Provider。

Provider 服务提供者：

- 扫描带有 `@RpcService` 注解的类。
- 启动 Socket RPC Server。
- 将导出的服务注册到 Registry。
- 定时发送心跳。

Client 客户端：

- 扫描本地组件。
- 为带有 `@RpcReference` 的字段注入动态代理。
- 远程调用前从 Registry 查询 Provider。
- 缓存已发现的 Provider，并在重试时移除失败节点。

## 框架调用流程

以 `tradeWorkflowService.previewOrder(...)` 为例：

1. 业务代码像调用本地 Java 接口一样调用服务方法。
2. `@RpcReference` 注入的动态代理拦截方法调用。
3. 代理组装 `RpcRequest`，包含服务键、方法名、参数类型和参数值。
4. `ServiceDirectory` 返回缓存 Provider，或向 Registry 刷新服务列表。
5. `SocketRpcClient` 通过 TCP 发送 `4-byte length + JSON body`。
6. `SocketRpcServer` 解码请求，并通过反射调用 Provider 本地实现。
7. Provider 返回 `RpcResponse`。
8. Client 将响应反序列化成 Java 方法声明的返回类型。

对业务层来说，本地调用和 RPC 调用保持同样的服务接口形态。

## 业务服务

交易演示暴露四个远程服务接口：

- `UserAccountService`：登录与用户资料。
- `MarketplaceCatalogService`：商品搜索与商品详情。
- `TradeWorkflowService`：订单预览与订单提交。
- `SellerCenterService`：卖家看板。

Provider 实现位于 `com.example.rpc.market.provider`。内存仓库和定价策略仍然是 Provider 内部实现细节，只有服务接口会跨越 RPC 边界。

## 序列化边界

项目使用自定义 `JsonCodec`，因此 RPC DTO 有意保持简单：

- 基础类型和包装类型
- `String`
- 集合和 Map
- Java `record` DTO

这样可以让 RPC 边界更明确，也避免远程接口和 Web 层对象或框架对象耦合。

## 故障切换行为

客户端侧的传输故障切换是即时的：

- 如果某个 Provider 调用出现远程错误或 IO 错误，客户端会从本地缓存中移除该 endpoint。
- 客户端会向 Registry 刷新 Provider 列表，并在还有可用节点时重试其他 endpoint。
- 如果没有剩余 Provider，调用方会收到明确的远程服务错误。

注册中心侧的失效感知依赖心跳超时，因此存在延迟：

- Provider 按 `registry.heartbeat-ms` 周期发送心跳。
- Registry 只会在超过 `registry.expiry-ms` 后移除 Provider。
- 默认配置下，注册中心侧的清理通常在约 10 秒后可见。

## 关键包

- `com.example.rpc.framework.annotation`：`@RpcService`、`@RpcReference`、`@Inject`、`@LocalComponent`
- `com.example.rpc.framework.context`：轻量级注解应用上下文
- `com.example.rpc.framework.discovery`：注册中心、注册客户端和服务目录
- `com.example.rpc.framework.network`：带长度帧的 Socket 传输
- `com.example.rpc.framework.protocol`：请求与响应 record
- `com.example.rpc.framework.proxy`：动态代理和远程调用处理
- `com.example.rpc.framework.serialize`：自定义 JSON 编解码
- `com.example.rpc.market`：校园二手交易演示业务
