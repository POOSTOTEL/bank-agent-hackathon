package by.bankagent.facade.speech;

import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;

/**
 * Lets a recording through up to a size limit and fails the read that crosses it, so that an
 * oversized upload stops being forwarded without ever being held in memory.
 */
public final class BoundedAudioStream extends FilterInputStream {

    private final long maxBytes;
    private long readBytes;
    private boolean limitExceeded;

    public BoundedAudioStream(InputStream audio, long maxBytes) {
        super(audio);
        this.maxBytes = maxBytes;
    }

    public boolean limitExceeded() {
        return limitExceeded;
    }

    @Override
    public int read() throws IOException {
        int value = super.read();
        if (value >= 0) {
            count(1);
        }
        return value;
    }

    @Override
    public int read(byte[] buffer, int offset, int length) throws IOException {
        int read = super.read(buffer, offset, length);
        if (read > 0) {
            count(read);
        }
        return read;
    }

    private void count(int bytes) throws IOException {
        readBytes += bytes;
        if (readBytes > maxBytes) {
            limitExceeded = true;
            throw new IOException("Recording is larger than " + maxBytes + " bytes");
        }
    }
}
