package com.market.live;

import javax.swing.*;
import java.awt.*;
import java.util.List;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Main window: a live quote feed on one tab, a trend chart + summary on
 * another. Only the EDT ever touches a Swing component; the background
 * producer and the SwingWorker hand data back through listeners.
 */
public class StockDashboard extends JFrame {

    private static final int QUEUE_CAPACITY = 250;
    private static final int SMOOTHING_WINDOW = 12;

    private static final Color BG_DARK = new Color(18, 19, 24);
    private static final Color PANEL_DARK = new Color(26, 28, 34);
    private static final Color TEXT_LIGHT = new Color(220, 222, 228);
    private static final Color ACCENT = new Color(0, 200, 170);

    private final BlockingQueue<StockQuote> quoteQueue = new ArrayBlockingQueue<>(QUEUE_CAPACITY);
    private final CopyOnWriteArrayList<Double> priceHistory = new CopyOnWriteArrayList<>();

    private final AtomicBoolean feedAlive = new AtomicBoolean(false);
    private final AtomicInteger intervalMillis = new AtomicInteger(400);

    private Thread producerThread;
    private QuoteProducer producer;

    private JButton toggleFeedBtn;
    private JButton runCalcBtn;
    private JSlider intervalSlider;
    private JSpinner windowSpinner;
    private DefaultListModel<String> quoteListModel;
    private JList<String> quoteList;
    private JTextArea summaryArea;
    private JProgressBar progressBar;
    private JLabel statusLabel;
    private PriceChartPanel chartPanel;

    public StockDashboard() {
        super("Live Market Monitor");
        buildUi();
        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
        addWindowListener(new java.awt.event.WindowAdapter() {
            @Override
            public void windowClosing(java.awt.event.WindowEvent e) {
                shutdown();
            }
        });
        startQueueDrainTimer();
        setSize(820, 640);
        setLocationRelativeTo(null);
    }

