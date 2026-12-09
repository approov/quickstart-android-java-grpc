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
import android.os.Bundle;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;

// *** UNCOMMENT THE THREE LINES BELOW FOR APPROOV ***
// import io.approov.service.grpc.ApproovChannelBuilder;
// import io.approov.service.grpc.ApproovClientInterceptor;
// import io.approov.service.grpc.ApproovService;
import io.grpc.ManagedChannel;
import io.grpc.ManagedChannelBuilder;

public class MainActivity extends Activity implements ShapesRequest.Receiver {
    // Tells the Shapes service which quickstart sent the call
    static final String QUICKSTART_ID = "quickstart-android-java-grpc";

    // API key for grpc.shapes.approov.io:443
    private String apiKeyHeaderName = "Api-Key";
    private String apiSecretKey = "yXClypapWNHIifHUWmBIyPFAm";
    // *** UNCOMMENT THE LINE BELOW FOR APPROOV SECRETS PROTECTION (and comment the line above) ***
    // private String apiSecretKey = "shapes_api_key_placeholder";

    // the channel to the Shapes service, opened once for the app
    private static ManagedChannel channel;

    // the one call in flight, kept outside the activity; while it runs, taps on both buttons are ignored
    private final ShapesRequest requests = ShapesRequest.shared();

    // the last result, shown again after a rotation or a switch to dark mode
    private Outcome lastOutcome;

    private View statusView;
    private ImageView statusImageView;
    private TextView statusTextView;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        statusView = findViewById(R.id.viewStatus);
        statusImageView = findViewById(R.id.imgStatus);
        statusTextView = findViewById(R.id.txtStatus);
        findViewById(R.id.btnConnectionCheck).setOnClickListener(view -> sayHello());
        findViewById(R.id.btnShapesCheck).setOnClickListener(view -> getShape());

        if (channel == null) channel = openChannel();

        if (savedInstanceState != null) lastOutcome = (Outcome) savedInstanceState.getSerializable(STATE_OUTCOME);
        if (lastOutcome != null) show(lastOutcome);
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
        ManagedChannel channel = ManagedChannelBuilder.forAddress(host, port).build();
        // *** UNCOMMENT THE LINE BELOW FOR APPROOV (and comment the line above) ***
        // ManagedChannel channel = ApproovChannelBuilder.forAddress(host, port).build();
        // *** UNCOMMENT THE LINE BELOW FOR APPROOV SECRETS PROTECTION
        // ApproovService.addSubstitutionHeader("apiKeyHeaderName", null);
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
            stub = stub.withInterceptors(apiKeyAddingClientInterceptor);
            // *** UNCOMMENT THE TWO LINES BELOW FOR APPROOV (and comment the line above) ***
            // stub = stub.withInterceptors(apiKeyAddingClientInterceptor,
            //        new ApproovClientInterceptor(channel));

            // Make fetch shape call
            ShapeReply response = stub.shape(ShapeRequest.newBuilder().build());
            // *** UNCOMMENT THIS LINE FOR APPROOV WITH API PROTECTION (and comment the line above) ***
            // ShapeReply response = stub.approovShape(ApproovShapeRequest.newBuilder().build());

            return response.getMessage();
        });
    }

    @Override
    public void showLoading(boolean hello, String path) {
        statusView.setVisibility(View.INVISIBLE);
    }

    @Override
    public void showResult(Outcome outcome) {
        lastOutcome = outcome;
        show(outcome);
    }

    private void show(Outcome outcome) {
        int image;
        switch (outcome.graphic) {
            case HELLO: image = R.drawable.hello; break;
            case CIRCLE: image = R.drawable.circle; break;
            case SQUARE: image = R.drawable.square; break;
            case TRIANGLE: image = R.drawable.triangle; break;
            case RECTANGLE: image = R.drawable.rectangle; break;
            default: image = R.drawable.confused; break;
        }
        StringBuilder text = new StringBuilder(outcome.pill).append(": ").append(outcome.title);
        if (outcome.body != null) text.append("\n").append(outcome.body);
        if (outcome.hint != null) text.append("\n").append(outcome.hint);
        statusImageView.setImageResource(image);
        statusTextView.setText(text);
        statusView.setVisibility(View.VISIBLE);
    }

    private static final String STATE_OUTCOME = "outcome";
}
