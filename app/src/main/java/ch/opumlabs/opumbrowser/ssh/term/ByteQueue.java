/*
 * From Termux's terminal-emulator (https://github.com/termux/termux-app), Apache License 2.0, see LICENSE-APACHE-2.0.txt in
 * ssh/term. Changed for OPUM Browser: package name; {@link #offer} (never waits, grows up to a limit).
 */
package ch.opumlabs.opumbrowser.ssh.term;

/** A circular byte buffer allowing one producer and one consumer thread. */
final class ByteQueue {

    private byte[] mBuffer;
    private final int mMaxSize;
    private int mHead;
    private int mStoredBytes;
    private boolean mOpen = true;

    public ByteQueue(int size) {
        this(size, size);
    }

    /** A queue that starts at {@code size} bytes and grows up to {@code maxSize} for {@link #offer}. */
    public ByteQueue(int size, int maxSize) {
        mBuffer = new byte[size];
        mMaxSize = Math.max(size, maxSize);
    }

    /**
     * Writes the bytes without waiting (for the main thread): the queue grows when full, up to its limit. Returns false,
     * and writes nothing, when they do not fit or the queue is closed.
     */
    public synchronized boolean offer(byte[] buffer, int offset, int length) {
        if (!mOpen || length <= 0) return false;
        int needed = mStoredBytes + length;
        if (needed > mMaxSize) return false;
        if (needed > mBuffer.length) {
            byte[] bigger = new byte[Math.min(mMaxSize, Math.max(needed, mBuffer.length * 2))];
            int firstRun = Math.min(mStoredBytes, mBuffer.length - mHead);
            System.arraycopy(mBuffer, mHead, bigger, 0, firstRun);
            System.arraycopy(mBuffer, 0, bigger, firstRun, mStoredBytes - firstRun);
            mBuffer = bigger;
            mHead = 0;
        }
        final boolean wasEmpty = mStoredBytes == 0;
        int bufferLength = mBuffer.length;
        int tail = (mHead + mStoredBytes) % bufferLength;
        int firstRun = Math.min(length, bufferLength - tail);
        System.arraycopy(buffer, offset, mBuffer, tail, firstRun);
        System.arraycopy(buffer, offset + firstRun, mBuffer, 0, length - firstRun);
        mStoredBytes += length;
        if (wasEmpty) notify();
        return true;
    }

    public synchronized void close() {
        mOpen = false;
        notify();
    }

    public synchronized int read(byte[] buffer, boolean block) {
        while (mStoredBytes == 0 && mOpen) {
            if (block) {
                try {
                    wait();
                } catch (InterruptedException e) {
                    // Ignore.
                }
            } else {
                return 0;
            }
        }
        if (!mOpen) return -1;

        int totalRead = 0;
        int bufferLength = mBuffer.length;
        boolean wasFull = bufferLength == mStoredBytes;
        int length = buffer.length;
        int offset = 0;
        while (length > 0 && mStoredBytes > 0) {
            int oneRun = Math.min(bufferLength - mHead, mStoredBytes);
            int bytesToCopy = Math.min(length, oneRun);
            System.arraycopy(mBuffer, mHead, buffer, offset, bytesToCopy);
            mHead += bytesToCopy;
            if (mHead >= bufferLength) mHead = 0;
            mStoredBytes -= bytesToCopy;
            length -= bytesToCopy;
            offset += bytesToCopy;
            totalRead += bytesToCopy;
        }
        if (wasFull) notify();
        return totalRead;
    }

    /**
     * Attempt to write the specified portion of the provided buffer to the queue.
     * <p/>
     * Returns whether the output was totally written, false if it was closed before.
     */
    public boolean write(byte[] buffer, int offset, int lengthToWrite) {
        if (lengthToWrite + offset > buffer.length) {
            throw new IllegalArgumentException("length + offset > buffer.length");
        } else if (lengthToWrite <= 0) {
            throw new IllegalArgumentException("length <= 0");
        }

        synchronized (this) {
            final int bufferLength = mBuffer.length;
            while (lengthToWrite > 0) {
                while (bufferLength == mStoredBytes && mOpen) {
                    try {
                        wait();
                    } catch (InterruptedException e) {
                        // Ignore.
                    }
                }
                if (!mOpen) return false;
                final boolean wasEmpty = mStoredBytes == 0;
                int bytesToWriteBeforeWaiting = Math.min(lengthToWrite, bufferLength - mStoredBytes);
                lengthToWrite -= bytesToWriteBeforeWaiting;

                while (bytesToWriteBeforeWaiting > 0) {
                    int tail = mHead + mStoredBytes;
                    int oneRun;
                    if (tail >= bufferLength) {
                        // Buffer: [.............]
                        // ________________H_______T
                        // =>
                        // Buffer: [.............]
                        // ___________T____H
                        // onRun= _____----_
                        tail = tail - bufferLength;
                        oneRun = mHead - tail;
                    } else {
                        oneRun = bufferLength - tail;
                    }
                    int bytesToCopy = Math.min(oneRun, bytesToWriteBeforeWaiting);
                    System.arraycopy(buffer, offset, mBuffer, tail, bytesToCopy);
                    offset += bytesToCopy;
                    bytesToWriteBeforeWaiting -= bytesToCopy;
                    mStoredBytes += bytesToCopy;
                }
                if (wasEmpty) notify();
            }
        }
        return true;
    }
}
