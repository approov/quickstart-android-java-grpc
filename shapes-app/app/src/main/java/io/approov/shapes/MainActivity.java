//
// MIT License
//
// Copyright (c) 2016-present, Critical Blue Ltd.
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

import android.app.Activity;
import android.content.pm.ActivityInfo;
import android.os.Bundle;

// *** STEP 6: UNCOMMENT THE TWO LINES BELOW TO SEND CALLS THROUGH APPROOV ***
// import io.approov.service.grpc.ApproovChannelBuilder;
// import io.approov.service.grpc.ApproovClientInterceptor;
// *** STEP 8: UNCOMMENT THE LINE BELOW TO PROTECT THE API KEY ***
// import io.approov.service.grpc.ApproovService;
import io.grpc.ManagedChannel;
import io.grpc.ManagedChannelBuilder;

public class MainActivity extends Activity implements ShapesRequest.Receiver {
    // Tells the Shapes service which quickstart sent the call
    static final String QUICKSTART_ID = "quickstart-android-java-grpc";

    // API key for grpc.shapes.approov.io:443
    private String apiKeyHeaderName = "Api-Key";
    // STEP 8: replace the API key with shapes_api_key_placeholder
    private String apiSecretKey = "yXClypapWNHIifHUWmBIyPFAm";

    // the channel to the Shapes service, opened once for the app
    private static ManagedChannel channel;

    // the one call in flight, kept outside the activity; while it runs, taps on both buttons are ignored
    private final ShapesRequest requests = ShapesRequest.shared();

    // the last result, shown again after a rotation or a switch to dark mode
    private Outcome lastOutcome;

    private ShapesScreen screen;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        // phones are portrait only; tablets turn freely
        if (getResources().getConfiguration().smallestScreenWidthDp < 600) {
            setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
        }
        setContentView(R.layout.activity_main);
        screen = new ShapesScreen(this, this::sayHello, this::getShape);

        if (channel == null) channel = openChannel();

        if (savedInstanceState != null) lastOutcome = (Outcome) savedInstanceState.getSerializable(STATE_OUTCOME);
        if (lastOutcome != null) screen.showOutcome(lastOutcome, false);
        requests.attach(this);
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putSerializable(STATE_OUTCOME, lastOutcome);
    }

    @Override
    protected void onDestroy() {
        requests.detach(this);
        super.onDestroy();
    }

    // open GRPC managed channel
    private ManagedChannel openChannel() {
        String host = "grpc.shapes.approov.io";
        int port = 443;
        // *** STEP 6: COMMENT OUT THE LINE BELOW ***
        ManagedChannel channel = ManagedChannelBuilder.forAddress(host, port).build();
        // *** STEP 6: UNCOMMENT THE LINE BELOW TO SEND CALLS THROUGH APPROOV ***
        // ManagedChannel channel = ApproovChannelBuilder.forAddress(host, port).build();
        // *** STEP 8: UNCOMMENT THE LINE BELOW TO PROTECT THE API KEY ***
        // ApproovService.addSubstitutionHeader(apiKeyHeaderName, null);
        return channel;
    }

    // handle the hello connection check
    private void sayHello() {
        requests.start(true, QUICKSTART_ID, call -> {
            // calling stub: call adds the quickstart header and the 15 second deadline
            ShapeGrpc.ShapeBlockingStub stub = ShapeGrpc.newBlockingStub(channel).withInterceptors(call);
            stub = stub.withInterceptors(new APIKeyClientInterceptor(apiKeyHeaderName, apiSecretKey));
            // make hello call
            HelloReply response = stub.hello(HelloRequest.newBuilder().build());
            return response.getMessage();
        });
    }

    // handle getting shapes
    private void getShape() {
        requests.start(false, QUICKSTART_ID, call -> {
            // Get calling stub: call adds the quickstart header and the 15 second deadline
            ShapeGrpc.ShapeBlockingStub stub = ShapeGrpc.newBlockingStub(channel).withInterceptors(call);
            APIKeyClientInterceptor apiKeyAddingClientInterceptor =
                    new APIKeyClientInterceptor(apiKeyHeaderName, apiSecretKey);
            // *** STEP 6: COMMENT OUT THE LINE BELOW ***
            stub = stub.withInterceptors(apiKeyAddingClientInterceptor);
            // *** STEP 6: UNCOMMENT THE TWO LINES BELOW TO SEND CALLS THROUGH APPROOV ***
            // stub = stub.withInterceptors(new ApproovClientInterceptor(channel),
            //        apiKeyAddingClientInterceptor);

            // Make fetch shape call
            // *** STEP 7: COMMENT OUT THE LINE BELOW. STEP 8: UNCOMMENT IT AGAIN ***
            ShapeReply response = stub.shape(ShapeRequest.newBuilder().build());
            // *** STEP 7: UNCOMMENT THE LINE BELOW TO CHECK THE APPROOV TOKEN. STEP 8: COMMENT IT OUT AGAIN ***
            // ShapeReply response = stub.approovShape(ApproovShapeRequest.newBuilder().build());

            return response.getMessage();
        });
    }

    @Override
    public void showLoading(boolean hello, String path) {
        screen.showLoading(hello, path);
    }

    @Override
    public void showResult(Outcome outcome) {
        lastOutcome = outcome;
        screen.showOutcome(outcome, true);
    }

    private static final String STATE_OUTCOME = "outcome";
}
