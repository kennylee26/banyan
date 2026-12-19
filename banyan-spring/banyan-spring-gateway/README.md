# banyan-spring-gateway

Spring Cloud Gateway 应用能力扩展。引入后自动装配，给网关补上**按 traceId 可检索的请求/响应日志、可选跨域配置与保留真实状态码的统一异常响应**。

## 一、模块能力

- **请求/响应日志默认开启**：每个请求输出一条 DEBUG 入参日志与一条 DEBUG 响应日志；按 traceId 检索即可还原请求与响应，失败请求由统一异常处理器补一条同 traceId 的 ERROR 日志。敏感头与请求/响应体里的敏感字段按 `LoggingOptions` 脱敏，超长 body 截断并带标记。
- **慢请求告警**：耗时超过 `slow-threshold`（默认 20 秒）额外输出一条含耗时与路径的 WARN。
- **请求体与响应体记录有边界**：已知 `Content-Length` 的文本请求体在上限内读取并记录，超上限不读、打含实际长度的 WARN 后放行；长度未知（分块传输、无长度头、长度头非法）不读请求体、不记 body 但请求照常转发；二进制与流式内容不记 body；分块响应累积各块并记录总字节数，流式响应不累积、不影响逐块下发。
- **跨域可选**：默认关闭；开启后以单一全局配置作用于全部路径，预检请求由跨域过滤器直接应答，不转发下游、不记本模块日志；凭据与通配来源同时配置时启动失败。
- **统一异常保留真实状态码**：路由未匹配返回 404、下游连接失败返回 503、带状态码的异常按其状态码，其余返回 500；响应体只含 `code` 与固定文案，不回显原始异常的消息、类名或堆栈。应用已注册自己的 `ErrorWebExceptionHandler` 时默认实现让位。
- **traceId 可选增强**：classpath 存在 `banyan-trace` 时日志带 traceId 字段；不存在时静默不启用 traceId 字段，不告警、不影响启动。traceId 取值规则完全由 `banyan.trace.*` 决定。

适合基于 Spring Cloud Gateway 的响应式网关项目；若你已用网关内置 `globalcors` 或完整自定义的 `ErrorWebExceptionHandler`，引入前先确认二选一与让位关系。

## 二、引入

```xml
<dependency>
    <groupId>cn.kennylee.banyan</groupId>
    <artifactId>banyan-spring-gateway</artifactId>
    <version>0.1.0-SNAPSHOT</version>
</dependency>
```

本模块 `compile` 依赖 `spring-cloud-starter-gateway`（4.2.1），**不传递 Spring MVC**：网关在 Servlet 类型应用里只要 classpath 存在 Spring MVC 就会启动失败。

## 三、配置

| 配置项 | 默认 | 说明 |
|---|---|---|
| `banyan.spring.gateway.enabled` | `true` | 总开关；`false` 时不注册本模块任何 bean |
| `banyan.spring.gateway.request-log.enabled` | `true` | 请求/响应日志子开关 |
| `banyan.spring.gateway.request-log.order` | `-20000` | 日志过滤器在网关过滤器链中的顺序 |
| `banyan.spring.gateway.request-log.slow-threshold` | `20s` | 慢请求 WARN 阈值 |
| `banyan.spring.gateway.request-log.max-request-body-length` | `262144` | 请求体记录上限（字节）；`-1` 表示不限 |
| `banyan.spring.gateway.request-log.logging.mask-sensitive` | `true` | 是否对敏感 header 脱敏 |
| `banyan.spring.gateway.request-log.logging.masked-headers` | `[Authorization, Cookie, Set-Cookie]` | 需要脱敏的 header |
| `banyan.spring.gateway.request-log.logging.ignored-headers` | `[]` | 完全不打印的 header |
| `banyan.spring.gateway.request-log.logging.max-body-length` | `2048` | body 打印上限 |
| `banyan.spring.gateway.cors.enabled` | `false` | 跨域子开关，默认关闭 |
| `banyan.spring.gateway.cors.allowed-origins` | `[]` | 允许的来源；空列表不放行任何来源；`allow-credentials=true` 时不能含 `*` |
| `banyan.spring.gateway.cors.allowed-origin-patterns` | `[]` | 允许的来源模式 |
| `banyan.spring.gateway.cors.allowed-methods` | `[]` | 允许的方法；空列表不限 |
| `banyan.spring.gateway.cors.allowed-headers` | `[]` | 允许的请求头；空列表不接受自定义请求头 |
| `banyan.spring.gateway.cors.allow-credentials` | `false` | 是否允许携带凭据 |
| `banyan.spring.gateway.cors.max-age` | `1800s` | 预检结果缓存时长 |
| `banyan.spring.gateway.error-handler.enabled` | `true` | 统一异常子开关 |

