// Result of one call for Approov Shapes App Demo (using GRPC)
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

import java.io.Serializable;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import javax.net.ssl.SSLPeerUnverifiedException;

import io.grpc.Status;

/**
 * What the app shows after one call: the stage graphic and the result card.
 *
 * A gRPC call has no HTTP status and no JSON body. The pill shows the gRPC status code instead, for example OK or
 * UNKNOWN, and the card title shows the status description the server sent.
 */
public final class Outcome implements Serializable {

    /** The colour of the status pill: success, a rejection or server error, or no response. */
    public enum Tone { OK, ERROR, NETWORK }

    /** The graphic on the stage. */
    public enum Graphic { IDLE, HELLO, CIRCLE, SQUARE, TRIANGLE, RECTANGLE, REJECTED, OFFLINE }

    /** Each call gives up after this many seconds. */
    public static final long TIMEOUT_SECONDS = 15;

    /** The host the app calls, used in the copy when a call failed before it named its host. */
    static final String DEFAULT_HOST = "grpc.shapes.approov.io";

    static final String HINT_REJECTED = "Check the API key. ApproovShape also needs a valid Approov token, so check the Approov steps in this quickstart's README.";
    static final String HINT_SERVER = "Try again. If it keeps failing, send the request ID to Approov support.";
    static final String HINT_APPROOV_NETWORK = "Check that the device is online, then try again.";
    static final String HINT_PINNING = "A proxy such as Charles or mitmproxy is intercepting the traffic, or the API's certificate changed. Turn the proxy off and try again.";
    static final String HINT_SETUP = "Check the Approov setup steps in this quickstart's README: the config string, and that the SDK starts before the first request.";

    public final Graphic graphic;
    public final String pill;
    public final Tone tone;
    public final String title;
    public final String code;
    public final String body;
    public final String hint;
    public final String requestId;
    /** The gRPC status, or "no-response" or "not-sent", for the log line. */
    public final String logStatus;
    /** True for a reply to a shape call. */
    public final boolean isShape;

    Outcome(Graphic graphic, String pill, Tone tone, String title, String code, String body, String hint,
            String requestId, String logStatus, boolean isShape) {
        this.graphic = graphic;
        this.pill = pill;
        this.tone = tone;
        this.title = title;
        this.code = code;
        this.body = body;
        this.hint = hint;
        this.requestId = requestId;
        this.logStatus = logStatus;
        this.isShape = isShape;
    }

    /**
     * The log line developers paste into support tickets, for example
     * "Shapes gRPC /shapes.Shape/ApproovShape UNKNOWN - -".
     */
    public String logLine(String path) {
        return "Shapes gRPC " + orDash(path) + " " + logStatus + " " + orDash(code) + " " + orDash(requestId);
    }

    /**
     * Turns a reply from the Shapes service into an outcome. A Hello reply means the app reached [host]. A Shape
     * reply names the shape, for example "Circle".
     */
    public static Outcome fromReply(boolean hello, String message, String host, String requestId) {
        String ok = Status.Code.OK.name();
        if (hello) {
            return new Outcome(Graphic.HELLO, ok, Tone.OK, "Connected", null,
                    "The app reached " + hostOrDefault(host) + ".", null, requestId, ok, false);
        }
        String shape = nonEmpty(message);
        Graphic graphic = shapeGraphic(shape);
        if (graphic != null) {
            return new Outcome(graphic, ok, Tone.OK, shape, null, null, null, requestId, ok, true);
        }
        return new Outcome(Graphic.IDLE, ok, Tone.OK, shape != null ? shape : "Unknown shape", null,
                shape != null ? "Unknown shape" : null, null, requestId, ok, true);
    }

