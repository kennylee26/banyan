# banyan-thirdparty-core

第三方 HTTP 防腐层的核心：每个第三方平台一个客户端，把基础地址、密钥、鉴权、签名封装起来，原始报文可排查。零 Spring、零第三方 HTTP / JSON / 重试库，编译依赖只有 `banyan-commons` 与 `slf4j-api`。

## 一、模块能力

- **每个第三方一个 definition**：用构建器声明差异（基础地址、鉴权、签名、成功判定、错误分类、响应解包、JSON 约定、重试、降级、日志选项），不继承任何基类。公共行为由所有客户端共享的一条流程保证。
- **交换快照**：每次调用产出同一份快照——原始请求（地址、header、body）、原始响应（状态码、header、body）、耗时、每次尝试记录。成功结果与失败异常都能拿到；异常消息与文本输出**不含**报文与 header。
- **失败分两类并可扩展**：服务器类（连接失败、读取超时、HTTP 状态码异常、响应无法解析、组装或签名失败）与业务类（业务失败、限流、鉴权失效、自定义）。读取超时抛独立的 `ThirdPartyTimeoutException`，可单独捕获，仍是服务器异常的子类。第三方原始码与消息原样保留。
- **日志三层 + 15 情景**：摘要层（默认 INFO）、请求头层与报文层（默认 DEBUG）各自可配级别；脱敏覆盖请求头、地址查询参数、JSON 报文字段，每项都有开关。
- **可替换扩展点**：传输、重试策略、JSON 编解码、日志输出各是一个接口，core 提供不依赖第三方库的默认实现（传输用 JDK 自带 HTTP 客户端、重试用手写循环）；使用者可全局或按第三方替换。
- **重试与降级**：普通预算与令牌失效预算各自独立计数，默认不重试；降级可在应用级、客户端级、接口级三层配置，默认只对服务器类失败降级。

适合对接多家第三方、需要原始报文排查、鉴权方式各异（header / 参数 / 表单 / 整包加密）的场景。不适合服务间 Feign 调用（用 `banyan-remote`）、本库自己的 OpenAPI 签名（用 `banyan-sign`）、厂商 SDK 型第三方（SDK 内部已做签名加密与批量传输）。第一期只有阻塞调用。

## 二、引入

```xml
<dependency>
    <groupId>cn.kennylee.banyan</groupId>
    <artifactId>banyan-thirdparty-core</artifactId>
    <version>0.1.0-SNAPSHOT</version>
</dependency>
```

Spring 环境建议引入 `banyan-thirdparty-spring`，它提供默认 JSON 编解码与自动装配。

## 三、声明一个第三方客户端

```java
ThirdPartyClient demo = ThirdPartyClients.builder("demo")
    .baseUrl("https://apitest.virtual.007ka.cn")
    .logCoordinate("[DEMO-ORDER-001]")
    .tokenSupplier(() -> cache.get(), () -> cache.evict())
    .authApplier((request, token) -> request.header("token", token))
    .requestSigner(request -> request.query("sign", DemoSign.sign(apiKey, request.queryParams())))
    .successWhen(response -> "0".equals(response.json().path("retCode").asText()))
    .errorClassifier(response -> "400001".equals(response.json().path("code").asText())
        ? Failure.of(FailureCategory.AUTH, "400001", "令牌失效") : null)
    .responseDecoder((response, shape, codec) -> response.json().path("data"))
    .retry(RetrySettings.of(2, Duration.ofSeconds(1)))
    .fallback(Fallbacks.on(Fallbacks.defaultCategories(), ctx -> List.of()))
    .jsonOptions(JsonOptions.defaults().naming(PropertyNaming.underline()))
    .build();

ExchangeResult<Order> result = demo.execute(
    HttpRequestSpec.post("/api/queryOrder").query("orderNo", orderNo), Order.class);

result.getData();                    // 业务对象
result.getSnapshot().getDurationMillis();
result.getSnapshot().getRequestBody();
result.getSnapshot().getResponseBody();
```

