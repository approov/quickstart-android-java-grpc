package io.approov.shapes;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.util.concurrent.atomic.AtomicReference;

import io.grpc.CallOptions;
import io.grpc.Channel;
import io.grpc.ClientCall;
import io.grpc.ClientInterceptor;
import io.grpc.ForwardingClientCall;
import io.grpc.ManagedChannel;
import io.grpc.Metadata;
import io.grpc.MethodDescriptor;
import io.grpc.Server;
import io.grpc.inprocess.InProcessChannelBuilder;
import io.grpc.inprocess.InProcessServerBuilder;
import io.grpc.stub.StreamObserver;

/**
 * The Approov interceptor substitutes the Api-Key value in its start method, so it must see the header there.
 * In stub.withInterceptors(a, b) the last interceptor starts first, so the Approov interceptor goes first in the
 * list and the API key interceptor second, as MainActivity's tutorial line has them.
 */
public class InterceptorOrderTest {
    private static final Metadata.Key<String> API_KEY = Metadata.Key.of("Api-Key", Metadata.ASCII_STRING_MARSHALLER);

    private Server server;
    private ManagedChannel channel;

    // Stands in for ApproovClientInterceptor: notes the Api-Key value it sees when the call starts
    private static final class SeesApiKey implements ClientInterceptor {
        final AtomicReference<String> seen = new AtomicReference<>();

        @Override
        public <ReqT, RespT> ClientCall<ReqT, RespT> interceptCall(
                MethodDescriptor<ReqT, RespT> method, CallOptions options, Channel next) {
            return new ForwardingClientCall.SimpleForwardingClientCall<ReqT, RespT>(next.newCall(method, options)) {
                @Override
                public void start(Listener<RespT> listener, Metadata headers) {
                    seen.set(headers.get(API_KEY));
                    super.start(listener, headers);
                }
            };
        }
    }

    @Before
    public void setUp() throws Exception {
        server = InProcessServerBuilder.forName("order").directExecutor().addService(new ShapeGrpc.ShapeImplBase() {
            @Override
            public void shape(ShapeRequest request, StreamObserver<ShapeReply> reply) {
                reply.onNext(ShapeReply.newBuilder().setMessage("Circle").build());
                reply.onCompleted();
            }
        }).build().start();
        channel = InProcessChannelBuilder.forName("order").directExecutor().build();
    }

    @After
    public void tearDown() {
        channel.shutdownNow();
        server.shutdownNow();
    }

    @Test
    public void approovInterceptorFirstSeesTheApiKey() {
        SeesApiKey approov = new SeesApiKey();
        ShapeGrpc.newBlockingStub(channel).withInterceptors(new ShapesCall("q"))
                .withInterceptors(approov, new APIKeyClientInterceptor("Api-Key", "placeholder"))
                .shape(ShapeRequest.newBuilder().build());
        assertEquals("placeholder", approov.seen.get());
    }

    @Test
    public void approovInterceptorLastMissesTheApiKey() {
        SeesApiKey approov = new SeesApiKey();
        ShapeGrpc.newBlockingStub(channel).withInterceptors(new ShapesCall("q"))
                .withInterceptors(new APIKeyClientInterceptor("Api-Key", "placeholder"), approov)
                .shape(ShapeRequest.newBuilder().build());
        assertNull(approov.seen.get());
    }
}
