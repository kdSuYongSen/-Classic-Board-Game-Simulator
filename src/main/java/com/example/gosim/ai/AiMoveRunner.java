package com.example.gosim.ai;

import javax.swing.SwingUtilities;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.SynchronousQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * AI 步的执行器：把「算一手棋」放到工作线程，界面永不等它。
 *
 * <p>旧写法在 EDT 上直接调引擎，KataGo 一次 genmove 几万 visit 能把窗口冻住十几秒，
 * 玩家只能看着白屏。这里做了三件事：</p>
 * <ol>
 *   <li><b>不阻塞</b>：{@link #request} 立即返回，结果通过 {@code deliver} 回到 EDT。</li>
 *   <li><b>看门狗</b>：超过该难度预算（{@link Difficulty#budgetMs()}）还没结果，立刻用
 *       {@code rescue} 在 EDT 上走一手「保底棋」，慢引擎不会被无限等下去。</li>
 *   <li><b>自动降档</b>：一旦超时，本局后续都用降一档的难度（最低到「入门」），
 *       并把 {@link Outcome#DOWNGRADED} 交给调用方去提示玩家。玩家重新选难度或开新局
 *       时 {@link #resetLevel()} 复位。</li>
 * </ol>
 *
 * <p>工作线程池用 {@link SynchronousQueue}：上一次的任务若还卡在外部引擎里没退出，
 * 新的请求会另起一个线程而不是排在它后面——否则「超时」会连续发生，玩家连保底棋都等不到。
 * 线程数封顶，超出的请求直接走保底，绝不无限开线程。</p>
 */
public final class AiMoveRunner implements AutoCloseable {

    /** 结果来源。 */
    public enum Outcome {
        /** 在预算内正常算出。 */
        NORMAL,
        /** 超时，已降档并用保底方案落子。 */
        DOWNGRADED,
        /** 引擎抛异常，没有走出这一步。 */
        ERROR
    }

    /**
     * 交付给界面的结果。
     *
     * @param value     走法；{@link Outcome#ERROR} 时为 null
     * @param level     实际使用的难度（降档后是新档位）
     * @param outcome   结果来源
     * @param elapsedMs 思考耗时
     * @param error     异常，仅 {@link Outcome#ERROR} 时非空
     */
    public record Delivery<T>(T value, Difficulty level, Outcome outcome, long elapsedMs,
                              Throwable error) {
        static <T> Delivery<T> error(Throwable error, long elapsedMs) {
            return new Delivery<>(null, null, Outcome.ERROR, elapsedMs, error);
        }
    }

    /** 看门狗线程：所有执行器共用一个，够用且不占资源。 */
    private static final ScheduledExecutorService WATCHDOG =
            java.util.concurrent.Executors.newSingleThreadScheduledExecutor(r -> {
                Thread t = new Thread(r, "ai-watchdog");
                t.setDaemon(true);
                return t;
            });

    private final String name;
    private final ExecutorService worker;
    private final AtomicLong ticket = new AtomicLong();
    private volatile Difficulty downgradedTo;
    private volatile boolean busy;

    public AiMoveRunner(String name) {
        this.name = name;
        this.worker = new ThreadPoolExecutor(1, 3, 30, TimeUnit.SECONDS,
                new SynchronousQueue<>(),
                r -> {
                    Thread t = new Thread(r, "ai-" + name);
                    t.setDaemon(true);
                    // 比界面线程低一点，AI 思考不该抢走重绘的 CPU
                    t.setPriority(Thread.NORM_PRIORITY - 1);
                    return t;
                },
                new ThreadPoolExecutor.AbortPolicy());
    }

    /** 测试用：强制预算（毫秒），传 null 恢复按设置/难度取值。 */
    public static void setBudgetOverrideForTests(Integer millis) {
        AiTiming.setBudgetOverrideForTests(millis);
    }

    /** 当前实际难度：超时降过档就用降档后的，否则用玩家选的。 */
    public Difficulty effective(Difficulty requested) {
        Difficulty lowered = downgradedTo;
        if (lowered == null || requested == null) {
            return requested == null ? Difficulty.NORMAL : requested;
        }
        // 玩家主动调低到比降档还低时，尊重玩家选择
        return requested.ordinal() <= lowered.ordinal() ? requested : lowered;
    }

    /** 已经降到哪一档；没降过返回 null。 */
    public Difficulty downgradedTo() {
        return downgradedTo;
    }

    public boolean isBusy() {
        return busy;
    }

    /** 开新局或玩家重新选难度时调用：忘掉之前的降档。 */
    public void resetLevel() {
        downgradedTo = null;
    }

    /** 作废在途请求（换局、退出、关窗）：迟到的结果不会再落到界面上。 */
    public void cancel() {
        ticket.incrementAndGet();
        busy = false;
    }

    /**
     * 请求一手棋。
     *
     * @param requested 玩家选择的难度（会按已发生的降档折算）
     * @param think     真正的计算，在工作线程执行，可以是慢引擎
     * @param rescue    超时/异常时的保底走法，在 EDT 同步执行，必须是毫秒级
     * @param deliver   结果回调，保证在 EDT 上
     */
    public <T> void request(Difficulty requested,
                            Callable<T> think,
                            Supplier<T> rescue,
                            Consumer<Delivery<T>> deliver) {
        Difficulty level = effective(requested);
        int budget = AiTiming.budgetMs(level);
        long myTicket = ticket.incrementAndGet();
        Request request = new Request(myTicket);
        busy = true;
        long startedAt = System.currentTimeMillis();

        ScheduledFuture<?> timer = WATCHDOG.schedule(
                () -> settleTimeout(request, level, rescue, deliver, startedAt),
                Math.max(1, budget), TimeUnit.MILLISECONDS);
        request.timer = timer;

        try {
            Future<?> task = worker.submit(() -> {
                // 线程池不会替我们清中断标记：上一次超时被 cancel(true) 打断后，
                // 残留的标记会让这一手刚开算就自我中止，必须在这里复位。
                Thread.interrupted();
                try {
                    T value = think.call();
                    if (request.settled.compareAndSet(false, true)) {
                        timer.cancel(false);
                        post(myTicket, () -> {
                            busy = false;
                            deliver.accept(new Delivery<>(value, level, Outcome.NORMAL,
                                    System.currentTimeMillis() - startedAt, null));
                        });
                    }
                } catch (Throwable error) {
                    if (request.settled.compareAndSet(false, true)) {
                        timer.cancel(false);
                        post(myTicket, () -> {
                            busy = false;
                            deliver.accept(Delivery.error(error, System.currentTimeMillis() - startedAt));
                        });
                    }
                }
            });
            request.task = task;
        } catch (RejectedExecutionException e) {
            // 工作线程全被卡住的引擎占满了：不等了，直接保底
            settleTimeout(request, level, rescue, deliver, startedAt);
        }
    }

    /** 超时结算：降一档 + 立刻用保底走法。只有一次能成功（CAS 保证）。 */
    private <T> void settleTimeout(Request request, Difficulty level, Supplier<T> rescue,
                                   Consumer<Delivery<T>> deliver, long startedAt) {
        if (!request.settled.compareAndSet(false, true)) {
            return;
        }
        request.abandon();
        Difficulty next = level.easier();
        if (next != level) {
            downgradedTo = next;
        }
        long elapsed = System.currentTimeMillis() - startedAt;
        SwingUtilities.invokeLater(() -> {
            busy = false;
            if (ticket.get() != request.ticket) {
                return;   // 已经被取消
            }
            T value;
            try {
                value = rescue.get();
            } catch (RuntimeException e) {
                deliver.accept(Delivery.error(e, elapsed));
                return;
            }
            deliver.accept(new Delivery<>(value, next, Outcome.DOWNGRADED, elapsed, null));
        });
    }

    private void post(long myTicket, Runnable body) {
        SwingUtilities.invokeLater(() -> {
            if (ticket.get() == myTicket) {
                body.run();
            }
        });
    }

    @Override
    public void close() {
        cancel();
        worker.shutdownNow();
    }

    public String name() {
        return name;
    }

    /** 一次请求的簿记；只有一个线程能把它标成已结算。 */
    private static final class Request {
        private final long ticket;
        private final AtomicBoolean settled = new AtomicBoolean();
        private volatile ScheduledFuture<?> timer;
        private volatile Future<?> task;

        private Request(long ticket) {
            this.ticket = ticket;
        }

        /** 放弃这次请求：停表并尽力中断工作线程（启发式 AI 会在检查点退出）。 */
        private void abandon() {
            ScheduledFuture<?> t = timer;
            if (t != null) {
                t.cancel(false);
            }
            Future<?> f = task;
            if (f != null) {
                f.cancel(true);
            }
        }
    }

}