### 3.1 流程十步

```
1 组装 → 2 鉴权 → 3 签名 → 4 发送 → 5 判定 → 6 解码 → 7 产出 → 8 日志 → 9 重试 → 10 降级
```

**第 1–3 步每次尝试全部重跑，且每次都从请求描述重新生成一份全新的待发请求。** 上一次尝试的改动（签名参数、时间戳、令牌头、加密后的请求体）不带入下一次，因此签名与鉴权函数不需要自己保证幂等。签名函数返回后流程不再改请求，签名计算所依据的内容与实际发出的内容一致。

快照的请求与响应内容是**最后一次尝试**的；每次尝试的摘要（状态码、耗时、失败类别、第三方码、原因）全部保留，每次尝试的完整报文进 DEBUG 日志。

### 3.2 请求描述

`HttpRequestSpec` 不可变，每个设置方法返回新实例，同一实例可安全复用。

| 方法 | 作用 |
|---|---|
| `get` / `post` / `put` / `delete` / `absolute` | 方法与路径；`absolute` 或路径以 `http` 开头时忽略基础地址 |
| `query` / `header` | 追加参数；null 值忽略，同名覆盖 |
| `body` / `bodyText` / `form` | JSON 对象（bean / Map / List）、原始文本、表单键值对 |
| `skipAuth` | 本次不注入令牌（令牌端点自身用） |
| `timeout` / `maxAttempts` / `logCoordinate` | 单次覆盖读取超时、普通预算、日志坐标 |
| `successWhen` / `errorClassifier` / `responseDecoder` / `requestSigner` | **接口级覆盖**，优先于客户端级 |
| `fallback` / `noFallback` | 接口级降级 / 显式禁用降级 |

### 3.3 签名与鉴权拿到的待发请求

`MutableRequest` 每次尝试由流程新建，签名与鉴权函数可随意修改。

| 方法 | 作用 |
|---|---|
| `queryParams()` | 查询参数，**保插入序、值未编码**；需要排序的签名方自己 `new TreeMap<>(...)` |
| `query` / `replaceQuery` | 追加或覆盖单个参数 / 整组替换 |
| `headers()` / `header` / `setHeader` | 多值请求头；键名大小写不敏感 |
| `formParams()` / `formParam` | 可变的表单参数（签名落在表单里时用） |
| `jsonFields()` / `jsonField` / `replaceJsonBody` | 可变的 JSON 字段 / 保持 JSON 形态整体替换 |
| `replaceBody(text, contentType)` | 整包替换为文本（整包加密后用） |
| `baseUri` / `method` | 换 host / 换方法 |

**排序与编码由签名函数自行决定**，core 不替签名方排序或编码。需要「签名看到最终字节」时，签名函数自己用该客户端的 `ThirdPartyJsonCodec` 序列化后 `replaceBody` 固定为文本形态。

### 3.4 失败分类

`FailureCategory` 固定 9 类，前 5 类为服务器类，后 4 类为业务类：

| 类别 | 性质 | 何时 |
|---|---|---|
| `TRANSPORT` | 服务器类 | 连接失败 |
| `TIMEOUT` | 服务器类 | 读取超时 |
| `HTTP_STATUS` | 服务器类 | HTTP 非 2xx |
| `UNPARSEABLE` | 服务器类 | 响应体不是约定的 JSON、解包失败 |
| `ASSEMBLY` | 服务器类 | 请求组装或签名阶段失败（请求尚未发出） |
| `BUSINESS` | 业务类 | HTTP 正常但业务码失败 |
| `RATE_LIMITED` | 业务类 | 限流 |
| `AUTH` | 业务类 | 令牌失效，可触发刷新重试 |
| `CUSTOM` | 业务类 | 自定义，用 `customTag` 表达语义 |

