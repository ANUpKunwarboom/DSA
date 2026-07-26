package com.market.live;

import javax.swing.*;
import java.util.ArrayList;
import java.util.List;

/**
 * Computes an exponential moving average off the EDT using SwingWorker,
 * reporting progress and publishing the finished result back to Swing safely.
 */
public class IndicatorCalculator extends SwingWorker<IndicatorCalculator.Result, Integer> {

    public static class Result {
        public final String summary;
        public final List<Double> trend;
        public final List<Double> prices;

        Result(String summary, List<Double> trend, List<Double> prices) {
            this.summary = summary;
            this.trend = trend;
            this.prices = prices;
        }
    }

    private final List<Double> snapshot;
    private final int smoothingWindow;
    private final JProgressBar progressBar;
    private final ResultHandler resultHandler;

    public interface ResultHandler {
        void onDone(Result result);
        void onFailed(Exception e);
    }

    public IndicatorCalculator(List<Double> snapshot, int smoothingWindow,
                                JProgressBar progressBar, ResultHandler resultHandler) {
        this.snapshot = snapshot;
        this.smoothingWindow = smoothingWindow;
        this.progressBar = progressBar;
        this.resultHandler = resultHandler;

        addPropertyChangeListener(evt -> {
            if ("progress".equals(evt.getPropertyName()) && this.progressBar != null) {
                this.progressBar.setValue((Integer) evt.getNewValue());
            }
        });
    }

    @Override
    protected Result doInBackground() throws Exception {
        if (snapshot.size() < smoothingWindow) {
            throw new IllegalStateException(
                    "Need at least " + smoothingWindow + " prices, only have " + snapshot.size());
        }

        int steps = 15;
        for (int s = 0; s < steps; s++) {
            Thread.sleep(120);
            setProgress((int) ((s + 1) / (double) steps * 100));
        }

        double alpha = 2.0 / (smoothingWindow + 1);
        List<Double> ema = new ArrayList<>();
        double prev = snapshot.get(0);
        ema.add(prev);
        for (int i = 1; i < snapshot.size(); i++) {
            double current = alpha * snapshot.get(i) + (1 - alpha) * prev;
            ema.add(current);
            prev = current;
        }

        double latest = ema.get(ema.size() - 1);
        String summary = String.format(
                "EMA (span=%d) over %d quotes — latest = %.2f",
                smoothingWindow, snapshot.size(), latest);

        return new Result(summary, ema, snapshot);
    }

    @Override
    protected void done() {
        try {
            Result r = get();
            if (resultHandler != null) resultHandler.onDone(r);
        } catch (Exception e) {
            if (resultHandler != null) resultHandler.onFailed(e);
        }
    }
}