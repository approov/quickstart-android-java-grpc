package io.approov.shapes;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.net.ConnectException;

import javax.net.ssl.SSLPeerUnverifiedException;

import io.approov.service.grpc.ApproovException;
import io.approov.service.grpc.ApproovNetworkException;
import io.approov.service.grpc.ApproovRejectionException;
import io.grpc.Status;

public class OutcomeTest {
    private static final String HOST = "grpc.shapes.approov.io";

    @Test
    public void hello() {
        Outcome o = Outcome.fromReply(true, "Hello, World!", HOST, null);
        assertEquals(Outcome.Graphic.HELLO, o.graphic);
        assertEquals("OK", o.pill);
        assertEquals(Outcome.Tone.OK, o.tone);
        assertEquals("Connected", o.title);
        assertEquals("The app reached grpc.shapes.approov.io.", o.body);
        assertNull(o.hint);
        assertFalse(o.isShape);
        assertEquals("Shapes gRPC /shapes.Shape/Hello OK - -", o.logLine("/shapes.Shape/Hello"));
    }

    @Test
    public void shape() {
        Outcome o = Outcome.fromReply(false, "Circle", HOST, null);
        assertEquals(Outcome.Graphic.CIRCLE, o.graphic);
        assertEquals("OK", o.pill);
        assertEquals("Circle", o.title);
        assertNull(o.body);
        assertTrue(o.isShape);
        assertEquals(Outcome.Graphic.SQUARE, Outcome.fromReply(false, "Square", HOST, null).graphic);
        assertEquals(Outcome.Graphic.TRIANGLE, Outcome.fromReply(false, "triangle", HOST, null).graphic);
        assertEquals(Outcome.Graphic.RECTANGLE, Outcome.fromReply(false, "Rectangle", HOST, null).graphic);
    }

    @Test
    public void unknownShape() {
        Outcome o = Outcome.fromReply(false, "Hexagon", HOST, "id-1");
        assertEquals(Outcome.Graphic.IDLE, o.graphic);
        assertEquals("Hexagon", o.title);
        assertEquals("Unknown shape", o.body);
        assertEquals("id-1", o.requestId);

        Outcome empty = Outcome.fromReply(false, "", HOST, null);
        assertEquals("Unknown shape", empty.title);
        assertNull(empty.body);
    }

    @Test
    public void rejectedByTheServer() {
        // the Shapes service answers a wrong API key or a missing Approov token with UNKNOWN "Unauthorized"
        Outcome o = Outcome.fromFailure(Status.UNKNOWN.withDescription("Unauthorized").asRuntimeException(), HOST, null);
        assertEquals(Outcome.Graphic.REJECTED, o.graphic);
        assertEquals("UNKNOWN", o.pill);
        assertEquals(Outcome.Tone.ERROR, o.tone);
        assertEquals("Unauthorized", o.title);
        assertEquals(Outcome.HINT_REJECTED, o.hint);
        assertEquals("Shapes gRPC /shapes.Shape/ApproovShape UNKNOWN - -", o.logLine("/shapes.Shape/ApproovShape"));
    }

    @Test
    public void rejectedWithLowerCaseDescriptionAndRequestId() {
        Outcome o = Outcome.fromFailure(
                Status.UNAUTHENTICATED.withDescription("missing approov token").asRuntimeException(), HOST, "6e91b433-a320");
        assertEquals("UNAUTHENTICATED", o.pill);
        assertEquals("Missing approov token", o.title);
        assertEquals("6e91b433-a320", o.requestId);
        assertEquals("Shapes gRPC /shapes.Shape/Shape UNAUTHENTICATED - 6e91b433-a320", o.logLine("/shapes.Shape/Shape"));
    }

    @Test
    public void rejectedWithoutDescription() {
        Outcome o = Outcome.fromFailure(Status.PERMISSION_DENIED.asRuntimeException(), HOST, null);
        assertEquals("Request rejected", o.title);
        assertEquals("PERMISSION_DENIED", o.pill);
    }

    @Test
    public void serverError() {
        Outcome o = Outcome.fromFailure(Status.INTERNAL.withDescription("boom").asRuntimeException(), HOST, null);
        assertEquals("The server failed", o.title);
        assertEquals("INTERNAL", o.pill);
        assertEquals(Outcome.HINT_SERVER, o.hint);
        assertEquals(Outcome.Tone.ERROR, o.tone);
    }

