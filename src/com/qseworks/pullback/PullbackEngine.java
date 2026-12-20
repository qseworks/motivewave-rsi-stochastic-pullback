package com.qseworks.pullback;

import static java.lang.Double.NaN;
import static java.lang.Double.isFinite;

/**
 * One step per closed bar, oldest first. No SDK state, system clock or chart
 * indices. A fresh engine replays any prefix from the same initial conditions.
 */
final class PullbackEngine {
  enum Bias { AUTO, TRIO, UP, DOWN }
  enum Line { K, D }
  enum Side { NONE, BULLISH, BEARISH }

  record Config(int rsi, int range, int smoothK, int smoothD, Line line,
                int oversold, int overbought, int alignment,
                int support, int resistance, Bias bias, int average, int slope) {
    static final Config DEFAULT = new Config(14, 13, 8, 5, Line.K, 20, 80, 2,
                                             40, 60, Bias.AUTO, 50, 5);

    Config {
      if (rsi < 2 || range < 1 || smoothK < 1 || smoothD < 1 || line == null
          || oversold < 0 || oversold >= 50 || overbought <= 50 || overbought > 100
          || alignment < 1 || support < 0 || support > 50 || resistance < 50
          || resistance > 100 || bias == null || average < 2 || slope < 1) {
        throw new IllegalArgumentException("Invalid pullback settings");
      }
    }

    int minBars() {
      int lineBars = range + smoothK - 1 + (line == Line.D ? smoothD - 1 : 0);
      int trendBars = switch (bias) {
        case AUTO -> average + slope + 1;
        case TRIO -> 31;
        case UP, DOWN -> 0;
      };
      return Math.max(Math.max(rsi + 3, lineBars), trendBars);
    }
  }

  record Result(double rsi, double k, double d, int trend, Side side,
                double turnFrom, double extreme, int barsAgo) {
    static final Result EMPTY = new Result(NaN, NaN, NaN, 0, Side.NONE, NaN, NaN, -1);
  }

  private final Config config;
  private final Window highs, lows, closes, rawValues, kValues;
  private final Turns turns;
  private int changes;
  private double avgGain, avgLoss, ema5 = NaN;

  PullbackEngine(Config config) {
    this.config = config;
    highs = new Window(config.range);
    lows = new Window(config.range);
    closes = new Window(config.bias == Bias.TRIO ? 30 : config.average + config.slope);
    rawValues = new Window(config.smoothK);
    kValues = new Window(config.smoothD);
    turns = new Turns(config);
  }

  Result accept(double high, double low, double close) {
    if (!isFinite(high) || !isFinite(low) || !isFinite(close) || close < low || close > high) {
      reset();
      return Result.EMPTY;
    }

    // Evaluate the trend at the touch (t-1), before the turn bar enters the SMA.
    int trend = switch (config.bias) {
      case UP -> 1;
      case DOWN -> -1;
      case AUTO -> slopeSign();
      case TRIO -> trioSign();
    };
    double rsi = updateRsi(close);
    closes.add(close);
    if (config.bias == Bias.TRIO) {
      ema5 = isFinite(ema5) ? ema5 + (close - ema5) / 3 : closes.mean(5);
    }
    highs.add(high);
    lows.add(low);
    double raw = NaN;
    if (highs.full()) {
      double highest = highs.max(), lowest = lows.min();
      if (highest > lowest) raw = 100 * (close - lowest) / (highest - lowest);
    }
    // Undefined ranges break both chains. Never substitute a spurious 0 or 100.
    rawValues.add(raw);
    double k = rawValues.mean();
    kValues.add(k);
    return turns.accept(rsi, k, kValues.mean(), trend);
  }

  private int trioSign() {
    double slow = closes.mean(30), mid = closes.mean(10);
    if (ema5 > slow && mid > slow) return 1;
    if (ema5 < slow && mid < slow) return -1;
    return 0;
  }

  private int slopeSign() {
    if (!closes.full()) return 0;
    // The common SMA divisor cancels. Summing differences also cancels the price level.
    double difference = 0;
    for (int i = 0; i < config.average; i++) {
      difference += closes.ago(i) - closes.ago(i + config.slope);
    }
    return difference > 0 ? 1 : difference < 0 ? -1 : 0;
  }

  private double updateRsi(double close) {
    if (closes.size == 0) return NaN;
    double delta = close - closes.ago(0);
    double gain = Math.max(delta, 0), loss = Math.max(-delta, 0);
    int n = config.rsi;
    if (changes < n) {
      avgGain += gain;
      avgLoss += loss;
      if (++changes < n) return NaN;
      avgGain /= n;
      avgLoss /= n;
    } else {
      avgGain = (avgGain * (n - 1) + gain) / n;
      avgLoss = (avgLoss * (n - 1) + loss) / n;
    }
    if (avgLoss == 0) return avgGain == 0 ? 50 : 100;
    return 100 * avgGain / (avgGain + avgLoss);
  }

  void reset() {
    highs.clear();
    lows.clear();
    closes.clear();
    rawValues.clear();
    kValues.clear();
    turns.reset();
    changes = 0;
    avgGain = avgLoss = 0;
    ema5 = NaN;
  }

  /** Accepts only information available at the close under evaluation. */
  static final class Turns {
    private final Config config;
    private final Window readings;
    private double before = NaN, prior = NaN;

    Turns(Config config) {
      this.config = config;
      readings = new Window(config.alignment);
    }

    Result accept(double rsi, double k, double d, int trend) {
      readings.add(config.line == Line.K ? k : d);
      boolean up = trend > 0 && before > prior && rsi > prior
          && prior >= config.support && prior <= 50;
      boolean down = trend < 0 && before < prior && rsi < prior
          && prior >= 50 && prior <= config.resistance;
      double touch = prior;
      before = prior;
      prior = rsi;
      if (up || down) {
        for (int age = 0; age < readings.size; age++) {
          double value = readings.ago(age);
          if (up ? value <= config.oversold : value >= config.overbought) {
            return new Result(rsi, k, d, trend, up ? Side.BULLISH : Side.BEARISH,
                              touch, value, age);
          }
        }
      }
      return new Result(rsi, k, d, trend, Side.NONE, touch, NaN, -1);
    }

    void reset() {
      before = prior = NaN;
      readings.clear();
    }
  }

  /** Running windows require contiguous finite inputs, including through warm-up. */
  private static final class Window {
    private final double[] values;
    private int size, next;

    Window(int length) { values = new double[length]; }
    void clear() { size = next = 0; }
    boolean full() { return size == values.length; }

    void add(double value) {
      if (!isFinite(value)) {
        clear();
        return;
      }
      values[next] = value;
      if (++next == values.length) next = 0;
      if (size < values.length) size++;
    }

    double ago(int age) {
      int index = next - 1 - age;
      return values[index < 0 ? index + values.length : index];
    }

    double mean() { return mean(values.length); }

    double mean(int period) {
      if (size < period) return NaN;
      double sum = 0;
      for (int i = 0; i < period; i++) sum += ago(i);
      return sum / period;
    }

    double max() {
      double max = values[0];
      for (double value : values) max = Math.max(max, value);
      return max;
    }

    double min() {
      double min = values[0];
      for (double value : values) min = Math.min(min, value);
      return min;
    }
  }
}
