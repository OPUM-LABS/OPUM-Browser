/*
 * From Termux's terminal-emulator (https://github.com/termux/termux-app), Apache License 2.0, see LICENSE-APACHE-2.0.txt
 * in ssh/term. Changed for OPUM Browser: package name; no local process (JNI) any more — the terminal is fed by an SSH
 * channel through {@link #receive} and its typing is read by the connection through {@link #readInput}.
 */
package ch.opumlabs.opumbrowser.ssh.term;

import android.os.Handler;
import android.os.Looper;
import android.os.Message;

import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * One terminal: the emulator, the bytes coming from the server (shown on the main thread) and the bytes typed (sent by
 * the connection's writer thread). The view needs {@link #getEmulator}, {@link #updateSize}, {@link #write} and
 * {@link #writeCodePoint}.
 */
public final class TerminalSession extends TerminalOutput {

    /** The other end: told the terminal's size (first and on every change). */
    public interface SizeListener {
        void onSize(int columns, int rows, int cellWidthPixels, int cellHeightPixels);
    }

    private static final int MSG_NEW_INPUT = 1;
    private static final int MSG_FINISHED = 4;

    TerminalEmulator mEmulator;

    /** Written by the connection's reader thread, read on the main thread into the emulator. */
    final ByteQueue mRemoteToTerminalQueue = new ByteQueue(64 * 1024);
    /** Whether a {@link #MSG_NEW_INPUT} is already on its way to the main thread: one is enough to empty the queue. */
    private final AtomicBoolean mNewInputMessagePending = new AtomicBoolean();
    /**
     * Written on the main thread (typing), read by the connection's writer thread. Grows instead of waiting: the writer
     * thread may sit on a slow network or not have started yet (still connecting), and the main thread must not wait.
     */
    final ByteQueue mTerminalToRemoteQueue = new ByteQueue(4096, 1024 * 1024);
    private final byte[] mUtf8InputBuffer = new byte[5];

    TerminalSessionClient mClient;
    private final Integer mTranscriptRows;
    private SizeListener mSizeListener;
    private volatile boolean mRunning = true;

    /** Set by the app: the name shown for the session (the host's name). */
    public String mSessionName;

    private final Handler mMainThreadHandler = new MainThreadHandler();

    public TerminalSession(Integer transcriptRows, TerminalSessionClient client) {
        this.mTranscriptRows = transcriptRows;
        this.mClient = client;
    }

    public void updateTerminalSessionClient(TerminalSessionClient client) {
        mClient = client;
        if (mEmulator != null) mEmulator.updateTerminalSessionClient(client);
    }

    /** Who is told the terminal's size; told at once when the emulator already has one. */
    public void setSizeListener(SizeListener listener) {
        mSizeListener = listener;
        if (listener != null && mEmulator != null) {
            listener.onSize(mEmulator.mColumns, mEmulator.mRows, mEmulator.getCellWidthPixels(), mEmulator.getCellHeightPixels());
        }
    }

    /** The view's size changed: start or reflow the emulator and tell the other end. */
    public void updateSize(int columns, int rows, int cellWidthPixels, int cellHeightPixels) {
        if (mEmulator == null) {
            mEmulator = new TerminalEmulator(this, columns, rows, cellWidthPixels, cellHeightPixels, mTranscriptRows, mClient);
            // what arrived before the view had a size
            mMainThreadHandler.sendEmptyMessage(MSG_NEW_INPUT);
        } else {
            mEmulator.resize(columns, rows, cellWidthPixels, cellHeightPixels);
        }
        if (mSizeListener != null) mSizeListener.onSize(columns, rows, cellWidthPixels, cellHeightPixels);
    }

    public String getTitle() {
        return (mEmulator == null) ? null : mEmulator.getTitle();
    }

    /** Bytes from the server (any thread). */
    public void receive(byte[] data, int offset, int count) {
        if (count <= 0) return;
        mRemoteToTerminalQueue.write(data, offset, count);
        if (mNewInputMessagePending.compareAndSet(false, true) && !mMainThreadHandler.sendEmptyMessage(MSG_NEW_INPUT)) {
            mNewInputMessagePending.set(false);
        }
    }

    /** Text shown in the terminal that does not come from the server (status lines), any thread. */
    public void showLocal(String text) {
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        receive(bytes, 0, bytes.length);
    }

    /**
     * Typed bytes for the server, waiting until there are some (the connection's writer thread); -1 once the session
     * is closed.
     */
    public int readInput(byte[] buffer) {
        return mTerminalToRemoteQueue.read(buffer, true);
    }

    /** The connection ended ([message] is shown in the terminal); typing goes nowhere from now on. */
    public void finished(String message) {
        mRunning = false;
        mTerminalToRemoteQueue.close();
        Message msg = mMainThreadHandler.obtainMessage(MSG_FINISHED, message);
        mMainThreadHandler.sendMessage(msg);
    }

    public boolean isRunning() {
        return mRunning;
    }

    /** Typing: to the server while connected (never waits; dropped when far more is waiting than a network takes). */
    @Override
    public void write(byte[] data, int offset, int count) {
        if (mRunning && count > 0) mTerminalToRemoteQueue.offer(data, offset, count);
    }

    /** The Unicode code point typed, as UTF-8. */
    public void writeCodePoint(boolean prependEscape, int codePoint) {
        if (codePoint > 1114111 || (codePoint >= 0xD800 && codePoint <= 0xDFFF)) {
            throw new IllegalArgumentException("Invalid code point: " + codePoint);
        }
        int bufferPosition = 0;
        if (prependEscape) mUtf8InputBuffer[bufferPosition++] = 27;
        if (codePoint <= 0b1111111) {
            mUtf8InputBuffer[bufferPosition++] = (byte) codePoint;
        } else if (codePoint <= 0b11111111111) {
            mUtf8InputBuffer[bufferPosition++] = (byte) (0b11000000 | (codePoint >> 6));
            mUtf8InputBuffer[bufferPosition++] = (byte) (0b10000000 | (codePoint & 0b111111));
        } else if (codePoint <= 0b1111111111111111) {
            mUtf8InputBuffer[bufferPosition++] = (byte) (0b11100000 | (codePoint >> 12));
            mUtf8InputBuffer[bufferPosition++] = (byte) (0b10000000 | ((codePoint >> 6) & 0b111111));
            mUtf8InputBuffer[bufferPosition++] = (byte) (0b10000000 | (codePoint & 0b111111));
        } else {
            mUtf8InputBuffer[bufferPosition++] = (byte) (0b11110000 | (codePoint >> 18));
            mUtf8InputBuffer[bufferPosition++] = (byte) (0b10000000 | ((codePoint >> 12) & 0b111111));
            mUtf8InputBuffer[bufferPosition++] = (byte) (0b10000000 | ((codePoint >> 6) & 0b111111));
            mUtf8InputBuffer[bufferPosition++] = (byte) (0b10000000 | (codePoint & 0b111111));
        }
        write(mUtf8InputBuffer, 0, bufferPosition);
    }

    public TerminalEmulator getEmulator() {
        return mEmulator;
    }

    protected void notifyScreenUpdate() {
        if (mClient != null) mClient.onTextChanged(this);
    }

    public void reset() {
        if (mEmulator == null) return;
        mEmulator.reset();
        notifyScreenUpdate();
    }

    @Override
    public void titleChanged(String oldTitle, String newTitle) {
        if (mClient != null) mClient.onTitleChanged(this);
    }

    @Override
    public void onCopyTextToClipboard(String text) {
        if (mClient != null) mClient.onCopyTextToClipboard(this, text);
    }

    @Override
    public void onPasteTextFromClipboard() {
        if (mClient != null) mClient.onPasteTextFromClipboard(this);
    }

    @Override
    public void onBell() {
        if (mClient != null) mClient.onBell(this);
    }

    @Override
    public void onColorsChanged() {
        if (mClient != null) mClient.onColorsChanged(this);
    }

    // lives exactly as long as its session (it only hands the session's output to the main thread)
    @android.annotation.SuppressLint("HandlerLeak")
    private final class MainThreadHandler extends Handler {
        final byte[] mReceiveBuffer = new byte[64 * 1024];

        MainThreadHandler() {
            super(Looper.getMainLooper());
        }

        @Override
        public void handleMessage(Message msg) {
            // reset before reading, so bytes written after the queue is empty send the next message
            if (msg.what == MSG_NEW_INPUT) mNewInputMessagePending.set(false);
            // before the view has a size there is no emulator yet: the bytes wait in the queue
            if (mEmulator == null) return;
            int bytesRead;
            while ((bytesRead = mRemoteToTerminalQueue.read(mReceiveBuffer, false)) > 0) {
                mEmulator.append(mReceiveBuffer, bytesRead);
            }
            if (msg.what == MSG_FINISHED && msg.obj instanceof String) {
                byte[] bytes = ((String) msg.obj).getBytes(StandardCharsets.UTF_8);
                mEmulator.append(bytes, bytes.length);
            }
            notifyScreenUpdate();
            if (msg.what == MSG_FINISHED && mClient != null) mClient.onSessionFinished(TerminalSession.this);
        }
    }
}
