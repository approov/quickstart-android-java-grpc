package io.approov.shapes;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

import io.grpc.Status;

public class ShapesRequestTest {
    // the main thread and the background thread, run by hand
    private final ArrayDeque<Runnable> main = new ArrayDeque<>();
    private final ArrayDeque<Runnable> background = new ArrayDeque<>();
    private final List<String> log = new ArrayList<>();
    private final ShapesRequest requests = new ShapesRequest(background::add, main::add, log::add, 15000);

    private static final class Screen implements ShapesRequest.Receiver {
        final List<String> shown = new ArrayList<>();

        @Override
        public void showLoading(boolean hello, String path) {
            shown.add("loading " + path);
        }

        @Override
        public void showResult(Outcome outcome) {
            shown.add("result " + outcome.title);
        }
    }

    private void runMain() {
        while (!main.isEmpty()) main.poll().run();
    }

    // An rpc that goes through the call's interceptor, as a stub would, and returns a shape
    private static ShapesRequest.Rpc shape(String name) {
        return call -> {
            call.interceptCall(ShapeGrpc.getShapeMethod(), io.grpc.CallOptions.DEFAULT, new io.grpc.Channel() {
                @Override
                public <ReqT, RespT> io.grpc.ClientCall<ReqT, RespT> newCall(
                        io.grpc.MethodDescriptor<ReqT, RespT> method, io.grpc.CallOptions options) {
                    return null;
                }

                @Override
                public String authority() {
                    return "grpc.shapes.approov.io:443";
                }
            });
            return name;
        };
    }

    @Test
    public void oneCallAtATime() {
        Screen screen = new Screen();
        requests.attach(screen);
        requests.start(false, "q", shape("Circle"));
        requests.start(false, "q", shape("Square"));
        requests.start(true, "q", shape("Hello"));
        assertTrue(requests.isBusy());
        assertEquals(1, background.size());

        background.poll().run();
        runMain();
        assertFalse(requests.isBusy());
        assertEquals("[loading /shapes.Shape/Shape, result Circle]", screen.shown.toString());
        assertEquals("[Shapes gRPC /shapes.Shape/Shape OK - -]", log.toString());

        // after the result, a new call can start
        requests.start(false, "q", shape("Square"));
        assertEquals(1, background.size());
    }

    @Test
    public void resultReachesTheNewActivity() {
        Screen first = new Screen();
        requests.attach(first);
        requests.start(false, "q", shape("Circle"));
        background.poll().run();

        // the activity is recreated before the result reaches the main thread
        requests.detach(first);
        Screen second = new Screen();
        requests.attach(second);
        runMain();
        // the method was named after the first activity left, so the new one shows the loading state first
        assertEquals("[loading /shapes.Shape/Shape, result Circle]", second.shown.toString());
        assertEquals("[]", first.shown.toString());
    }

    @Test
    public void newActivityShowsTheCallInFlight() {
        Screen first = new Screen();
        requests.attach(first);
        requests.start(false, "q", shape("Circle"));
        // the call names its method on the background thread
        Runnable call = background.poll();
        call.run();
        requests.detach(first);
        runMain();

        Screen second = new Screen();
        // not attached yet: the result waits
        assertEquals("[]", second.shown.toString());
        requests.attach(second);
        assertEquals("[result Circle]", second.shown.toString());
        assertFalse(requests.isBusy());
    }

    @Test
    public void loadingStateSurvivesRecreation() {
        Screen first = new Screen();
        requests.attach(first);
        requests.start(false, "q", call -> {
            call.interceptCall(ShapeGrpc.getApproovShapeMethod(), io.grpc.CallOptions.DEFAULT, new io.grpc.Channel() {
                @Override
                public <ReqT, RespT> io.grpc.ClientCall<ReqT, RespT> newCall(
                        io.grpc.MethodDescriptor<ReqT, RespT> method, io.grpc.CallOptions options) {
                    return null;
                }

                @Override
                public String authority() {
                    return "grpc.shapes.approov.io:443";
                }
            });
            // the method is known on the main thread before the reply comes back
            runMain();
            throw Status.UNKNOWN.withDescription("Unauthorized").asRuntimeException();
        });
        Runnable call = background.poll();
        call.run();

        requests.detach(first);
        Screen second = new Screen();
        requests.attach(second);
        assertEquals("[loading /shapes.Shape/ApproovShape]", second.shown.toString());
        runMain();
        assertEquals("[loading /shapes.Shape/ApproovShape, result Unauthorized]", second.shown.toString());
        assertEquals("[Shapes gRPC /shapes.Shape/ApproovShape UNKNOWN - -]", log.toString());
    }
}
