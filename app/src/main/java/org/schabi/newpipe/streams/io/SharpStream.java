/*
 * Adaptado de NewPipe (https://github.com/TeamNewPipe/NewPipe), GPL-3.0.
 * Autor original del componente: kapodamy.
 */
package org.schabi.newpipe.streams.io;

import java.io.Closeable;
import java.io.Flushable;
import java.io.IOException;

/**
 * Adaptación de SharpStream de NewPipe para trabajar con archivos locales. La implementación
 * concreta utilizada aquí es {@link FileSharpStream}.
 */
public abstract class SharpStream implements Closeable, Flushable {
    public abstract int read() throws IOException;

    public abstract int read(byte[] buffer) throws IOException;

    public abstract int read(byte[] buffer, int offset, int count) throws IOException;

    public abstract long skip(long amount) throws IOException;

    public abstract long available();

    public abstract void rewind() throws IOException;

    public abstract boolean isClosed();

    @Override
    public abstract void close();

    public abstract boolean canRewind();

    public abstract boolean canRead();

    public abstract boolean canWrite();

    public boolean canSetLength() {
        return false;
    }

    public boolean canSeek() {
        return false;
    }

    public abstract void write(byte value) throws IOException;

    public abstract void write(byte[] buffer) throws IOException;

    public abstract void write(byte[] buffer, int offset, int count) throws IOException;

    public void flush() throws IOException {
        // STUB
    }

    public void setLength(final long length) throws IOException {
        throw new IOException("Not implemented");
    }

    public void seek(final long offset) throws IOException {
        throw new IOException("Not implemented");
    }

    public long length() throws IOException {
        throw new UnsupportedOperationException("Unsupported operation");
    }
}