`Failure.of(category, vendorCode, vendorMessage)` 保留第三方原始码（字符串原样）与原始消息；`Failure.ofCustom(tag, code, msg)` 表达第三方特有语义。服务器类失败抛 `ThirdPartyServerException`，其中读取超时抛其子类 `ThirdPartyTimeoutException`（可单独 `catch`），业务类抛 `ThirdPartyBusinessException`；三者都是 `ThirdPartyException` 的子类。

默认分类先判 HTTP 状态码，再调成功判定。**只有显式配置了成功判定且返回 `true` 才豁免非 2xx**（OAuth 用 4xx 表达业务错误时需要）。

### 3.5 重试

两条独立预算，各自计数：

- **普通预算** `maxAttempts`：含首次，默认 1（不重试）。默认可重试类别只有 `TRANSPORT` 与 `TIMEOUT`。
- **令牌失效预算** `maxAuthRetries`：默认 1。一次令牌失效失败只消耗令牌失效预算，不消耗普通预算。

令牌失效时流程先调用令牌失效函数清除旧令牌，再从干净请求重新组装、重新取令牌、重新签名。`RetrySettings` 支持 `retryOn(categories)` 与 `retryIf(predicate)` 做更细的判定。

**调用流程对尝试次数设硬上限**（普通预算 + 令牌失效预算 + 1），任何重试策略超限立即抛异常并标记不可重试。

**令牌刷新的并发去重不由本模块负责**：多个线程同时发现令牌失效时本模块不合并刷新请求，需要使用方在令牌来源里自行加锁。

### 3.6 降级

三层配置，高优先级**整体覆盖**低优先级、不叠加：接口级（`HttpRequestSpec.fallback` / `noFallback`）> 客户端级（`builder.fallback`）> 应用级（`applicationFallback` + `applicationFallbackEnabled`）。

- 默认只对服务器类失败降级（`Fallbacks.defaultCategories()`：连接失败、读取超时、HTTP 状态码异常、响应无法解析、组装或签名失败）。业务类失败要显式加入才降级。
- 降级只在重试用尽之后执行。
- 降级策略返回 null 时**继续抛出原始失败**（不管有没有目标返回类型）。
- 降级值类型与目标返回类型不符时抛异常，不做静默转换。
- 降级自身抛异常时继续抛原始失败，降级异常挂为被抑制的异常。

### 3.7 日志

三层级别各自可配，可整体关闭：

| 层 | 默认级别 | 内容 |
|---|---|---|
| 摘要 | INFO | 调用标识、日志坐标、客户端名、方法、地址、状态码、单次耗时、总耗时、尝试次数（普通上限与 AUTH 重试次数）、结果、第三方原始码与消息；读取超时的结果标为「本地客户端超时」并附带本次生效的读取/连接超时阈值，本地传输失败不输出空的第三方码与消息 |
| 请求头 | DEBUG | 每次尝试的请求头与响应头 |
| 报文 | DEBUG | 每次尝试的请求体与响应体 |

logger 名固定为 `cn.kennylee.banyan.thirdparty.exchange`。

覆盖 15 个情景：请求发出、成功、业务失败（WARN）、服务器失败（ERROR）、传输失败（ERROR）、响应无法解析（ERROR）、组装或签名失败（ERROR）、令牌获取失败（ERROR）、令牌失效重试（WARN）、一般重试（WARN）、重试用尽、降级生效（WARN）、降级自身失败（ERROR）、二进制下载（INFO，只打字节数）、超过硬上限（ERROR）。

**脱敏**（默认全开，排查时可关）：

| 开关 | 管什么 |
|---|---|
| `logging.maskSensitive` | 请求头（默认名单含 `Authorization` / `Cookie` / `Set-Cookie` / `token` / `apiKey` / `privateKey` / `client_id` / `client_secret` / `sign` / `signature` / `accessToken` / `refreshToken`） |
| `maskUrl(boolean)` | 完整地址里的敏感查询参数 |
| `maskBody(boolean)` | JSON 报文里的敏感字段 |
| `withoutMasking()` | 一键关闭全部脱敏 |