完整默认值与注释见 [`banyan-spring-gateway.yml`](banyan-spring-gateway.yml)，全仓总表见 [`CONFIGURATION.md`](../../CONFIGURATION.md)。

## 四、请求与响应日志

- 入参日志（DEBUG）字段：`traceId`、`method`、`path`、`query`、`headers`、`body`。
- 响应日志（DEBUG）字段：`traceId`、`status`、`cost`、`path`、`headers`、`body`、`totalBytes`。
- `order` 默认 `-20000`：早于网关写出响应、晚于网关缓存请求体的内置过滤器，可记录到下游响应体；使用方可按链路需要调整。
- 请求体：仅当 `Content-Length > 0` 且 `Content-Type` 判为文本时读取并记录；已知长度超过 `max-request-body-length` 时不读取、不记 body，输出一条含实际长度的 WARN 后照常转发；长度未知（分块传输、无 `Content-Length`、长度头非法）一律**不读请求体**，日志无 body 但请求照常到达下游——chunked 上传等场景因此没有请求体日志。
- 响应体：按文本/二进制/流式三类判定。分块响应累积各块后记录拼接结果与总字节数；`text/event-stream`、`application/stream+json` 等流式响应不累积、不记 body，不影响逐块下发；超过 `max-body-length` 截断并带 `...<truncated>` 标记。
- 脱敏与忽略：`masked-headers` 的值替换为 `***`；`ignored-headers` 里的头连名字都不出现；body 中 `password`、`token`、`secret` 等敏感字段的字符串值替换为 `***`。

## 五、traceId 与日志

- 本模块不生成 traceId、不修改 trace 请求头。是否沿用前端传入、未传时是否自行生成，全部由 `banyan.trace.*` 决定。
- 需要 traceId 字段时，使用方需自行引入 `banyan-trace`（本模块对它是 `provided + optional`）。classpath 缺少 trace 模块时，日志照常输出但不含 `traceId` 字段，不打 WARN，应用正常启动。
- traceId 以字段形式出现在每条日志里，**不写入日志框架的线程上下文（MDC）**；按 traceId 检索即可同时找到该请求的入参日志与出错日志。
- 错误路径日志的字段与正常响应日志不同：异常被统一异常处理器承接时只输出一条 ERROR 日志，含 `traceId`、`path`、`status` 与异常类名，不再输出正常路径的响应 DEBUG 日志（因此没有耗时、响应头、响应体与总字节数）；入参 DEBUG 日志仍由日志过滤器正常输出。路由未匹配时请求不会进入网关过滤器链，此时由统一异常处理器补打一条 `body` 为空的入参 DEBUG 日志，仍可按 traceId 同时检索到入参与错误两条。

## 六、跨域

