// One call to the Shapes service for Approov Shapes App Demo (using GRPC)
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

import java.util.concurrent.TimeUnit;

import io.grpc.CallOptions;
import io.grpc.Channel;
import io.grpc.ClientCall;
import io.grpc.ClientInterceptor;
import io.grpc.ForwardingClientCall;
import io.grpc.ForwardingClientCallListener;
import io.grpc.Metadata;
import io.grpc.MethodDescriptor;
import io.grpc.Status;

/**
 * The app's own part of one call to the Shapes service. Add it to the stub before the tutorial's interceptors:
 * it then runs last, next to the channel, and sees the call as it goes out.
 *
 * - Adds the x-approov-quickstart metadata, so the Shapes service can tell which quickstart sent the call.
 * - Gives the call a deadline of 15 seconds.
 * - Notes the method, the host and any x-request-id the server sends, for the result card and the log line.
 */
public class ShapesCall implements ClientInterceptor {

    /** Metadata key that names the quickstart */
    static final Metadata.Key<String> QUICKSTART_KEY =
            Metadata.Key.of("x-approov-quickstart", Metadata.ASCII_STRING_MARSHALLER);

    /** Metadata key of a request ID the server may send */
    static final Metadata.Key<String> REQUEST_ID_KEY =
            Metadata.Key.of("x-request-id", Metadata.ASCII_STRING_MARSHALLER);

    /** Told the method path when the call starts. */
    interface MethodListener {
        void onMethod(String path);
    }

    private final String quickstartId;
    private final long timeoutMillis;
    private final MethodListener methodListener;

    private volatile String path;
    private volatile String host;
    private volatile String requestId;

    /**
     * @param quickstartId the quickstart's id, for example "quickstart-android-java-grpc"
     */
    public ShapesCall(String quickstartId) {
        this(quickstartId, TimeUnit.SECONDS.toMillis(Outcome.TIMEOUT_SECONDS), null);
    }

    ShapesCall(String quickstartId, long timeoutMillis, MethodListener methodListener) {
        this.quickstartId = quickstartId;
        this.timeoutMillis = timeoutMillis;
        this.methodListener = methodListener;
    }

    /** The path of the method called, for example "/shapes.Shape/ApproovShape", or null before the call. */
    public String path() {
        return path;
    }

    /** The host called, for example "grpc.shapes.approov.io", or null before the call. */
    public String host() {
        return host;
    }

    /** The x-request-id the server sent in its headers or trailers, or null. */
    public String requestId() {
        return requestId;
    }

    @Override
    public <ReqT, RespT> ClientCall<ReqT, RespT> interceptCall(
            MethodDescriptor<ReqT, RespT> method, CallOptions callOptions, Channel next) {
        path = "/" + method.getFullMethodName();
        host = hostOf(next.authority());
        if (methodListener != null) methodListener.onMethod(path);
        CallOptions options = callOptions.withDeadlineAfter(timeoutMillis, TimeUnit.MILLISECONDS);
        if (callOptions.getDeadline() != null && callOptions.getDeadline().isBefore(options.getDeadline())) {
            options = callOptions;
        }
        return new ForwardingClientCall.SimpleForwardingClientCall<ReqT, RespT>(next.newCall(method, options)) {
            @Override
            public void start(Listener<RespT> responseListener, Metadata headers) {
                headers.put(QUICKSTART_KEY, quickstartId);
                super.start(new ForwardingClientCallListener.SimpleForwardingClientCallListener<RespT>(responseListener) {
                    @Override
                    public void onHeaders(Metadata metadata) {
                        noteRequestId(metadata);
                        super.onHeaders(metadata);
                    }

                    @Override
                    public void onClose(Status status, Metadata trailers) {
                        noteRequestId(trailers);
                        super.onClose(status, trailers);
                    }
                }, headers);
            }
        };
    }

    private void noteRequestId(Metadata metadata) {
        String id = metadata != null ? metadata.get(REQUEST_ID_KEY) : null;
        if (id != null && !id.trim().isEmpty()) requestId = id;
    }

    // "grpc.shapes.approov.io:443" to "grpc.shapes.approov.io"
    static String hostOf(String authority) {
        if (authority == null || authority.isEmpty()) return null;
        if (authority.startsWith("[")) {
            int end = authority.indexOf(']');
            return end > 0 ? authority.substring(1, end) : authority;
        }
        int colon = authority.lastIndexOf(':');
        return colon > 0 && authority.indexOf(':') == colon ? authority.substring(0, colon) : authority;
    }
}