**脱敏只在日志输出时进行；快照与异常始终保存原始值**，排查时从 `getSnapshot()` 取原文，不需要关脱敏。

### 3.8 交换快照与异常

快照包含：调用标识、客户端名、日志坐标、方法、完整地址、原始与脱敏两组请求头、请求体、状态码、原始与脱敏两组响应头、响应体、单次耗时、总耗时、实际尝试次数、生效的普通预算、令牌失效重试次数、本次请求携带的读取超时与连接超时、是否降级、每次尝试的摘要记录。请求未到发送阶段（如组装或签名失败）时，两个超时字段为空；连接超时允许被传输实现忽略。

- 快照报文上限默认 64 KiB，超出截断并标记；日志的报文上限（默认 2048）在其之上再截一次，两者独立。
- 响应文本按响应头 `Content-Type` 声明的字符集解码，缺失时按 UTF-8。
- 二进制响应（`executeForBytes`）的快照不存内容，只存字节数。
- **异常的 `getMessage()` 与 `toString()` 只含摘要，不含任何 header 与报文**；快照不实现序列化，其 `toString()` 同样只输出摘要。需要原始报文时从 `getSnapshot()` 显式取用。

### 3.9 JSON 约定

core 只定义 `ThirdPartyJsonCodec` 接口并提供只读 JSON 树（按字段取值、嵌套取值、数组索引、类型转换、存在性判断，取值不抛异常），**不提供序列化实现**；默认实现由 `banyan-thirdparty-spring` 提供。

每个第三方可配置自己的 JSON 约定（`JsonOptions`）：

| 约定 | 默认 |
|---|---|
| 命名策略 | 保持 Java 原名；可选驼峰转下划线，或自定义转换函数 |
| 日期时间格式 | ISO-8601 |
| null 值 | 不输出 |
| 未知字段 | 忽略不报错 |
| Long 精度 | 超出安全整数范围时按字符串输出 |
| 键排序 | 按声明顺序；可选按 key 自然升序（签名覆盖序列化后的 JSON 时需要） |

**同一实体可混用多种命名风格**：命名策略只作用于未显式指定 JSON 名的属性；显式指定的属性始终按指定的名字，不被策略覆盖。两种指定方式：属性上的名字注解（`@JsonProperty`）、自定义命名转换函数按属性名返回指定名字。

JSON 约定只作用于 JSON 形态的序列化与反序列化：**Map 的键原样输出，不被命名策略转换**；原始文本形态不序列化。

### 3.10 请求体形态与内容类型

| 形态 | 默认内容类型 | 说明 |
|---|---|---|
| JSON 对象 | `application/json;charset=UTF-8` | 入参可为 bean、Map、List；可用 `jsonContentType(...)` 按第三方覆盖 |
| 表单键值对 | `application/x-www-form-urlencoded;charset=UTF-8` | 只支持键值对，null 值忽略，按插入顺序输出 |
| 原始文本 | `text/plain;charset=UTF-8` | 内容原样发出，可用 `bodyText(text, contentType)` 指定内容类型 |

**不提供 multipart**：需要上传文件时用原始文本形态自行构造并指定内容类型。

### 3.11 默认传输的限制

默认传输基于 JDK 自带 HTTP 客户端，零第三方依赖。它的连接超时、HTTP 版本与重定向策略都是**实例级**的：

| 项 | 行为 |
|---|---|
| 连接超时 | **忽略**待发请求上的值，取实例构造时的值（默认 3 秒）。需要按第三方设置时用 `JdkExchangeHttpClient.withConnectTimeout(...)` 单独构造实例 |
| 读取超时 | **遵守**待发请求上的值 |
| 重定向 | 默认跟随（不跨协议）；待发请求标记不跟随时把 3xx 作为响应返回 |
| HTTP 版本 | 默认 HTTP/2（自动升级，不支持时回落）；对 h2 升级敏感的第三方用 `withVersion(HTTP_1_1)` |
| 实例复用 | 按「连接超时 + HTTP 版本 + 是否跟随重定向」缓存底层客户端，上限 8，超出按 LRU 淘汰；不每次新建 |
| 连接池调优 | **不暴露为本模块配置项**，走 JVM 系统属性或换传输实现 |