    /**
     * Turns a call that failed into an outcome. Approov errors are matched by class name, so this file builds before
     * the Approov service layer is added to the app.
     *
     * @param host the host the call went to, or null
     * @param requestId the x-request-id the server sent, or null
     */
    public static Outcome fromFailure(Throwable e, String host, String requestId) {
        List<Throwable> causes = causes(e);
        for (Throwable t : causes) {
            if (t instanceof SSLPeerUnverifiedException) {
                return notSent(Graphic.REJECTED, Tone.ERROR, "The connection failed Approov's pinning check",
                        message(t), HINT_PINNING);
            }
        }

        // the most specific Approov exception in the chain
        Throwable approov = null;
        int approovKind = Integer.MAX_VALUE;
        for (Throwable t : causes) {
            int kind = approovKind(t);
            if (kind < approovKind) {
                approovKind = kind;
                approov = t;
            }
        }
        if (approov != null) {
            switch (approovKind) {
                case APPROOV_REJECTION: {
                    String arc = call(approov, "getARC");
                    String reasons = call(approov, "getRejectionReasons");
                    StringBuilder hint = new StringBuilder("ARC: ").append(arc != null ? arc : "-").append(". ");
                    if (reasons != null) hint.append("Rejection reasons: ").append(reasons).append(". ");
                    hint.append("Send the ARC to Approov support to find out why.");
                    return notSent(Graphic.REJECTED, Tone.ERROR, "The device failed Approov's checks",
                            message(approov), hint.toString());
                }
                case APPROOV_NETWORK:
                    return notSent(Graphic.OFFLINE, Tone.NETWORK, "Approov couldn't reach its service",
                            message(approov), HINT_APPROOV_NETWORK);
                default:
                    return notSent(Graphic.REJECTED, Tone.ERROR, "Approov isn't set up correctly",
                            message(approov), HINT_SETUP);
            }
        }

        Status status = Status.fromThrowable(e);
        Status.Code code = status.getCode();
        String description = nonEmpty(status.getDescription());
        switch (code) {
            case DEADLINE_EXCEEDED:
                return noResponse(code, "The request timed out after " + TIMEOUT_SECONDS + " seconds.", host);
            case UNAVAILABLE:
            case CANCELLED:
                return noResponse(code, description != null ? description : message(status.getCause() != null ? status.getCause() : e), host);
            case UNKNOWN:
                // a call that failed in the app, not on the server, has a cause and no description from the server
                if (description == null && status.getCause() != null) {
                    return noResponse(code, message(status.getCause()), host);
                }
                break;
            case INTERNAL:
            case DATA_LOSS:
                return new Outcome(Graphic.REJECTED, code.name(), Tone.ERROR, "The server failed", null,
                        description, HINT_SERVER, requestId, code.name(), false);
            default:
                break;
        }
        String title = description != null
                ? description.substring(0, 1).toUpperCase(Locale.ROOT) + description.substring(1)
                : "Request rejected";
        return new Outcome(Graphic.REJECTED, code.name(), Tone.ERROR, title, null, null, HINT_REJECTED,
                requestId, code.name(), false);
    }

    private static Outcome noResponse(Status.Code code, String body, String host) {
        String hint = "Check that the device is online and the host is " + hostOrDefault(host)
                + ". A proxy can also cause this.";
        return new Outcome(Graphic.OFFLINE, "No response", Tone.NETWORK, "Couldn't reach the server", code.name(),
                body, hint, null, "no-response", false);
    }

    private static Outcome notSent(Graphic graphic, Tone tone, String title, String body, String hint) {
        return new Outcome(graphic, "Not sent", tone, title, null, body, hint, null, "not-sent", false);
    }

    private static Graphic shapeGraphic(String shape) {
        if (shape == null) return null;
        switch (shape.toLowerCase(Locale.ROOT)) {
            case "circle": return Graphic.CIRCLE;
            case "square": return Graphic.SQUARE;
            case "triangle": return Graphic.TRIANGLE;
            case "rectangle": return Graphic.RECTANGLE;
            default: return null;
        }
    }

    // The Approov service layer exceptions, most specific first
    private static final int APPROOV_REJECTION = 0;
    private static final int APPROOV_NETWORK = 1;
    private static final int APPROOV_OTHER = 2;

    private static int approovKind(Throwable t) {
        for (Class<?> c = t.getClass(); c != null; c = c.getSuperclass()) {
            switch (c.getName()) {
                case "io.approov.service.grpc.ApproovRejectionException": return APPROOV_REJECTION;
                case "io.approov.service.grpc.ApproovNetworkException": return APPROOV_NETWORK;
                case "io.approov.service.grpc.ApproovException": return APPROOV_OTHER;
                default: break;
            }
        }
        return Integer.MAX_VALUE;
    }

    private static List<Throwable> causes(Throwable e) {
        List<Throwable> list = new ArrayList<>();
        for (Throwable t = e; t != null && list.size() < 8; t = t.getCause()) list.add(t);
        return list;
    }

    private static String call(Throwable t, String getter) {
        try {
            Method m = t.getClass().getMethod(getter);
            Object value = m.invoke(t);
            return value instanceof String ? nonEmpty((String) value) : null;
        } catch (ReflectiveOperationException e) {
            return null;
        }
    }

    private static String message(Throwable t) {
        String m = nonEmpty(t.getMessage());
        return m != null ? m : t.getClass().getSimpleName();
    }

    private static String hostOrDefault(String host) {
        return host != null ? host : DEFAULT_HOST;
    }

    private static String nonEmpty(String s) {
        return s == null || s.trim().isEmpty() ? null : s;
    }

    private static String orDash(String s) {
        return s != null ? s : "-";
    }
}
