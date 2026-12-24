import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;

/** Force one legal interleaving of two calls, then replay with a shared monitor. */
class SeatDemo {
    private int left = 1;
    private final AtomicInteger sold = new AtomicInteger();
    private final Object lock = new Object();
    private final CountDownLatch firstRead = new CountDownLatch(1);
    private final CountDownLatch secondReady = new CountDownLatch(1);
    private final CountDownLatch firstCheck = new CountDownLatch(1);
    private final CountDownLatch secondCheck = new CountDownLatch(1);
    private final CountDownLatch firstWritten = new CountDownLatch(1);

    private void log(String who) {
        System.out.println(who + "," + left + "," + sold.get());
    }

    private void issueTicket() {
        sold.incrementAndGet();
    }

    private void sell(String who, boolean first, boolean fixed) throws InterruptedException {
        if (!first) {
            firstRead.await();
            if (fixed) {
                log(who);
                secondReady.countDown();
            }
        }
        if (fixed) {
            synchronized (lock) {
                transact(who, first, true);
            }
        } else {
            transact(who, first, false);
        }
    }

    private void transact(String who, boolean first, boolean fixed) throws InterruptedException {
        int n = left;
        log(who);
        if (first) {
            firstRead.countDown();
            secondReady.await();
        } else if (!fixed) {
            secondReady.countDown();
            firstCheck.await();
        }
        boolean available = n > 0;
        log(who);
        if (!fixed) {
            if (first) {
                firstCheck.countDown();
                secondCheck.await();
            } else {
                secondCheck.countDown();
                firstWritten.await();
            }
        }
        if (available) {
            left = n - 1;
            issueTicket();
            log(who);
        }
        if (first) firstWritten.countDown();
    }

    private Thread buyer(String who, boolean first, boolean fixed) {
        return new Thread(() -> {
            try {
                sell(who, first, fixed);
            } catch (InterruptedException e) {
                throw new AssertionError(e);
            }
        });
    }

    public static void main(String[] args) throws InterruptedException {
        for (boolean fixed : new boolean[]{false, true}) {
            SeatDemo demo = new SeatDemo();
            Thread a = demo.buyer("A", true, fixed);
            Thread b = demo.buyer("B", false, fixed);
            a.start();
            b.start();
            a.join();
            b.join();
        }
    }
}
