package android.media;

/** The one in the SDK only throws; this lets the tests read clips on a PC. */
public abstract class MediaDataSource implements java.io.Closeable {
    public abstract int readAt(long position, byte[] buffer, int offset, int size) throws java.io.IOException;
    public abstract long getSize() throws java.io.IOException;
}