    private void buildUi() {
        getContentPane().setBackground(BG_DARK);
        setLayout(new BorderLayout(8, 8));

        // ---- top control bar ----
        JPanel controls = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 8));
        controls.setBackground(PANEL_DARK);

        toggleFeedBtn = new JButton("Start feed");
        runCalcBtn = new JButton("Run trend calc");
        styleButton(toggleFeedBtn);
        styleButton(runCalcBtn);
        toggleFeedBtn.addActionListener(e -> toggleFeed());
        runCalcBtn.addActionListener(e -> runIndicatorCalculation());

        JLabel speedLabel = new JLabel("Quote interval (ms)");
        speedLabel.setForeground(TEXT_LIGHT);
        intervalSlider = new JSlider(100, 1500, 400);
        intervalSlider.setPreferredSize(new Dimension(160, 20));
        intervalSlider.setBackground(PANEL_DARK);
        intervalSlider.addChangeListener(e -> intervalMillis.set(intervalSlider.getValue()));

        JLabel windowLabel = new JLabel("EMA span");
        windowLabel.setForeground(TEXT_LIGHT);
        windowSpinner = new JSpinner(new SpinnerNumberModel(SMOOTHING_WINDOW, 3, 50, 1));

        controls.add(toggleFeedBtn);
        controls.add(runCalcBtn);
        controls.add(speedLabel);
        controls.add(intervalSlider);
        controls.add(windowLabel);
        controls.add(windowSpinner);
        add(controls, BorderLayout.NORTH);

        // ---- tabbed center: feed tab + trend tab ----
        JTabbedPane tabs = new JTabbedPane();

        quoteListModel = new DefaultListModel<>();
        quoteList = new JList<>(quoteListModel);
        quoteList.setBackground(PANEL_DARK);
        quoteList.setForeground(ACCENT);
        JScrollPane feedScroll = new JScrollPane(quoteList);
        tabs.addTab("Live feed", feedScroll);

        chartPanel = new PriceChartPanel();
        summaryArea = new JTextArea();
        summaryArea.setEditable(false);
        summaryArea.setBackground(PANEL_DARK);
        summaryArea.setForeground(TEXT_LIGHT);
        JScrollPane summaryScroll = new JScrollPane(summaryArea);
        summaryScroll.setPreferredSize(new Dimension(400, 90));

        JPanel trendTab = new JPanel(new BorderLayout(4, 4));
        trendTab.setBackground(BG_DARK);
        trendTab.add(chartPanel, BorderLayout.CENTER);
        trendTab.add(summaryScroll, BorderLayout.SOUTH);
        tabs.addTab("Trend chart", trendTab);

        add(tabs, BorderLayout.CENTER);

        // ---- bottom: progress + status ----
        progressBar = new JProgressBar(0, 100);
        progressBar.setStringPainted(true);

        statusLabel = new JLabel(" Feed stopped");
        statusLabel.setForeground(TEXT_LIGHT);
        statusLabel.setBorder(BorderFactory.createEmptyBorder(4, 8, 4, 8));

        JPanel bottom = new JPanel(new BorderLayout());
        bottom.setBackground(PANEL_DARK);
        bottom.add(progressBar, BorderLayout.NORTH);
        bottom.add(statusLabel, BorderLayout.SOUTH);
        add(bottom, BorderLayout.SOUTH);
    }

    private void styleButton(JButton b) {
        b.setBackground(new Color(40, 44, 52));
        b.setForeground(TEXT_LIGHT);
        b.setFocusPainted(false);
    }

    // ------------------------------------------------------------------
    // Button handlers (EDT)
    // ------------------------------------------------------------------
    private void toggleFeed() {
        if (feedAlive.get()) {
            feedAlive.set(false);
            toggleFeedBtn.setText("Start feed");
            statusLabel.setText(" Feed stopped");
        } else {
            feedAlive.set(true);
            producer = new QuoteProducer(
                    quoteQueue, priceHistory, intervalMillis, feedAlive,
                    (dropped, total) -> SwingUtilities.invokeLater(() -> handleDrop(dropped, total))
            );
            producerThread = new Thread(producer, "quote-producer");
            producerThread.setDaemon(true);
            producerThread.start();

            toggleFeedBtn.setText("Stop feed");
            statusLabel.setText(" Feed running");
        }
    }

    private void runIndicatorCalculation() {
        // CopyOnWriteArrayList snapshot: copy constructor is inherently safe, no lock needed
        List<Double> snapshot = new java.util.ArrayList<>(priceHistory);
        int window = (Integer) windowSpinner.getValue();

        if (snapshot.size() < window) {
            statusLabel.setText(" Not enough quotes yet for a " + window + "-span EMA");
            return;
        }

        runCalcBtn.setEnabled(false);
        progressBar.setValue(0);
        statusLabel.setText(" Calculating indicator...");

        IndicatorCalculator calculator = new IndicatorCalculator(snapshot, window, progressBar,
                new IndicatorCalculator.ResultHandler() {
            @Override
            public void onDone(IndicatorCalculator.Result result) {
                summaryArea.append(result.summary + "\n");
                summaryArea.setCaretPosition(summaryArea.getDocument().getLength());
                chartPanel.setSeries(result.prices, result.trend);
                runCalcBtn.setEnabled(true);
                statusLabel.setText(feedAlive.get() ? " Feed running" : " Feed stopped");
            }

            @Override
            public void onFailed(Exception e) {
                runCalcBtn.setEnabled(true);
                statusLabel.setText(" Calculation failed: " + e.getMessage());
                JOptionPane.showMessageDialog(StockDashboard.this,
                        e.getMessage(), "Calculation error", JOptionPane.ERROR_MESSAGE);
            }
        });
        calculator.execute();
    }

    private void handleDrop(StockQuote dropped, int totalDropped) {
        statusLabel.setText(" Queue full — dropped quote for " + dropped.getTicker()
                + " (" + totalDropped + " total)");
    }

    // ------------------------------------------------------------------
    // EDT-only drain of the quote queue into the visible list
    // ------------------------------------------------------------------
    private void startQueueDrainTimer() {
        Timer timer = new Timer(120, e -> {
            int drained = 0;
            while (drained < 40) {
                StockQuote quote = quoteQueue.poll();
                if (quote == null) break;
                quoteListModel.addElement(quote.toString());
                drained++;
            }
            if (drained > 0) {
                quoteList.ensureIndexIsVisible(quoteListModel.getSize() - 1);
            }
        });
        timer.start();
    }

    private void shutdown() {
        feedAlive.set(false);
        if (producerThread != null) {
            producerThread.interrupt();
        }
        dispose();
        System.exit(0);
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> new StockDashboard().setVisible(true));
    }
}