待发请求上的连接超时允许被传输实现忽略——这是传输 SPI 的契约，连接超时是「尽力而为」。

## 四、一次调用的时序

调用链的层次较多，下面这张图按实际顺序标注了每一步由谁完成：

```mermaid
sequenceDiagram
    autonumber
    participant A as 调用方
    participant C as ThirdPartyClient<br/>(DefaultThirdPartyClient)
    participant R as RetryStrategy
    participant D as definition<br/>(鉴权 / 签名 / 判定 / 解包)
    participant H as ExchangeHttpClient
    participant L as ExchangeLogging

    A->>C: execute(spec, type)
    C->>C: 新建 CallState（快照、预算、尝试记录）
    C->>R: execute(AttemptOperation)

    loop 每次尝试（策略预算 + 流程硬上限）
        C->>C: toMutableRequest（每次全新一份）
        C->>D: applyAuth（tokenSupplier / authApplier）
        C->>D: requestSigner（接口级优先）
        C->>C: toRawRequest（序列化 body、拼 URL）
        C->>L: requestSent(...)
        C->>H: send(rawRequest)
        H-->>C: RawResponse
        C->>L: attemptResponse(...)
        C->>D: classify（successWhen / errorClassifier / HTTP 状态）
        alt 成功
            C->>C: 记录本次尝试，退出循环
        else 失败且可重试
            C->>L: retry(...)
            C->>C: 退避后进入下一次尝试
        else 失败且不可重试
            C->>C: 退出循环
        end
    end

    alt 成功
        C->>D: 解码 shape（业务解包 / 文本 / 二进制 / 无返回体）
        C->>L: summary(成功)
        C-->>A: ExchangeResult（data + snapshot）
    else 服务器类失败，且接口 / 客户端 / 应用层配置了降级
        C->>L: fallbackApplied(...)
        C->>L: summary(降级, WARN)
        C-->>A: ExchangeResult（degraded=true）
    else 失败
        C->>L: summary(失败)
        C-->>A: throw ThirdPartyException（报文在 snapshot 里）
    end
```

几个容易踩的点：

- **每次尝试都从干净请求重新组装**：鉴权与签名都会重新执行，重试时时间戳、签名与令牌不会过期；
- **两条预算独立**：普通尝试与令牌失效重试各自计数，流程侧还有硬上限，防止自定义策略写错导致无限重试；
- **判定顺序固定**：先跑 `errorClassifier`（拿到业务码就按业务码分类），没拿到再按 HTTP 状态判定；未配置成功判定时非 2xx 一律失败；
- **失败也带快照**：`ThirdPartyException#getSnapshot()` 能取到原始请求与响应，不受日志级别影响；
- **日志全部在流程里**：`DefaultThirdPartyClient` 只调用 `ExchangeLogging`，格式化、脱敏、级别判断与输出分别由 `ExchangeLogging` 与 `ExchangeLogger` 完成，流程代码里没有 `log.info`。

## 五、扩展点

| 扩展点 | core 默认实现 | 注入方式 |
|---|---|---|
| 传输 `ExchangeHttpClient` | `JdkExchangeHttpClient` | 全局 bean / 客户端级 |
| 重试策略 `RetryStrategy` | `SimpleRetryStrategy`（手写循环） | 全局 bean / 客户端级 |
| JSON 编解码 `ThirdPartyJsonCodec` | 无（core 不内置） | 全局 bean / 客户端级 |
| 日志输出 `ExchangeLogger` | `Slf4jExchangeLogger` | 全局 bean / 客户端级 |
| 降级 `Fallback` | 无（默认不降级） | 应用级 / 客户端级 / 接口级 |
| 签名 `requestSigner` | 无 | 客户端级 / 接口级 |
| 鉴权 `tokenSupplier` + `authApplier` | 无 | 客户端级 |
| 成功判定 `successWhen` / 错误分类 `errorClassifier` / 响应解包 `responseDecoder` | 默认分类与整包反序列化 | 客户端级 / 接口级 |

