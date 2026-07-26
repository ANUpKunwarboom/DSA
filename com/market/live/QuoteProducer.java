package com.market.live;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.Random;

/**
 * Runs on its own thread, producing synthetic quotes and pushing them onto a
 * bounded queue for the EDT to drain. Price history is kept in a
 * CopyOnWriteArrayList so background writes and EDT-triggered reads never
 * need an explicit lock.
 */
public class QuoteProducer implements Runnable {

    public interface DropListener {
        void onQuoteDropped(StockQuote quote, int totalDropped);
    }

    private static final String[] TICKERS = {"TSLA", "AMZN", "NFLX", "NVDA"};
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm:ss");

    private final BlockingQueue<StockQuote> quoteQueue;
    private final CopyOnWriteArrayList<Double> priceHistory;
    private final AtomicInteger intervalMillis;
    private final AtomicBoolean alive;
    private final AtomicInteger droppedCount = new AtomicInteger(0);
    private final DropListener dropListener;
    private final Random rand = new Random();

    private double lastPrice = 250.0;

    public QuoteProducer(BlockingQueue<StockQuote> quoteQueue,
                          CopyOnWriteArrayList<Double> priceHistory,
                          AtomicInteger intervalMillis,
                          AtomicBoolean alive,
                          DropListener dropListener) {
        this.quoteQueue = quoteQueue;
        this.priceHistory = priceHistory;
        this.intervalMillis = intervalMillis;
        this.alive = alive;
        this.dropListener = dropListener;
    }

    @Override
    public void run() {
        while (alive.get()) {
            String ticker = TICKERS[rand.nextInt(TICKERS.length)];

            // random walk instead of a flat uniform price
            double drift = (rand.nextDouble() - 0.5) * 6.0;
            lastPrice = Math.max(5.0, lastPrice + drift);
            double price = Math.round(lastPrice * 100.0) / 100.0;
            int volume = 100 + rand.nextInt(5000);

            String stamp = LocalTime.now().format(TIME_FMT);
            StockQuote quote = new StockQuote(stamp, ticker, price, volume);

            boolean accepted = quoteQueue.offer(quote);
            if (!accepted) {
                int total = droppedCount.incrementAndGet();
                if (dropListener != null) {
                    dropListener.onQuoteDropped(quote, total);
                }
            }

            priceHistory.add(price); // thread-safe append, no lock needed

            try {
                Thread.sleep(intervalMillis.get());
            } catch (InterruptedException ie) {
                Thread.currentThread().interrupt();
                break;
            }
        }
    }

    public int getDroppedCount() {
        return droppedCount.get();
    }
}