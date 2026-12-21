package app.shuttle;

import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.util.List;
import java.util.concurrent.Flow;

final class ExternalBody implements HttpResponse.BodySubscriber<byte[]> {
    private final HttpResponse.BodySubscriber<byte[]> delegate = HttpResponse.BodySubscribers.ofByteArray();
    private Flow.Subscription subscription;
    private int bytes;
    private boolean done;

    public java.util.concurrent.CompletionStage<byte[]> getBody() { return delegate.getBody(); }
    public void onSubscribe(Flow.Subscription subscription) {
        this.subscription = subscription;
        delegate.onSubscribe(subscription);
    }
    public void onNext(List<ByteBuffer> buffers) {
        if (done) return;
        for (var buffer : buffers) {
            if (buffer.remaining() > 32768 - bytes) {
                done = true;
                subscription.cancel();
                delegate.onError(new IllegalStateException("Response exceeds limit"));
                return;
            }
            bytes += buffer.remaining();
        }
        delegate.onNext(buffers);
    }
    public void onError(Throwable error) { if (!done) { done = true; delegate.onError(error); } }
    public void onComplete() { if (!done) { done = true; delegate.onComplete(); } }
}
