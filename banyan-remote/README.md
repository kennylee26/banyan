# banyan-remote

声明式远程调用模块族。用 `@RemoteClient` 标注的接口表达一次远程调用，具体传输方式由实现模块提供；本次提供 Feign 实现。

## 一、模块能力

- **接口即契约**：调用方与服务方共用同一个 `@RemoteClient` 接口，方法上沿用 Spring MVC 注解。
- **契约层零依赖**：注解与解析规则放在纯 JDK 的 core 模块，可被使用方的 api 模块依赖。
- **实现可替换**：Feign 是第一种传输实现；core 定义创建扩展点，后续可接入其它传输方式。
- **服务端免写 controller**：Feign 实现可按注解生成 controller，把请求委托给接口实现类。

适合已经把远程接口抽成 api 模块、又不想重复写 `@FeignClient` 与空壳 controller 的项目；若只需要 Feign 的日志与 header 转发，用 `banyan-spring-feign`。

## 二、子模块

| 模块 | 职责 |
|---|---|
| [`banyan-remote-core`](banyan-remote-core/README.md) | `@RemoteClient` 注解、三态开关、服务名解析与创建扩展点，纯 JDK |
| [`banyan-remote-feign`](banyan-remote-feign/README.md) | Feign 实现：客户端自动注册与服务端 controller 生成 |

## 三、能力 → 代码位置

| 能力 | 源码位置 | 关键类型 |
|---|---|---|
| 声明式契约与解析 | [`banyan-remote-core/`](banyan-remote-core/) | `RemoteClient`、`RemoteClientResolver`、`ServiceKey` |
| Feign 实现 | [`banyan-remote-feign/`](banyan-remote-feign/) | `RemoteClientRegistrar`、`FeignRemoteClientFactory`、`RemoteServerRegistrar` |
| 配置参考 | [`banyan-remote-feign.yml`](banyan-remote-feign/banyan-remote-feign.yml) | 全部 `banyan.remote.*` 键与默认值 |

本家族是聚合 POM，自身不含代码与 java config。全仓配置项总表见 [`../CONFIGURATION.md`](../CONFIGURATION.md)。
