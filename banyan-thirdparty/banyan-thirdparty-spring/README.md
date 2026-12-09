# banyan-thirdparty-spring

第三方 HTTP 防腐层的 Spring 装配：默认 JSON 编解码、默认传输与重试策略、配置属性与缺类降级。

## 一、模块能力

- **引入即用**：`banyan-thirdparty-core` 的流程需要 JSON 编解码，本模块提供基于 Jackson 的默认实现（委托 `banyan-commons-spring` 的 `ThirdPartyJsonCodec`），使用方不必自己写。
- **按第三方应用 JSON 约定**：为每个第三方构造一个带自己约定的编解码实例——命名策略、日期时间格式、null 处理、未知字段处理、Long 精度、键排序六项各自独立。
- **跨第三方默认值**：超时、重试、降级、日志、快照上限通过 `banyan.thirdparty.*` 统一配置，客户端 definition 未设置时取默认值。
- **使用者自定义 bean 优先**：传输、重试策略、JSON 编解码、日志输出四个默认 bean 全部 `@ConditionalOnMissingBean`，使用方注册同类型 bean 即覆盖。
- **缺类不拖垮应用**：classpath 缺少 Jackson 或自动配置基础设施类时跳过装配并打 WARN，应用正常启动；配置非法时启动失败并给出可定位的错误信息。

适合 Spring Boot 应用对接多家第三方。不提供「在配置文件里按名字声明第三方客户端」的能力——每家的签名、鉴权、成功判定都是代码。

## 二、引入

```xml
<dependency>
    <groupId>cn.kennylee.banyan</groupId>
    <artifactId>banyan-thirdparty-spring</artifactId>
    <version>0.1.0-SNAPSHOT</version>
</dependency>
```

## 三、声明客户端

用注入的 `ThirdPartyClientFactory` 声明，工厂已带上配置项默认值与容器里的默认 bean：

```java
@Bean
public ThirdPartyClient mixueClient(ThirdPartyClientFactory factory, MixueProperties props) {
    return factory.builder("mixue")
        .baseUrl(props.getBaseUrl())
        .logCoordinate("[WYM-3-MIXUE-00101]")
        .requestSigner(request -> request.query("sign",
            MixueSign.sign(props.getApiKey(), request.queryParams())))
        .successWhen(response -> "0".equals(response.json().path("retCode").asText()))
        .build();
}
```

基础地址与密钥由使用方自己的 `@ConfigurationProperties` 读，再传给构建器；`banyan.thirdparty.*` 只承载跨第三方的默认值。

## 四、配置

| 配置项 | 默认值 | 说明 |
|---|---|---|
| `enabled` | `true` | 总开关；关闭时不注册本模块任何 bean |
| `connect-timeout` | `3s` | 默认连接超时 |
| `read-timeout` | `20s` | 默认读取超时 |
| `retry.max-attempts` | `1` | 默认重试次数（含首次） |
| `retry.initial-backoff` | `1s` | 默认初始退避 |
| `retry.backoff-multiplier` | `1.0` | 默认退避倍数；大于 1 时指数增长 |
| `retry.max-backoff` | `30s` | 默认最大退避 |
| `retry.max-auth-retries` | `1` | 默认令牌失效重试上限 |
| `fallback.enabled` | `false` | 应用级降级总开关；关闭时不影响客户端级与接口级 |
| `fallback.on` | 服务器类失败类别 | 应用级可降级的失败类别 |
| `logging.enabled` | `true` | 是否输出交换日志 |
| `logging.summary-level` | `INFO` | 摘要层级别 |
| `logging.header-level` | `DEBUG` | 请求头层级别 |
| `logging.body-level` | `DEBUG` | 报文层级别；调到 `INFO` 即报文常开 |
| `logging.max-body-length` | `2048` | 日志报文打印上限 |
| `logging.mask-sensitive` | `true` | 是否对请求头脱敏 |
| `logging.masked-headers` | 鉴权头与第三方常见凭据头 | 脱敏请求头名单 |
| `logging.ignored-headers` | 空 | 不打印的请求头 |
| `snapshot.body-limit` | `64KB` | 快照报文上限（与日志截断独立） |

完整默认值与注释见 [`banyan-thirdparty-spring.yml`](banyan-thirdparty-spring.yml)；全仓总表见 [`../../CONFIGURATION.md`](../../CONFIGURATION.md)。

### 4.1 配置非法时启动失败

超时为负、重试次数非正、令牌失效重试上限为负、退避倍数小于 1、报文上限非正、降级类别或日志级别取值非法时，应用启动失败并给出可定位的错误信息——运行时失败不静默降级。

### 4.2 缺类行为

classpath 缺少 Jackson（`com.fasterxml.jackson.databind.ObjectMapper`）或 Spring Boot 自动配置基础设施类时，本模块跳过装配、打印一条说明「因缺 X 未装载」的 WARN 日志，应用正常启动。

## 五、JSON 约定

