package com.solidariaplus.membership.smartkyconboarding.api.grpc;

import io.grpc.stub.StreamObserver;

/**
 * gRPC service for KycReviewService.
 * Stub implementation pending protoc-gen-grpc-java code generation from contracts/proto/.
 */
public class KycReviewGrpcService {

    public KycReviewGrpcService() {}

    public void listKycFiles(Object request, StreamObserver<Object> responseObserver) {
        responseObserver.onError(new UnsupportedOperationException("ListKycFiles not implemented yet"));
    }

    public void getKycFile(Object request, StreamObserver<Object> responseObserver) {
        responseObserver.onError(new UnsupportedOperationException("GetKycFile not implemented yet"));
    }

    public void getDocumentDownload(Object request, StreamObserver<Object> responseObserver) {
        responseObserver.onError(new UnsupportedOperationException("GetDocumentDownload not implemented yet"));
    }
}
