package com.xnacro.hazri.util;

import android.os.Handler;
import android.os.Looper;

import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Shared thread pools for network/crypto I/O and main-thread UI callbacks.
 */
public final class AppExecutors {

    private final ExecutorService ioExecutor = Executors.newCachedThreadPool();
    private final Executor mainExecutor = new MainThreadExecutor();

    public ExecutorService io() {
        return ioExecutor;
    }

    public Executor main() {
        return mainExecutor;
    }

    private static final class MainThreadExecutor implements Executor {
        private final Handler handler = new Handler(Looper.getMainLooper());

        @Override
        public void execute(Runnable command) {
            if (Looper.myLooper() == Looper.getMainLooper()) {
                command.run();
            } else {
                handler.post(command);
            }
        }
    }
}