**core 不随库提供第三方适配实现**（hutool、guava-retrying、Apache HttpClient5 等）：那会把新第三方依赖带进依赖树。适配代码由使用者按自己的依赖版本写，传输与重试各几十行。

### 4.1 自定义传输

传输只负责「把字节送出去、把字节拿回来」：不解析响应体、不判定业务码、不打交换日志、不做重试。耗时由流程测量，所以任何自定义传输都自动获得耗时。

```java
public class MyTransport implements ExchangeHttpClient {
    @Override
    public RawResponse send(RawRequest request) {
        try {
            // 用自己的 HTTP 客户端工具发请求
            MyResponse response = myHttpClient.execute(
                request.getMethod(), request.getUri(), request.getHeaders(), request.getBody());
            return RawResponse.builder()
                .status(response.status())
                .headers(response.headers())
                .body(response.bodyBytes())
                .build();
        } catch (Exception e) {
            // 失败时抛传输异常并保留原始异常；JDK 标准超时类型由 TransportException.of 自动归类。
            // 底层客户端抛的是非 JDK 超时异常时，用 TransportException.timeout(e) 显式标注为读取超时。
            throw TransportException.of(e);
        }
    }
}
```

待发请求含方法、已编码查询串的绝对地址、多值头、请求体字节、读取超时、连接超时、是否跟随重定向。原始响应含状态码、多值头、响应体字节与「未保留响应体」标记（传输未保留 body 时置 true，流程据此跳过解码与响应体快照）。

**超时归类**：`TransportException.of(cause)` 按异常类型自动识别，并把类名或消息含 `timeout`（忽略大小写）的异常也归为读取超时；底层客户端抛的是非 JDK 超时异常、或需要明确保证归类时，用 `TransportException.timeout(cause)` 显式标注。

### 4.2 自定义重试策略

策略只负责「要不要再试、试几次、等多久」，不负责降级与日志摘要。泛型在接口层，因此可以用 lambda 实现。

```java
public class MyRetryStrategy implements RetryStrategy<Object> {
    @Override
    public Object execute(RetryOperation<Object> operation) throws Exception {
        int attempt = 0;
        while (true) {
            attempt++;
            if (attempt > operation.hardLimit()) {
                throw new IllegalStateException("超过硬上限");
            }
            try {
                return operation.attempt();          // 一次完整尝试：第 1–7 步
            } catch (Exception failure) {
                RetryDecision decision = operation.decide(failure, attempt);  // 纯函数判定
                if (!decision.isRetry()) {
                    throw failure;
                }
                operation.beforeRetry(failure, attempt);   // 重试前的副作用：失效令牌
                Thread.sleep(decision.getSuggestedBackoff().toMillis());
            }
        }
    }
}
```

策略拿到的 `RetryOperation` 提供五个入口：`attempt()`、`decide(failure, attemptNumber)`、`beforeRetry(failure, attemptNumber)`、`settings()`、`hardLimit()`。流程侧自己统计尝试次数并设硬上限兜底，防止策略写错导致无限重试。

## 六、阻塞调用的代价

第一期只有阻塞式 `execute`，不提供异步变体。**重试退避期间占用调用线程**：默认配置（初始退避 1 秒、读取超时 20 秒）下，一次调用最坏可占用请求线程几十秒。需要并发时由使用方用自己的线程池包一层。

## 七、能力 → 代码位置

