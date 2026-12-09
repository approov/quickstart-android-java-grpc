package io.approov.service.grpc;

/** Stand-in with the name of the service layer class, so the tests run without the service layer. */
public class ApproovNetworkException extends ApproovException {
    public ApproovNetworkException(String message) {
        super(message);
    }
}
