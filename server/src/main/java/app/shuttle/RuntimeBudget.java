package app.shuttle;

import java.time.Clock;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.Semaphore;
import java.util.function.Supplier;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

@Component
class RuntimeBudget {
    private record Window(long expires, int count) {}
    private final Map<String, Window> addresses = new HashMap<>();
    private final Semaphore login = new Semaphore(4);
    private final Semaphore planner = new Semaphore(8);
    private final Semaphore model = new Semaphore(2);
    private final Clock clock;

    RuntimeBudget() { this(Clock.systemUTC()); }
    RuntimeBudget(Clock clock) { this.clock = clock; }

    // Only bookkeeping is synchronized. No password, database or network work runs here.
    synchronized void loginAttempt(String address) {
        long now = clock.instant().getEpochSecond();
        Window window = addresses.get(address);
        if (window != null && window.expires() <= now) {
            addresses.remove(address);
            window = null;
        }
        if (window == null && addresses.size() >= 10000) {
            addresses.entrySet().removeIf(entry -> entry.getValue().expires() <= now);
            if (addresses.size() >= 10000) throw limited();
        }
        if (window != null && window.count() >= 30) throw limited();
        addresses.put(address, new Window(window == null ? now + 60 : window.expires(),
            window == null ? 1 : window.count() + 1));
    }

    <T> T login(Supplier<T> work) { return run(login, work); }
    <T> T plan(Supplier<T> work) { return run(planner, work); }
    boolean acquireModel() { return model.tryAcquire(); }
    void releaseModel() { model.release(); }

    private static <T> T run(Semaphore permits, Supplier<T> work) {
        if (!permits.tryAcquire()) throw limited();
        try { return work.get(); }
        finally { permits.release(); }
    }
    private static ResponseStatusException limited() {
        return new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS);
    }
}
