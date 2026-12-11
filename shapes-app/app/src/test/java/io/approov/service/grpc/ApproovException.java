package io.approov.service.grpc;

import java.io.IOException;

/** Stand-in with the name of the service layer class, so the tests run without the service layer. */
public class ApproovException extends IOException {
    public ApproovException(String message) {
        super(message);
    }
}
