package qouteall.q_misc_util.platform;

final class PlatformHolder {
    static final Platform INSTANCE = load();
    
    private static Platform load() {
        try {
            return (Platform) Class.forName("qouteall.q_misc_util.platform.PlatformImpl")
                .getDeclaredConstructor().newInstance();
        }
        catch (ReflectiveOperationException e) {
            throw new IllegalStateException("The loader's PlatformImpl is missing", e);
        }
    }
    
    private PlatformHolder() {
    }
}
