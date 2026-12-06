package cn.kennylee.banyan.remote;

/**
 * 注解上的三态开关：未填写时跟随 yaml，填写后以注解为准。
 *
 * @author kennylee
 * @since 0.1.0
 */
public enum TriState {

    /**
     * 未填写，跟随 yaml 中对应的开关。
     */
    FOLLOW,

    /**
     * 强制开启，优先于 yaml。
     */
    ENABLED,

    /**
     * 强制关闭，优先于 yaml。
     */
    DISABLED;

    /**
     * 结合 yaml 中的开关得出最终结果。
     *
     * @param globalEnabled yaml 中的开关
     * @return 最终是否开启
     */
    public boolean resolve(boolean globalEnabled) {
        return switch (this) {
            case ENABLED -> true;
            case DISABLED -> false;
            case FOLLOW -> globalEnabled;
        };
    }
}
