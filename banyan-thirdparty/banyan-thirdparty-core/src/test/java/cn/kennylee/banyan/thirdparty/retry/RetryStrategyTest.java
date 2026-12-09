package cn.kennylee.banyan.thirdparty.retry;

import cn.kennylee.banyan.thirdparty.client.ThirdPartyClient;
import cn.kennylee.banyan.thirdparty.exchange.HttpRequestSpec;
import cn.kennylee.banyan.thirdparty.failure.Failure;
import cn.kennylee.banyan.thirdparty.failure.FailureCategory;
import cn.kennylee.banyan.thirdparty.failure.ThirdPartyException;
import cn.kennylee.banyan.thirdparty.support.ScriptedTransport;
import cn.kennylee.banyan.thirdparty.support.TestClients;
import org.junit.jupiter.api.Test;

import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 重试策略 SPI 与流程侧硬上限测试。
 *
 * @author kennylee
 * @since 0.1.0
 */
class RetryStrategyTest {

    /** 重试策略接口只有一个执行方法。 */
    @Test
    void strategyInterfaceHasSingleExecuteMethod() {
        // given
        java.lang.reflect.Method[] methods = RetryStrategy.class.getMethods();

        // then
        assertEquals(1, methods.length);
        assertEquals("execute", methods[0].getName());
    }

    /** 重试操作提供四个入口：尝试、判定、重试前副作用、重试设置与硬上限。 */
    @Test
    void operationExposesRequiredHooks() {
        // given
        List<String> names = new ArrayList<>();
        for (java.lang.reflect.Method method : RetryOperation.class.getMethods()) {
            names.add(method.getName());
        }

        // then
        assertTrue(names.contains("attempt"));
        assertTrue(names.contains("decide"));
        assertTrue(names.contains("beforeRetry"));
        assertTrue(names.contains("settings"));
        assertTrue(names.contains("hardLimit"));
    }

    /** 使用方为某个第三方提供自定义策略时，该第三方按自定义策略重试。 */
    @Test
    void customStrategyIsUsedForThatClient() {
        // given
        ScriptedTransport transport = new ScriptedTransport()
                .failWith(new HttpTimeoutException("timeout"))
                .respondOk("{\"code\":\"0\"}");
        AtomicInteger strategyCalls = new AtomicInteger();

        RetryStrategy custom = operation -> {
            strategyCalls.incrementAndGet();
            // 自定义策略：只试两次，不看判定
            try {
                return operation.attempt();
            } catch (Exception first) {
                operation.beforeRetry(first, 1);
                return operation.attempt();
            }
        };

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .retryStrategy(custom)
                .build();

        // when
        client.execute(HttpRequestSpec.get("/orders"), String.class);

        // then
        assertEquals(1, strategyCalls.get());
        assertEquals(2, transport.callCount());
    }

    /** 自定义策略不受默认策略的判定约束：判定不重试时它仍可重试。 */
    @Test
    void customStrategyCanIgnoreDecision() {
        // given
        ScriptedTransport transport = new ScriptedTransport()
                .respondOk("{\"code\":\"1001\"}")
                .respondOk("{\"code\":\"0\"}");

        // 默认策略对业务失败不重试；自定义策略无条件再试一次
        RetryStrategy custom = operation -> {
            try {
                return operation.attempt();
            } catch (Exception first) {
                operation.beforeRetry(first, 1);
                return operation.attempt();
            }
        };

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .successWhen(response -> "0".equals(response.json().path("code").asText()))
                .retryStrategy(custom)
                .build();

        // when
        client.execute(HttpRequestSpec.get("/orders"), String.class);

        // then
        assertEquals(2, transport.callCount());
    }

    /** 流程侧硬上限：自定义策略无条件重试时，流程在达到上限时抛异常。 */
    @Test
    void pipelineHardLimitStopsRunawayCustomStrategy() {
        // given
        // 给足应答，验证是流程拦下的而不是替身脚本用尽
        ScriptedTransport transport = new ScriptedTransport();
        for (int i = 0; i < 20; i++) {
            transport.failWith(new HttpTimeoutException("timeout"));
        }
        AtomicInteger attempts = new AtomicInteger();

        // 无条件重试的失控策略：不看判定，不设上限。
        // 流程抛出的硬上限异常标记为不可重试，策略收到后停止——这是流程给策略的终止信号。
        RetryStrategy<Object> runaway = operation -> {
            while (true) {
                attempts.incrementAndGet();
                try {
                    return operation.attempt();
                } catch (ThirdPartyException e) {
                    if (!e.isRetryable()) {
                        throw e;
                    }
                    operation.beforeRetry(e, attempts.get());
                }
            }
        };

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .retry(RetrySettings.defaults().maxAttempts(2))
                .retryStrategy(runaway)
                .build();

        // when
        ThirdPartyException exception = assertThrows(ThirdPartyException.class,
                () -> client.execute(HttpRequestSpec.get("/orders"), String.class));

        // then
        // 硬上限 = 普通预算 2 + 令牌失效预算 1 + 1 = 4
        assertTrue(transport.callCount() <= 4,
                "流程应在硬上限内拦下失控策略，实际调用 " + transport.callCount() + " 次");
        assertFalse(exception.isRetryable());
    }

