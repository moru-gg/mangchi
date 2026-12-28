package sun.misc;

public class Unsafe {
    public native Object allocateInstance(Class<?> type) throws InstantiationException;
}
