// Sending one call for Approov Shapes App Demo (using GRPC)
//
// MIT License
//
// Copyright (c) 2016-present, Approov Ltd.
//
// Permission is hereby granted, free of charge, to any person obtaining a copy of this software and associated documentation files
// (the "Software"), to deal in the Software without restriction, including without limitation the rights to use, copy, modify, merge,
// publish, distribute, sublicense, and/or sell copies of the Software, and to permit persons to whom the Software is furnished to do so,
// subject to the following conditions:
//
// The above copyright notice and this permission notice shall be included in all copies or substantial portions of the Software.
//
// THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF
// MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR
// ANY CLAIM, DAMAGES OR OTHER LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM, OUT OF OR IN CONNECTION WITH
// THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE SOFTWARE.

package io.approov.shapes;

import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;

/**
 * The one call in flight. It lives outside the activity, so a dark mode switch or a rotation neither loses the result
 * nor lets a second call start. Use it on the main thread only.
 */
public final class ShapesRequest {

    /** The activity showing the calls. */
    public interface Receiver {
        /** A call is in flight. [path] is the method called, for example "/shapes.Shape/Shape". */
        void showLoading(boolean hello, String path);

        void showResult(Outcome outcome);
    }

    /** Makes the blocking call with a stub that has [call] as its first interceptor, and returns the reply message. */
    public interface Rpc {
        String run(ShapesCall call) throws Exception;
    }

    interface Poster {
        void post(Runnable r);
    }

    interface Logger {
        void log(String line);
    }

    private static final class Loading {
        final boolean hello;
        String path;

        Loading(boolean hello) {
            this.hello = hello;
        }
    }

    private static ShapesRequest shared;

    /** The app's only instance, created on first use. */
    public static ShapesRequest shared() {
        if (shared == null) {
            Handler main = new Handler(Looper.getMainLooper());
            ShapesRequest.Poster post = main::post;
            ShapesRequest.Logger log = line -> Log.i("Shapes", line);
            shared = new ShapesRequest(Executors.newCachedThreadPool(new Daemons()), post, log,
                    TimeUnit.SECONDS.toMillis(Outcome.TIMEOUT_SECONDS));
        }
        return shared;
    }

    private final Executor executor;
    private final Poster post;
    private final Logger log;
    private final long timeoutMillis;

    private Loading loading;
    private Receiver receiver;
    // a result that came back while no activity was attached
    private Outcome unread;

    ShapesRequest(Executor executor, Poster post, Logger log, long timeoutMillis) {
        this.executor = executor;
        this.post = post;
        this.log = log;
        this.timeoutMillis = timeoutMillis;
    }

    /** True while a call is in flight. */
    public boolean isBusy() {
        return loading != null;
    }

    /** Shows the call in flight, or a result that came back while the activity was being recreated. */
    public void attach(Receiver r) {
        receiver = r;
        if (loading != null && loading.path != null) r.showLoading(loading.hello, loading.path);
        if (unread != null) {
            Outcome outcome = unread;
            unread = null;
            r.showResult(outcome);
        }
    }

    public void detach(Receiver r) {
        if (receiver == r) receiver = null;
    }

    /**
     * Runs [rpc] on a background thread with a 15 second deadline, unless a call is already in flight.
     * It never retries.
     */
    public void start(boolean hello, String quickstartId, Rpc rpc) {
        if (isBusy()) return;
        final Loading current = new Loading(hello);
        loading = current;
        final ShapesCall call = new ShapesCall(quickstartId, timeoutMillis, path -> post.post(() -> {
            if (loading != current) return;
            current.path = path;
            if (receiver != null) receiver.showLoading(hello, path);
        }));
        executor.execute(() -> {
            Outcome outcome;
            try {
                outcome = Outcome.fromReply(hello, rpc.run(call), call.host(), call.requestId());
            } catch (Exception e) {
                outcome = Outcome.fromFailure(e, call.host(), call.requestId());
            }
            finish(call.path(), outcome);
        });
    }

    private void finish(String path, Outcome outcome) {
        log.log(outcome.logLine(path));
        post.post(() -> {
            loading = null;
            if (receiver != null) receiver.showResult(outcome);
            else unread = outcome;
        });
    }

    // Background threads that do not keep the app process alive
    private static final class Daemons implements ThreadFactory {
        @Override
        public Thread newThread(Runnable r) {
            Thread t = new Thread(r, "shapes-call");
            t.setDaemon(true);
            return t;
        }
    }
}
