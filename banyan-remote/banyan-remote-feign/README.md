# banyan-remote-feign

`@RemoteClient` 接口的 Feign 实现：自动注册客户端，并可按注解生成服务端 controller，省掉手写 `@FeignClient` 与空壳 controller。

## 一、模块能力

- **客户端自动注册**：扫描包内标注 `@RemoteClient` 的接口，注册为 Feign 客户端；应用**不需要**再写 `@EnableFeignClients`。
- **属性自动填充**：`contextId` 默认取接口全限定名，`url` 默认空走注册中心；`name` 支持必填与按包名截取两种模式。
- **按服务配置**：同一服务下的所有接口共用一个服务标识，可统一配置名称与地址。
- **服务端免写 controller**：开启后按接口方法上的 Spring MVC 注解在运行期注册映射，委托给实现该接口的 bean；接口参数上的校验注解直接沿用。
- **三态开关**：注解上的 `client`、`server` 优先于 yaml，可对单个接口强制开启或关闭。
- **超时**：注解的 `connectTimeout` / `readTimeout` 与全局配置共同决定超时，注解优先；连接与读取各自独立取值。
- **连接池**：支持 HttpClient 5 与 OkHttp 两种实现；按名字定义、按接口引用，同名池共用，单个接口可显式关闭。默认不使用连接池。
- **注册日志**：每个接口处理时打印一行 INFO，包含 `contextId`、解析后的 `name`/`url`、是否生成 controller、服务名来源、生效的超时与连接池名。

适合已把远程接口抽成 api 模块、provider 侧不想维护空壳 controller 的项目。引入前需确认：`url` 为空时应用必须具备服务发现能力，否则 Feign 会在启动时报缺少负载均衡客户端。

## 二、引入

```xml
<dependency>
    <groupId>cn.kennylee.banyan</groupId>
    <artifactId>banyan-remote-feign</artifactId>
    <version>0.1.0-SNAPSHOT</version>
</dependency>
```

本模块以 compile 方式依赖 Spring Cloud OpenFeign 与 Spring MVC，引入即用。

## 三、配置

| 配置项 | 默认 | 说明 |
|---|---|---|
| `banyan.remote.enabled` | `true` | 总开关，关闭时不注册本模块任何 bean |
| `banyan.remote.auto-name` | `false` | `false` 时 `name` 必填；`true` 时按包名截取 |
| `banyan.remote.service-name-depth` | `4` | 截取的包名段数 |
| `banyan.remote.services.<服务标识>.name` | 空 | 按服务覆盖名称，未配置时回退到服务标识 |
| `banyan.remote.services.<服务标识>.url` | 空 | 按服务覆盖地址前缀 |
| `banyan.remote.client.enabled` | `true` | 调用端开关 |
| `banyan.remote.client.base-packages` | 启动类所在包 | 调用端扫描包，可多个 |
| `banyan.remote.server.enabled` | `false` | 服务端开关 |
| `banyan.remote.server.base-packages` | 启动类所在包 | 服务端扫描包，可多个，与调用端分开配置 |
| `banyan.remote.connect-timeout` | `10000` | 连接超时，毫秒；注解的 `connectTimeout` 优先 |
| `banyan.remote.read-timeout` | `60000` | 读取超时，毫秒；注解的 `readTimeout` 优先 |
| `banyan.remote.connection-pool` | `none` | 全局默认连接池：`none` / `http-client5` / `okhttp` |
| `banyan.remote.pools.<池名>` | 空 | 按名字定义连接池，属性见下方「超时与连接池」 |

完整默认值与注释见 [`banyan-remote-feign.yml`](banyan-remote-feign.yml)，全仓总表见 [`../../CONFIGURATION.md`](../../CONFIGURATION.md)。

## 四、用法

### 4.1 调用方

```java
@RemoteClient(name = "${order.service.name:order-service}")
public interface OrderQueryApi {

    @PostMapping("/order/detail")
    OrderDetail detail(@RequestBody OrderDetailReq req);
}
```

直接注入接口即可调用，不需要额外注解。

### 4.2 服务方

```java
@Service
public class OrderQueryApiImpl implements OrderQueryApi {

    @Override
    public OrderDetail detail(OrderDetailReq req) {
        return orderRepository.detail(req.getId());
    }
}
```

开启 `banyan.remote.server.enabled=true` 后，`OrderQueryApi` 的方法即为 HTTP 入口，路径取方法上的映射注解，实现 bean 不再需要重复标注 `@RequestBody` / `@Valid`。委托目标按接口类型查找：恰好一个时使用，找不到时跳过并打 WARN，找到多个时启动失败。

### 4.3 超时与连接池

```java
@RemoteClient(
        name = "order-service",
        connectTimeout = 3000,          // 毫秒；-1 表示未设置
        readTimeout = 5000,             // 毫秒；-1 表示未设置
        connectionPool = "order-pool")  // 连接池名；空表示全局默认
public interface OrderQueryApi { }
```

超时从高到低取：注解属性、OpenFeign 原生按客户端配置（`spring.cloud.openfeign.client.config.<name>`）、本模块的 `connect-timeout` / `read-timeout`。连接超时与读取超时各自独立取值。

连接池默认关闭，按名字定义后由接口引用：

```yaml
banyan:
  remote:
    connection-pool: none              # 全局默认，默认 none
    pools:
      order-pool:
        type: okhttp                   # http-client5 / okhttp；不写时跟随全局默认
        max-connections: 50
        time-to-live: 300
        time-to-live-unit: seconds
```

