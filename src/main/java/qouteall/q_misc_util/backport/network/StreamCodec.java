package qouteall.q_misc_util.backport.network;

public interface StreamCodec<B, T> {
    T decode(B buf);
    
    void encode(B buf, T value);
    
    static <B, T> StreamCodec<B, T> of(StreamEncoder<B, T> encoder, StreamDecoder<B, T> decoder) {
        return new StreamCodec<>() {
            @Override
            public T decode(B buf) {
                return decoder.decode(buf);
            }
            
            @Override
            public void encode(B buf, T value) {
                encoder.encode(buf, value);
            }
        };
    }
    
    @FunctionalInterface
    interface StreamEncoder<B, T> {
        void encode(B buf, T value);
    }
    
    @FunctionalInterface
    interface StreamDecoder<B, T> {
        T decode(B buf);
    }
}