    /** 硬上限的异常类别为自定义，标记不可重试。 */
    @Test
    void hardLimitExceptionIsNotRetryable() {
        // given
        ScriptedTransport transport = new ScriptedTransport();
        for (int i = 0; i < 20; i++) {
            transport.failWith(new HttpTimeoutException("timeout"));
        }

        RetryStrategy<Object> runaway = operation -> {
            while (true) {
                try {
                    return operation.attempt();
                } catch (ThirdPartyException e) {
                    if (!e.isRetryable()) {
                        throw e;
                    }
                    operation.beforeRetry(e, 1);
                }
            }
        };

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .retry(RetrySettings.defaults().maxAttempts(1).maxAuthRetries(0))
                .retryStrategy(runaway)
                .build();

        // when
        ThirdPartyException exception = assertThrows(ThirdPartyException.class,
                () -> client.execute(HttpRequestSpec.get("/orders"), String.class));

        // then
        assertFalse(exception.isRetryable());
    }

    /** 自定义策略正常返回时流程照常产出结果与快照。 */
    @Test
    void customStrategyProducesResultWithSnapshot() {
        // given
        ScriptedTransport transport = new ScriptedTransport().respondOk("{\"code\":\"0\"}");

        RetryStrategy custom = RetryOperation::attempt;

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .successWhen(response -> "0".equals(response.json().path("code").asText()))
                .retryStrategy(custom)
                .build();

        // when
        var result = client.execute(HttpRequestSpec.get("/orders"), String.class);

        // then
        assertEquals(1, transport.callCount());
        assertEquals(1, result.getSnapshot().getAttempts());
    }

    /** 流程交给策略的判定入口给出正确的判定。 */
    @Test
    void pipelineSuppliesWorkingDecideHook() {
        // given
        ScriptedTransport transport = new ScriptedTransport()
                .failWith(new HttpTimeoutException("timeout"))
                .respondOk("{\"code\":\"0\"}");
        List<RetryDecision> decisions = new ArrayList<>();

        RetryStrategy inspecting = operation -> {
            try {
                return operation.attempt();
            } catch (Exception e) {
                decisions.add(operation.decide(e, 1));
                operation.beforeRetry(e, 1);
                return operation.attempt();
            }
        };

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .retry(RetrySettings.defaults().maxAttempts(2))
                .retryStrategy(inspecting)
                .build();

        // when
        client.execute(HttpRequestSpec.get("/orders"), String.class);

        // then
        assertEquals(1, decisions.size());
        assertTrue(decisions.get(0).isRetry());
        assertFalse(decisions.get(0).isEvictToken());
        assertEquals(Duration.ofSeconds(1), decisions.get(0).getSuggestedBackoff());
    }

    /** 流程交给策略的硬上限等于普通预算加令牌失效预算加一。 */
    @Test
    void pipelineSuppliesCorrectHardLimit() {
        // given
        ScriptedTransport transport = new ScriptedTransport().respondOk("{\"code\":\"0\"}");
        int[] hardLimit = new int[1];

        RetryStrategy inspecting = operation -> {
            hardLimit[0] = operation.hardLimit();
            return operation.attempt();
        };

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .retry(RetrySettings.defaults().maxAttempts(3).maxAuthRetries(2))
                .retryStrategy(inspecting)
                .build();

        // when
        client.execute(HttpRequestSpec.get("/orders"), String.class);

        // then
        assertEquals(3 + 2 + 1, hardLimit[0]);
    }

    /** 流程交给策略的重试设置与客户端配置一致。 */
    @Test
    void pipelineSuppliesSettings() {
        // given
        ScriptedTransport transport = new ScriptedTransport().respondOk("{\"code\":\"0\"}");
        RetrySettings[] seen = new RetrySettings[1];

        RetryStrategy inspecting = operation -> {
            seen[0] = operation.settings();
            return operation.attempt();
        };

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .retry(RetrySettings.defaults().maxAttempts(5))
                .retryStrategy(inspecting)
                .build();

        // when
        client.execute(HttpRequestSpec.get("/orders"), String.class);

        // then
        assertEquals(5, seen[0].getMaxAttempts());
    }

    /** 单次调用覆盖普通预算时，策略拿到的设置随之变化。 */
    @Test
    void perCallOverrideReachesStrategySettings() {
        // given
        ScriptedTransport transport = new ScriptedTransport().respondOk("{\"code\":\"0\"}");
        RetrySettings[] seen = new RetrySettings[1];

        RetryStrategy inspecting = operation -> {
            seen[0] = operation.settings();
            return operation.attempt();
        };

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .retry(RetrySettings.defaults().maxAttempts(2))
                .retryStrategy(inspecting)
                .build();

        // when
        client.execute(HttpRequestSpec.get("/orders").maxAttempts(7), String.class);

        // then
        assertEquals(7, seen[0].getMaxAttempts());
    }

    /** 判定入口对鉴权失效返回「先失效令牌」。 */
    @Test
    void decideHookAsksTokenEvictionForAuth() {
        // given
        ScriptedTransport transport = new ScriptedTransport()
                .respondOk("{\"code\":\"400001\"}")
                .respondOk("{\"code\":\"0\"}");
        List<RetryDecision> decisions = new ArrayList<>();

        RetryStrategy inspecting = operation -> {
            try {
                return operation.attempt();
            } catch (Exception e) {
                decisions.add(operation.decide(e, 1));
                operation.beforeRetry(e, 1);
                return operation.attempt();
            }
        };

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .tokenSupplier(() -> "token", () -> {
                })
                .authApplier((request, token) -> request.header("token", token))
                .errorClassifier(response -> "400001".equals(response.json().path("code").asText())
                        ? Failure.of(FailureCategory.AUTH, "400001", "令牌失效") : null)
                .successWhen(response -> "0".equals(response.json().path("code").asText()))
                .retry(RetrySettings.defaults().maxAttempts(1))
                .retryStrategy(inspecting)
                .build();

        // when
        client.execute(HttpRequestSpec.get("/orders"), String.class);

        // then
        assertEquals(1, decisions.size());
        assertTrue(decisions.get(0).isRetry());
        assertTrue(decisions.get(0).isEvictToken());
    }
}