| 属性 | 默认 | HttpClient 5 | OkHttp |
|---|---|---|---|
| `max-connections` | `200` | 连接总数上限 | 最大空闲连接数 |
| `max-connections-per-route` | `50` | 每个路由的连接上限 | 不支持 |
| `time-to-live` / `time-to-live-unit` | `900` / `seconds` | 连接最长存活时间 | 空闲连接保活时间 |
| `connection-request-timeout` / `-unit` | `3` / `minutes` | 等待空闲连接的最长时间 | 不支持 |
| `pool-reuse-policy` | `fifo` | `fifo` / `lifo` | 不支持 |
| `pool-concurrency-policy` | `strict` | `strict` / `lax` | 不支持 |

- **引入依赖**：两种实现都不随本模块传递。使用 HttpClient 5 需同时引入 `org.apache.httpcomponents.client5:httpclient5` 与 `io.github.openfeign:feign-hc5`；使用 OkHttp 需同时引入 `com.squareup.okhttp3:okhttp` 与 `io.github.openfeign:feign-okhttp`。
- **属性与实现不匹配**：池显式写了 `type` 时，填写该实现不支持的属性会启动失败。池没写 `type` 时不做这项校验，运行时该属性不生效并打印 WARN。
- **同名共用一个池**：填写相同池名的接口共用一个连接池，连接在它们之间复用。
- **单个接口关闭**：全局开启连接池时，可对某个接口设置 `connectionPoolEnabled = false`；此时不能再填写 `connectionPool`。
- **`max-connections` 含义不同**：在 HttpClient 5 上是连接总数上限，在 OkHttp 上只限制空闲连接数，OkHttp 没有连接总数上限。
- **不推荐混用**：同一个应用里让不同的池使用不同的实现只在迁移过渡期使用。

## 五、行为边界

- **Feign 专属属性**：`configuration` 注册为该客户端的配置类；`fallback` / `fallbackFactory` 传给 Feign，只有引入断路器实现时才生效；`primary` 默认 `false`（与 `@FeignClient` 的默认值不同），避免注入到实现 bean 之外。
- **客户端 bean 名称**：与 `@FeignClient` 一致，用接口全限定名作 bean 名。
- **属性值**：`name`、`url`、`contextId`、`path` 支持 `${}` 与 `#{}`，解析顺序与 OpenFeign 注册器一致。
- **服务发现**：`url` 为空时 Feign 走负载均衡分支；应用没有服务发现能力时会在启动时报缺少负载均衡客户端，此时请显式配置 `url`。
- **方法返回值**：生成的 controller 没有类级 `@RestController`，本模块对 `@RemoteClient` 接口的返回值一律按响应体处理。
- **参数校验**：校验注解写在接口上即可；实际是否校验取决于应用是否提供 `Validator`（引入 `spring-boot-starter-validation` 即具备）。
- **路径冲突**：应用里已有的 controller 若与生成的映射路径重复，Spring MVC 会在启动时报映射冲突，需要先移除手写 controller。
- **扫描范围**：yaml 的包名列表是唯一扫描入口；从 `@FeignClient` 迁移时，把 `@EnableFeignClients` 的扫描范围与 `client.base-packages` 错开。
- **原生配置的 `default` 超时**：本模块的全局超时排在其后，因此 `spring.cloud.openfeign.client.config.default` 的超时不会作用于 `@RemoteClient` 接口；按客户端名的原生配置仍然生效。
- **连接池只影响 `@RemoteClient`**：连接池注册在接口自己的 OpenFeign 子上下文，应用中原生 `@FeignClient` 接口不使用它。应用关闭时连接池会被释放。

## 六、能力 → 代码位置

| 能力 | 源码位置 | 关键类型 |
|---|---|---|
| 扫描与客户端注册 | [`client/`](src/main/java/cn/kennylee/banyan/remote/feign/client/) | `RemoteClientRegistrar`、`RemoteClientRegistry` |
| Feign 实例创建 | [`client/`](src/main/java/cn/kennylee/banyan/remote/feign/client/) | `FeignRemoteClientFactory`、`RemoteFeignClientFactoryBean` |
| 超时解析 | [`RemoteTimeoutResolver.java`](src/main/java/cn/kennylee/banyan/remote/feign/client/RemoteTimeoutResolver.java) | `RemoteTimeoutResolver` |
| 连接池解析与校验 | [`RemoteConnectionPoolResolver.java`](src/main/java/cn/kennylee/banyan/remote/feign/autoconfigure/RemoteConnectionPoolResolver.java)、[`RemoteClientSettingsValidator.java`](src/main/java/cn/kennylee/banyan/remote/feign/autoconfigure/RemoteClientSettingsValidator.java) | `RemoteConnectionPoolResolver`、`RemoteClientSettingsValidator` |
| 连接池创建 | [`client/`](src/main/java/cn/kennylee/banyan/remote/feign/client/) | `RemoteConnectionPoolClients`、`RemotePoolClientConfiguration`、`HttpClient5PoolClientFactory`、`OkHttpPoolClientFactory` |
| 服务端 controller 生成 | [`server/`](src/main/java/cn/kennylee/banyan/remote/feign/server/) | `RemoteServerRegistrar`、`RemoteResponseBodyHandler` |
| 自动装配与降级 | [`autoconfigure/`](src/main/java/cn/kennylee/banyan/remote/feign/autoconfigure/) | `RemoteFeignAutoConfiguration`、`RemoteFeignMissingClassAutoConfiguration`，注册清单见 [`AutoConfiguration.imports`](src/main/resources/META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports) |
| 配置属性 | [`RemoteFeignProperties.java`](src/main/java/cn/kennylee/banyan/remote/feign/autoconfigure/RemoteFeignProperties.java) | `RemoteFeignProperties` |
| 配置参考 | [`banyan-remote-feign.yml`](banyan-remote-feign.yml) | 全部键与默认值 |