    @Test
    public void noResponse() {
        Outcome o = Outcome.fromFailure(Status.UNAVAILABLE.withDescription("Unable to resolve host")
                .withCause(new ConnectException("refused")).asRuntimeException(), HOST, null);
        assertEquals(Outcome.Graphic.OFFLINE, o.graphic);
        assertEquals("No response", o.pill);
        assertEquals(Outcome.Tone.NETWORK, o.tone);
        assertEquals("Couldn't reach the server", o.title);
        assertEquals("UNAVAILABLE", o.code);
        assertEquals("Unable to resolve host", o.body);
        assertEquals("Check that the device is online and the host is grpc.shapes.approov.io. A proxy can also cause this.", o.hint);
        assertNull(o.requestId);
        assertEquals("Shapes gRPC /shapes.Shape/Shape no-response UNAVAILABLE -", o.logLine("/shapes.Shape/Shape"));
    }

    @Test
    public void timeout() {
        Outcome o = Outcome.fromFailure(Status.DEADLINE_EXCEEDED.withDescription("deadline exceeded after 14.9s").asRuntimeException(), HOST, null);
        assertEquals("No response", o.pill);
        assertEquals("The request timed out after 15 seconds.", o.body);
        assertEquals("DEADLINE_EXCEEDED", o.code);
    }

    @Test
    public void pinning() {
        Outcome o = Outcome.fromFailure(Status.UNAVAILABLE.withCause(
                new SSLPeerUnverifiedException("Cannot verify hostname: grpc.shapes.approov.io")).asRuntimeException(), HOST, null);
        assertEquals("Not sent", o.pill);
        assertEquals(Outcome.Graphic.REJECTED, o.graphic);
        assertEquals("The connection failed Approov's pinning check", o.title);
        assertEquals("Cannot verify hostname: grpc.shapes.approov.io", o.body);
        assertEquals(Outcome.HINT_PINNING, o.hint);
        assertEquals("Shapes gRPC /shapes.Shape/ApproovShape not-sent - -", o.logLine("/shapes.Shape/ApproovShape"));
    }

    @Test
    public void approovRejection() {
        // the service layer's interceptor fails the call with the exception as the cause
        Outcome o = Outcome.fromFailure(Status.fromThrowable(
                new ApproovRejectionException("Approov token fetch rejected", "ABCDEFGH", "debugger, root")).asRuntimeException(), HOST, null);
        assertEquals("Not sent", o.pill);
        assertEquals("The device failed Approov's checks", o.title);
        assertEquals("Approov token fetch rejected", o.body);
        assertEquals("ARC: ABCDEFGH. Rejection reasons: debugger, root. Send the ARC to Approov support to find out why.", o.hint);
        assertEquals("not-sent", o.logStatus);

        Outcome noReasons = Outcome.fromFailure(new ApproovRejectionException("rejected", "ABCDEFGH", ""), HOST, null);
        assertEquals("ARC: ABCDEFGH. Send the ARC to Approov support to find out why.", noReasons.hint);
    }

    @Test
    public void approovNetwork() {
        Outcome o = Outcome.fromFailure(Status.UNAVAILABLE.withDescription("no network").withCause(
                new ApproovNetworkException("no network")).asRuntimeException(), HOST, null);
        assertEquals("Not sent", o.pill);
        assertEquals(Outcome.Tone.NETWORK, o.tone);
        assertEquals(Outcome.Graphic.OFFLINE, o.graphic);
        assertEquals("Approov couldn't reach its service", o.title);
        assertEquals(Outcome.HINT_APPROOV_NETWORK, o.hint);
    }

    @Test
    public void approovOther() {
        Outcome o = Outcome.fromFailure(Status.fromThrowable(new ApproovException("Approov not initialized")).asRuntimeException(), HOST, null);
        assertEquals("Not sent", o.pill);
        assertEquals("Approov isn't set up correctly", o.title);
        assertEquals("Approov not initialized", o.body);
        assertEquals(Outcome.HINT_SETUP, o.hint);
    }

    @Test
    public void failureInTheApp() {
        Outcome o = Outcome.fromFailure(new IllegalStateException("broken"), null, null);
        assertEquals("No response", o.pill);
        assertEquals("broken", o.body);
        assertEquals("Check that the device is online and the host is grpc.shapes.approov.io. A proxy can also cause this.", o.hint);
    }
}
