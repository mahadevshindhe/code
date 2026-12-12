package com.sysdesign.grpc.streaming;

import java.util.ArrayList;
import java.util.List;

/** Records everything it receives; the client side in the demo and tests. */
public final class CollectingObserver<T> implements StreamObserver<T> {

    private final List<T> values = new ArrayList<>();
    private Throwable error;
    private boolean completed;

    @Override
    public void onNext(T value) {
        values.add(value);
    }

    @Override
    public void onError(Throwable t) {
        error = t;
    }

    @Override
    public void onCompleted() {
        completed = true;
    }

    public List<T> values() {
        return values;
    }

    public Throwable error() {
        return error;
    }

    public boolean completed() {
        return completed;
    }
}
