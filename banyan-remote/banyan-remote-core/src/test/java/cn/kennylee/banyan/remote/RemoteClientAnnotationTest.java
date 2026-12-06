package cn.kennylee.banyan.remote;

import org.junit.jupiter.api.Test;

import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link RemoteClient} 注解的契约测试。
 *
 * @author kennylee
 * @since 0.1.0
 */
class RemoteClientAnnotationTest {

    /**
     * 注解默认值：名称类属性为空，三态属性跟随 yaml。
     */
    @Test
    void hasEmptyDefaultsAndFollowsYaml() {
        // given
        RemoteClient annotation = DefaultClient.class.getAnnotation(RemoteClient.class);
        assertNotNull(annotation);

        // then
        assertEquals("", annotation.name());
        assertEquals("", annotation.url());
        assertEquals("", annotation.contextId());
        assertEquals("", annotation.path());
        assertEquals(TriState.FOLLOW, annotation.client());
        assertEquals(TriState.FOLLOW, annotation.server());
    }

    /**
     * 注解必须保留到运行时，否则注册阶段读不到。
     */
    @Test
    void isRetainedAtRuntime() {
        // when
        Retention retention = RemoteClient.class.getAnnotation(Retention.class);

        // then
        assertNotNull(retention);
        assertEquals(RetentionPolicy.RUNTIME, retention.value());
    }

    /**
     * 注解只能标注在类型上，避免误标到方法。
     */
    @Test
    void targetsTypesOnly() {
        // when
        Target target = RemoteClient.class.getAnnotation(Target.class);

        // then
        assertNotNull(target);
        assertTrue(java.util.Arrays.asList(target.value()).contains(java.lang.annotation.ElementType.TYPE));
    }

    /**
     * 默认客户端，用于读取注解默认值。
     *
     * @author kennylee
     * @since 0.1.0
     */
    @RemoteClient
    interface DefaultClient {
    }
}
