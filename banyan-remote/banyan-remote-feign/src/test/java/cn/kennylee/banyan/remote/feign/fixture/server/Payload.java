package cn.kennylee.banyan.remote.feign.fixture.server;

import jakarta.validation.constraints.NotBlank;

/**
 * 校验测试的请求载体。
 *
 * @param name 名称
 * @author kennylee
 * @since 0.1.0
 */
public record Payload(@NotBlank String name) {
}
