package com.market.live;

/**
 * Immutable snapshot of one price update for a given ticker.
 */
public class StockQuote {

    private final String time;
    private final String ticker;
    private final double price;
    private final int volume;

    public StockQuote(String time, String ticker, double price, int volume) {
        this.time = time;
        this.ticker = ticker;
        this.price = price;
        this.volume = volume;
    }

    public String getTime() {
        return time;
    }

    public String getTicker() {
        return ticker;
    }

    public double getPrice() {
        return price;
    }

    public int getVolume() {
        return volume;
    }

    @Override
    public String toString() {
        return String.format("%s | %-5s | $%8.2f | vol %d", time, ticker, price, volume);
    }
}