package io.github.carstenartur.postscript;

/** Per-reference attributes. The source retains its position, open state and VM lifetime. */
record FileView(Object source,Access access,boolean executable) {
    enum Access { NORMAL, READ_ONLY, EXECUTE_ONLY, NONE }
    static Object stream(Object value){return value instanceof FileView f?f.source:value;}
    static Access accessOf(Object value){return value instanceof FileView f?f.access:Access.NORMAL;}
    static boolean executable(Object value){return value instanceof FileView f&&f.executable;}
    static boolean readable(Object value){
        if(accessOf(value).ordinal()>Access.READ_ONLY.ordinal())return false;
        Object file=stream(value);
        return file instanceof VirtualFile v?v.isInput():!(file instanceof EncodeFilter);
    }
    static boolean writable(Object value){
        if(accessOf(value)!=Access.NORMAL)return false;
        Object file=stream(value);
        return file instanceof VirtualFile v?v.isOutput():file instanceof EncodeFilter;
    }
    static Object forReading(Object value){
        if(!readable(value))throw new IllegalArgumentException("invalidaccess");
        return stream(value);
    }
}
