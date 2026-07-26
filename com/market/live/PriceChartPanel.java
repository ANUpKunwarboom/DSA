package com.market.live;

import javax.swing.*;
import java.awt.*;
import java.util.Collections;
import java.util.List;

/**
 * Dark-themed chart panel plotting raw price against a smoothed trend line.
 */
public class PriceChartPanel extends JPanel {

    private static final Color BG = new Color(24, 26, 32);
    private static final Color GRID = new Color(45, 48, 58);
    private static final Color PRICE_LINE = new Color(0, 200, 170);
    private static final Color TREND_LINE = new Color(255, 170, 60);
    private static final Color LABEL = new Color(190, 195, 205);

    private List<Double> prices = Collections.emptyList();
    private List<Double> trend = Collections.emptyList();

    public PriceChartPanel() {
        setBackground(BG);
        setPreferredSize(new Dimension(420, 240));
    }

    public void setSeries(List<Double> prices, List<Double> trend) {
        this.prices = prices;
        this.trend = trend;
        repaint();
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        Graphics2D g2 = (Graphics2D) g;
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

        int w = getWidth();
        int h = getHeight();
        int pad = 30;

        if (prices == null || prices.isEmpty()) {
            g2.setColor(LABEL);
            g2.drawString("Run the trend calculation to see the chart", 14, h / 2);
            return;
        }

        double min = Collections.min(prices);
        double max = Collections.max(prices);
        if (max == min) max = min + 1;

        g2.setColor(GRID);
        for (int i = 0; i <= 4; i++) {
            int y = pad + i * (h - 2 * pad) / 4;
            g2.drawLine(pad, y, w - pad, y);
        }

        g2.setColor(LABEL);
        g2.drawString(String.format("%.2f", max), 2, pad);
        g2.drawString(String.format("%.2f", min), 2, h - 8);

        g2.setStroke(new BasicStroke(1.6f));
        g2.setColor(PRICE_LINE);
        plot(g2, prices, 0, prices.size(), min, max, w, h, pad);

        if (trend != null && !trend.isEmpty()) {
            int offset = prices.size() - trend.size();
            g2.setStroke(new BasicStroke(2.2f));
            g2.setColor(TREND_LINE);
            plot(g2, trend, offset, prices.size(), min, max, w, h, pad);
        }

        g2.setColor(PRICE_LINE);
        g2.fillOval(w - 110, 10, 8, 8);
        g2.setColor(LABEL);
        g2.drawString("Price", w - 96, 18);
        g2.setColor(TREND_LINE);
        g2.fillOval(w - 110, 24, 8, 8);
        g2.setColor(LABEL);
        g2.drawString("EMA", w - 96, 32);
    }

    private void plot(Graphics2D g2, List<Double> data, int offset, int total,
                       double min, double max, int w, int h, int pad) {
        int plotW = w - 2 * pad;
        int plotH = h - 2 * pad;
        int prevX = -1, prevY = -1;

        for (int i = 0; i < data.size(); i++) {
            int x = pad + (int) ((offset + i) / (double) Math.max(1, total - 1) * plotW);
            double norm = (data.get(i) - min) / (max - min);
            int y = h - pad - (int) (norm * plotH);
            if (prevX != -1) {
                g2.drawLine(prevX, prevY, x, y);
            }
            prevX = x;
            prevY = y;
        }
    }
}