```java
factory.builder("hupun")
    .jsonOptions(JsonOptions.defaults()
        .naming(PropertyNaming.underline())          // 驼峰转下划线
        .dateTimePattern("yyyy-MM-dd HH:mm:ss")
        .includeNulls(false)
        .failOnUnknownProperties(false)
        .longAsString(true)
        .keyOrdering(KeyOrdering.NATURAL))           // 签名覆盖序列化后的 JSON 时需要
    .build();
```

两家第三方的约定互不影响。**命名策略只作用于未显式指定 JSON 名的属性**：属性上的 `@JsonProperty` 或自定义命名转换函数返回的名字不被覆盖，因此同一实体可混用驼峰与下划线。Map 的键原样输出，不被命名策略转换。

使用方为某个第三方提供自定义编解码（`jsonCodec(...)`）时，该第三方不再套用默认实现与 JSON 约定。

## 六、自定义传输与重试策略

core 不随库提供第三方适配实现（那会把新第三方依赖带进依赖树），使用方按自己的依赖版本写。

### 6.1 自定义传输

```java
@Bean
public ExchangeTransport hutoolTransport() {
    return request -> {
        try {
            HttpResponse response = HttpUtil.createRequest(
                    request.getMethod(), request.getUri().toString())
                .headerMap(request.getHeaders(), true)
                .body(request.getBody())
                .timeout((int) request.getReadTimeout().toMillis())
                .execute();
            return RawResponse.builder()
                .status(response.getStatus())
                .headers(response.headers())
                .body(response.bodyBytes())
                .build();
        } catch (Exception e) {
            throw TransportException.of(e);   // 归类由 TransportException.of 按异常类型判定
        }
    };
}
```

传输只负责收发字节：不解析响应体、不判定业务码、不打交换日志、不做重试。耗时由流程测量，任何自定义传输都自动获得耗时。注册为 bean 即全局生效；只想给某个第三方用时用 `builder.transport(...)`。

### 6.2 自定义重试策略

```java
@Bean
public RetryStrategy<Object> guavaRetryStrategy() {
    return operation -> {
        Retryer<Object> retryer = RetryerBuilder.<Object>newBuilder()
            .retryIfException(e -> operation.decide(e, 1).isRetry())
            .withWaitStrategy(WaitStrategies.fixedWait(
                operation.settings().getInitialBackoff().toMillis(), TimeUnit.MILLISECONDS))
            .withStopStrategy(StopStrategies.stopAfterAttempt(
                operation.settings().getMaxAttempts()))
            .withRetryListener(attempt -> operation.beforeRetry(
                attempt.getExceptionCause(), (int) attempt.getAttemptNumber()))
            .build();
        try {
            return retryer.call(operation::attempt);
        } catch (ExecutionException | RetryException e) {
            Throwable cause = e.getCause() == null ? e : e.getCause();
            if (cause instanceof RuntimeException runtime) {
                throw runtime;
            }
            throw new IllegalStateException(cause);
        }
    };
}
```

策略只负责「要不要再试、试几次、等多久」，不负责降级与日志摘要。流程侧自己统计尝试次数并设硬上限兜底（普通预算 + 令牌失效预算 + 1），防止策略写错导致无限重试。

## 七、阻塞调用的代价

第一期只有阻塞式调用，不提供异步变体。**重试退避期间占用调用线程**：默认配置（初始退避 1 秒、读取超时 20 秒）下，一次调用最坏可占用请求线程几十秒。需要并发时由使用方用自己的线程池包一层。

## 八、能力 → 代码位置

| 能力 | 源码位置 | 关键类型 |
|---|---|---|
| 自动配置与默认 bean | [`autoconfigure/`](src/main/java/cn/kennylee/banyan/thirdparty/autoconfigure/) | `ThirdPartyAutoConfiguration` |
| 缺类跳过并告警 | [`ThirdPartyMissingClassAutoConfiguration.java`](src/main/java/cn/kennylee/banyan/thirdparty/autoconfigure/ThirdPartyMissingClassAutoConfiguration.java) | `ThirdPartyMissingClassAutoConfiguration` |
| 配置属性 | [`ThirdPartyProperties.java`](src/main/java/cn/kennylee/banyan/thirdparty/autoconfigure/ThirdPartyProperties.java) | `ThirdPartyProperties` |
| 自动配置注册 | [`AutoConfiguration.imports`](src/main/resources/META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports) | — |
| 客户端工厂 | [`ThirdPartyClientFactory.java`](src/main/java/cn/kennylee/banyan/thirdparty/client/ThirdPartyClientFactory.java) | `ThirdPartyClientFactory` |
| 默认 JSON 编解码适配 | [`JacksonJsonCodecAdapter.java`](src/main/java/cn/kennylee/banyan/thirdparty/json/JacksonJsonCodecAdapter.java) | `JacksonJsonCodecAdapter` |
| 按约定构造编解码实例 | [`JacksonJsonCodecs.java`](src/main/java/cn/kennylee/banyan/thirdparty/json/JacksonJsonCodecs.java) | `JacksonJsonCodecs` |
| 配置参考 | [`banyan-thirdparty-spring.yml`](banyan-thirdparty-spring.yml) | — |
| 核心模块（流程、快照、失败、重试、降级、日志、传输） | [`banyan-thirdparty-core`](../banyan-thirdparty-core/README.md) | — |
