package qouteall.q_misc_util.platform;

final class PlatformClientHolder {
    static final PlatformClient INSTANCE = load();
    
    private static PlatformClient load() {
        try {
            return (PlatformClient) Class.forName("qouteall.q_misc_util.platform.PlatformClientImpl")
                .getDeclaredConstructor().newInstance();
        }
        catch (ReflectiveOperationException e) {
            throw new IllegalStateException("The loader's PlatformClientImpl is missing", e);
        }
    }
    
    private PlatformClientHolder() {
    }
}