- 默认不启用；`cors.enabled=true` 后注册 `CorsWebFilter`，对全部路径（`/**`）应用同一份配置，不支持按路径分别配置。
- 未配置任何允许来源时不放行跨域请求；`allowed-methods` 为空表示不限方法，`allowed-headers` 为空时不接受自定义请求头。
- `allow-credentials=true` 时 `allowed-origins` 不能包含 `*`，否则启动失败并给出可定位的错误信息；需要模式匹配请改用 `allowed-origin-patterns`。
- 跨域预检请求（`OPTIONS` 且带预检标识）由跨域过滤器直接应答，不转发到下游，也不产生本模块的请求与响应日志。
- **与网关内置全局跨域配置二选一**：不要同时启用本模块的 `cors.enabled` 与 `spring.cloud.gateway.globalcors`；两者同时开启时响应中可能出现重复的 `Access-Control-Allow-Origin` 头（网关提供 `DedupeResponseHeader` 过滤器可去重）。

## 七、统一异常

- 状态码：`ResponseStatusException` 按其状态码；下游连接失败（`ConnectException`）返回 `503`；路由未匹配等 404 场景返回 `404`；其余异常返回 `500`。不把异常响应统一改写为 HTTP 200。
- 响应体：`Content-Type: application/json`，固定为 `{"code":"…","message":"…"}` 两个字段。`code` 取 `banyan-commons` 的 `ErrorCode`：`banyan.spring.gateway.route-not-found`（404）与 `banyan.spring.gateway.internal-error`（其余）；`message` 为 `Messages.get` 解析出的固定文案。原始异常的类名、堆栈、消息文本与内部路径一律不回显。
- 处理器顺序早于 Spring Boot 默认错误处理器（`-1`）；应用注册了自己的 `ErrorWebExceptionHandler` bean 时本模块默认实现自动让位。
- `error-handler.enabled=false` 时不注册本模块异常处理器，异常按网关原有机制处理；classpath 缺少网关必需的类时跳过装配并打一条 WARN，应用正常启动。
- 错误响应契约在本模块内自定义，不依赖 `banyan-spring-mvc`：网关模块不能传递带入 Spring MVC，否则 Servlet 类型应用里网关启动即失败。

## 八、与 banyan-spring-feign 同用

`spring-cloud-starter` 的版本由依赖声明顺序仲裁：gateway 在前时解析为 `spring-cloud-starter` / `spring-cloud-context` 4.2.1，`banyan-spring-feign` 在前时解析为 4.2.0（`spring-cloud-commons` 均为 4.2.0）。两者都是 4.2.x 补丁线，可以共存；若希望版本统一，建议把 `banyan-spring-feign` 也升到 4.2.1。

## 九、能力 → 代码位置

| 能力 | 源码位置 | 关键类型 |
|---|---|---|
| 请求/响应日志过滤器 | [`filter/`](src/main/java/cn/kennylee/banyan/spring/gateway/filter/) | `GatewayRequestLogFilter` |
| 跨域过滤器装配与校验 | [`cors/`](src/main/java/cn/kennylee/banyan/spring/gateway/cors/) | `GatewayCorsSupport` |
| 统一异常与错误响应 | [`error/`](src/main/java/cn/kennylee/banyan/spring/gateway/error/) | `GatewayErrorWebExceptionHandler`、`GatewayErrorResponse` |
| 内部支撑 | [`support/`](src/main/java/cn/kennylee/banyan/spring/gateway/support/) | `ContentKind`、`TraceIdSource`、`TraceModuleTraceIdSource` |
| 配置属性 | [`GatewayProperties.java`](src/main/java/cn/kennylee/banyan/spring/gateway/autoconfigure/GatewayProperties.java) | `GatewayProperties` |
| 自动装配与开关 | [`autoconfigure/`](src/main/java/cn/kennylee/banyan/spring/gateway/autoconfigure/) | `GatewayAutoConfiguration`、`GatewayMissingClassAutoConfiguration`，注册清单见 [`AutoConfiguration.imports`](src/main/resources/META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports) |
| 配置参考 | [`banyan-spring-gateway.yml`](banyan-spring-gateway.yml) | 全部键与默认值 |
