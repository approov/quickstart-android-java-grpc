package io.approov.shapes;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.net.ServerSocket;
import java.net.Socket;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import io.grpc.CallOptions;
import io.grpc.ManagedChannel;
import io.grpc.Metadata;
import io.grpc.Server;
import io.grpc.ServerCall;
import io.grpc.ServerCallHandler;
import io.grpc.ServerInterceptor;
import io.grpc.ServerInterceptors;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import io.grpc.inprocess.InProcessChannelBuilder;
import io.grpc.inprocess.InProcessServerBuilder;
import io.grpc.okhttp.OkHttpChannelBuilder;
import io.grpc.stub.StreamObserver;

public class ShapesCallTest {
    private static final String NAME = "shapes-test";

    private final AtomicReference<Metadata> received = new AtomicReference<>();
    private volatile boolean reject;
    private volatile boolean stall;
    private Server server;
    private ManagedChannel channel;

    @Before
    public void setUp() throws Exception {
        ShapeGrpc.ShapeImplBase service = new ShapeGrpc.ShapeImplBase() {
            @Override
            public void hello(HelloRequest request, StreamObserver<HelloReply> reply) {
                reply.onNext(HelloReply.newBuilder().setMessage("Hello, World!").build());
                reply.onCompleted();
            }

            @Override
            public void shape(ShapeRequest request, StreamObserver<ShapeReply> reply) {
                if (stall) return;
                if (reject) {
                    Metadata trailers = new Metadata();
                    trailers.put(ShapesCall.REQUEST_ID_KEY, "6e91b433-a320-444d-99fb-31a61410ed39");
                    reply.onError(Status.UNKNOWN.withDescription("Unauthorized").asRuntimeException(trailers));
                    return;
                }
                reply.onNext(ShapeReply.newBuilder().setMessage("Circle").build());
                reply.onCompleted();
            }
        };
        ServerInterceptor capture = new ServerInterceptor() {
            @Override
            public <ReqT, RespT> ServerCall.Listener<ReqT> interceptCall(
                    ServerCall<ReqT, RespT> call, Metadata headers, ServerCallHandler<ReqT, RespT> next) {
                received.set(headers);
                return next.startCall(call, headers);
            }
        };
        server = InProcessServerBuilder.forName(NAME).directExecutor()
                .addService(ServerInterceptors.intercept(service, capture)).build().start();
        channel = InProcessChannelBuilder.forName(NAME).directExecutor().build();
    }

    @After
    public void tearDown() {
        channel.shutdownNow();
        server.shutdownNow();
    }

    @Test
    public void addsTheQuickstartHeaderAndNotesTheMethod() {
        List<String> methods = new ArrayList<>();
        ShapesCall call = new ShapesCall("quickstart-android-java-grpc", 15000, methods::add);
        ShapeGrpc.ShapeBlockingStub stub = ShapeGrpc.newBlockingStub(channel).withInterceptors(call)
                .withInterceptors(new APIKeyClientInterceptor("Api-Key", "key"));
        assertEquals("Circle", stub.shape(ShapeRequest.newBuilder().build()).getMessage());

        Metadata headers = received.get();
        assertEquals("quickstart-android-java-grpc", headers.get(ShapesCall.QUICKSTART_KEY));
        assertEquals("key", headers.get(Metadata.Key.of("api-key", Metadata.ASCII_STRING_MARSHALLER)));
        assertEquals("/shapes.Shape/Shape", call.path());
        assertEquals("localhost", call.host());
        assertEquals(1, methods.size());
        assertEquals("/shapes.Shape/Shape", methods.get(0));
        assertNull(call.requestId());
    }

    @Test
    public void notesTheRequestIdFromTheTrailers() {
        reject = true;
        ShapesCall call = new ShapesCall("quickstart-android-java-grpc");
        try {
            ShapeGrpc.newBlockingStub(channel).withInterceptors(call).shape(ShapeRequest.newBuilder().build());
            fail("expected a rejection");
        } catch (StatusRuntimeException e) {
            Outcome o = Outcome.fromFailure(e, call.host(), call.requestId());
            assertEquals("Unauthorized", o.title);
            assertEquals("6e91b433-a320-444d-99fb-31a61410ed39", o.requestId);
        }
    }

    @Test
    public void setsTheDeadline() {
        AtomicReference<CallOptions> seen = new AtomicReference<>();
        ShapesCall call = new ShapesCall("q");
        io.grpc.Channel recorder = new io.grpc.Channel() {
            @Override
            public <ReqT, RespT> io.grpc.ClientCall<ReqT, RespT> newCall(
                    io.grpc.MethodDescriptor<ReqT, RespT> method, CallOptions options) {
                seen.set(options);
                return channel.newCall(method, options);
            }

            @Override
            public String authority() {
                return "grpc.shapes.approov.io:443";
            }
        };
        ShapeGrpc.newBlockingStub(recorder).withInterceptors(call).hello(HelloRequest.newBuilder().build());
        long left = seen.get().getDeadline().timeRemaining(TimeUnit.MILLISECONDS);
        assertTrue("deadline " + left, left > 14000 && left <= 15000);
        assertEquals("grpc.shapes.approov.io", call.host());
    }

    @Test
    public void stalledServerTimesOut() {
        stall = true;
        ShapesCall call = new ShapesCall("q", 300, null);
        long start = System.nanoTime();
        try {
            ShapeGrpc.newBlockingStub(channel).withInterceptors(call).shape(ShapeRequest.newBuilder().build());
            fail("expected a timeout");
        } catch (StatusRuntimeException e) {
            long ms = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
            assertEquals(Status.Code.DEADLINE_EXCEEDED, e.getStatus().getCode());
            assertTrue("took " + ms, ms >= 250);
            assertEquals("The request timed out after 15 seconds.", Outcome.fromFailure(e, call.host(), null).body);
        }
    }

    // A server that accepts the TCP connection and never answers, over the same OkHttp transport the app uses
    @Test
    public void silentSocketTimesOut() throws Exception {
        try (ServerSocket socket = new ServerSocket(0)) {
            Thread accept = new Thread(() -> {
                try {
                    Socket s = socket.accept();
                    Thread.sleep(5000);
                    s.close();
                } catch (Exception ignored) {
                    // test ended
                }
            });
            accept.setDaemon(true);
            accept.start();
            ManagedChannel okhttp = OkHttpChannelBuilder.forAddress("127.0.0.1", socket.getLocalPort()).usePlaintext().build();
            try {
                ShapesCall call = new ShapesCall("q", 500, null);
                ShapeGrpc.newBlockingStub(okhttp).withInterceptors(call).shape(ShapeRequest.newBuilder().build());
                fail("expected a timeout");
            } catch (StatusRuntimeException e) {
                assertEquals(Status.Code.DEADLINE_EXCEEDED, e.getStatus().getCode());
            } finally {
                okhttp.shutdownNow();
            }
        }
    }

    @Test
    public void hostOf() {
        assertEquals("grpc.shapes.approov.io", ShapesCall.hostOf("grpc.shapes.approov.io:443"));
        assertEquals("grpc.shapes.approov.io", ShapesCall.hostOf("grpc.shapes.approov.io"));
        assertEquals("::1", ShapesCall.hostOf("[::1]:443"));
        assertNull(ShapesCall.hostOf(null));
    }
}
