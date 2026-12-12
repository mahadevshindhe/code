package com.sysdesign.grpc.streaming;

/** Same shape as io.grpc.stub.StreamObserver: every gRPC call, streaming or not, is a sequence of these events. */
public interface StreamObserver<T> {

    void onNext(T value);

    void onError(Throwable t);

    void onCompleted();
}