| 能力 | 源码位置 | 关键类型 |
|---|---|---|
| 客户端定义与调用入口 | [`client/`](src/main/java/cn/kennylee/banyan/thirdparty/client/) | `ThirdPartyClient`、`ThirdPartyClients`、`ThirdPartyClientBuilder` |
| 流程十步 | [`DefaultThirdPartyClient.java`](src/main/java/cn/kennylee/banyan/thirdparty/client/DefaultThirdPartyClient.java) | `DefaultThirdPartyClient` |
| 第三方声明的差异点 | [`ClientHooks.java`](src/main/java/cn/kennylee/banyan/thirdparty/client/ClientHooks.java) | `ClientHooks`、`ClientHooks.ResponseDecoder` |
| 请求描述与待发请求 | [`exchange/`](src/main/java/cn/kennylee/banyan/thirdparty/exchange/) | `HttpRequestSpec`、`MutableRequest`、`BodyForm`、`ContentTypes` |
| 交换快照与结果 | [`exchange/`](src/main/java/cn/kennylee/banyan/thirdparty/exchange/) | `ExchangeSnapshot`、`ExchangeResult`、`AttemptRecord` |
| 分类与判定函数看到的原始响应 | [`RawResponseView.java`](src/main/java/cn/kennylee/banyan/thirdparty/exchange/RawResponseView.java) | `RawResponseView` |
| 返回形态 | [`Shape.java`](src/main/java/cn/kennylee/banyan/thirdparty/exchange/Shape.java) | `Shape` |
| 失败分类与异常 | [`failure/`](src/main/java/cn/kennylee/banyan/thirdparty/failure/) | `FailureCategory`、`Failure`、`ThirdPartyException`、`ThirdPartyServerException`、`ThirdPartyTimeoutException`、`ThirdPartyBusinessException` |
| 重试设置与判定 | [`retry/`](src/main/java/cn/kennylee/banyan/thirdparty/retry/) | `RetrySettings`、`RetryDecisions`、`RetryDecision` |
| 重试策略扩展点与默认实现 | [`retry/`](src/main/java/cn/kennylee/banyan/thirdparty/retry/) | `RetryStrategy`、`RetryOperation`、`SimpleRetryStrategy` |
| 降级三层 | [`fallback/`](src/main/java/cn/kennylee/banyan/thirdparty/fallback/) | `Fallback`、`Fallbacks`、`FailureContext` |
| 只读 JSON 树 | [`json/`](src/main/java/cn/kennylee/banyan/thirdparty/json/) | `JsonNode`、`JsonReaders` |
| JSON 编解码接口与约定 | [`json/`](src/main/java/cn/kennylee/banyan/thirdparty/json/) | `ThirdPartyJsonCodec`、`JsonOptions`、`PropertyNaming`、`KeyOrdering`、`TypeReference` |
| 日志三层与选项 | [`log/`](src/main/java/cn/kennylee/banyan/thirdparty/log/) | `ExchangeLogger`、`ExchangeLogOptions`、`Slf4jExchangeLogger` |
| 查询参数与报文字段脱敏 | [`ExchangeMasking.java`](src/main/java/cn/kennylee/banyan/thirdparty/log/ExchangeMasking.java) | `ExchangeMasking` |
| 传输扩展点与默认实现 | [`transport/`](src/main/java/cn/kennylee/banyan/thirdparty/transport/) | `ExchangeHttpClient`、`JdkExchangeHttpClient`、`HttpClientCache`、`HttpClientVersion` |
| 传输的字节契约与失败归类 | [`transport/`](src/main/java/cn/kennylee/banyan/thirdparty/transport/) | `RawRequest`、`RawResponse`、`TransportException`、`TransportFailure` |
| 契约用例（公共测试包） | [`banyan-test` 的 contract 包](../../banyan-test/src/test/java/cn/kennylee/banyan/test/contract/) | `ExchangeHttpClientContract`、`RetryStrategyContract` |
