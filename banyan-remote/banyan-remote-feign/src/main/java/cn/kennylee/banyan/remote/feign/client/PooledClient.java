package cn.kennylee.banyan.remote.feign.client;

import feign.Client;

/**
 * 连接池客户端与它需要释放的资源。
 *
 * @param client Feign 客户端
 * @param resource 需要释放的资源，可为 {@code null}
 * @author kennylee
 * @since 0.1.0
 */
public record PooledClient(Client client, AutoCloseable resource) {
}
