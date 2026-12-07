# banyan-remote-core

声明式远程调用的契约层：一个注解、三态开关、服务名解析与创建扩展点。纯 JDK，零第三方依赖。

## 一、模块能力

- **`@RemoteClient` 注解**：声明一个远程调用接口，带 `name`、`url`、`contextId`、`path`、`client`、`server` 六个通用属性，`connectTimeout`、`readTimeout`、`connectionPool`、`connectionPoolEnabled` 四个超时与连接池属性，以及 `configuration`、`fallback`、`fallbackFactory`、`primary` 四个 Feign 专属属性。
- **默认值规则**：`contextId` 默认取接口全限定名把点换成短横线；`url` 默认空，走注册中心。
- **服务名两种模式**：`name` 必填，或按接口所在包的前若干段截取；解析结果带来源标记，供日志使用。
- **按服务覆盖**：同一服务下的接口共用一个服务标识，可统一配置名称与地址。
- **三态开关**：注解上的 `client`、`server` 可跟随 yaml，也可强制开启或关闭。
- **创建扩展点**：`RemoteClientFactory` 只负责按描述造出客户端实例，供不同传输实现接入。

适合放在使用方的 api 模块：它不依赖 Spring，也不会把 Feign 等传输依赖带进下游服务。

## 二、引入

```xml
<dependency>
    <groupId>cn.kennylee.banyan</groupId>
    <artifactId>banyan-remote-core</artifactId>
    <version>0.1.0-SNAPSHOT</version>
</dependency>
```

## 三、契约写法

```java
@RemoteClient(name = "order-service")
public interface OrderQueryApi {

    @PostMapping("/order/detail")
    OrderDetail detail(@RequestBody OrderDetailReq req);
}
```

方法上的 HTTP 映射与参数绑定沿用 Spring MVC 注解，本模块不定义另一套注解。使用方的 api 模块需要自行引入 `spring-web`。

### 3.1 超时与连接池

| 属性 | 默认 | 说明 |
|---|---|---|
| `connectTimeout` | `-1` | 连接超时，毫秒；`-1` 表示未设置，按配置取值 |
| `readTimeout` | `-1` | 读取超时，毫秒；`-1` 表示未设置，按配置取值 |
| `connectionPool` | 空 | 连接池名，对应配置中的 `pools.<名字>`；空表示全局默认 |
| `connectionPoolEnabled` | 跟随 yaml | 是否使用连接池；填 `false` 时不能同时填写 `connectionPool` |

超时的优先级为：注解属性、传输实现的按客户端配置、全局配置。连接超时与读取超时各自独立取值。

## 四、服务名解析

| 属性 | 未填写时 |
|---|---|
| `contextId` | 接口全限定名，点换成短横线 |
| `path` | 空 |
| `url` | 空（走注册中心）；自动命名时取按服务配置的占位符 |
| `name` | `auto-name=false` 时启动失败；`auto-name=true` 时取包名前 `service-name-depth` 段，点换成短横线，段数不足取完整包名 |

按服务配置的占位符为 `${<前缀>.services.<服务标识>.name:<服务标识>}` 与 `${<前缀>.services.<服务标识>.url:}`。全部属性值原样交给传输实现解析 `${}` 与 `#{}`，本模块不做解析。

## 五、传输专属属性

`configuration`、`fallback`、`fallbackFactory`、`primary` 是 Feign 的专属属性：

- `configuration`：该客户端的 Feign 配置类，用于覆盖编码器、解码器、拦截器等。
- `fallback` / `fallbackFactory`：降级实现，只有引入断路器实现时才会生效。
- `primary`：客户端 bean 是否为首选，默认 `false`（与 `@FeignClient` 的默认值不同），避免同一接口既有实现 bean 又有客户端 bean 时注入错对象。

其它传输实现可以忽略这些属性，并在注册日志中说明。

## 六、能力 → 代码位置

| 能力 | 源码位置 | 关键类型 |
|---|---|---|
| 注解与三态开关 | [`remote/`](src/main/java/cn/kennylee/banyan/remote/) | `RemoteClient`、`TriState` |
| 属性解析 | [`RemoteClientResolver.java`](src/main/java/cn/kennylee/banyan/remote/RemoteClientResolver.java) | `RemoteClientResolver`、`RemoteClientDefinition`、`NameSource` |
| 超时与连接池属性 | [`RemoteClient.java`](src/main/java/cn/kennylee/banyan/remote/RemoteClient.java) | `connectTimeout`、`readTimeout`、`connectionPool`、`connectionPoolEnabled` |
| 服务标识截取 | [`ServiceKey.java`](src/main/java/cn/kennylee/banyan/remote/ServiceKey.java) | `ServiceKey` |
| 创建扩展点 | [`RemoteClientFactory.java`](src/main/java/cn/kennylee/banyan/remote/RemoteClientFactory.java) | `RemoteClientFactory` |
| 配置前缀常量 | [`RemoteClientConfig.java`](src/main/java/cn/kennylee/banyan/remote/RemoteClientConfig.java) | `RemoteClientConfig` |

本模块无 `banyan.*` 配置项，配置由实现模块读取。
