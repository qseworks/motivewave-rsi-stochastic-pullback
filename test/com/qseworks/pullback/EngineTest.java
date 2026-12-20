package com.qseworks.pullback;

import static com.qseworks.pullback.Checks.*;
import static com.qseworks.pullback.PullbackEngine.*;
import static com.qseworks.pullback.PullbackEngine.Side.*;
import static java.lang.Double.NaN;
import static java.lang.Double.isNaN;

public final class EngineTest {
  public static void main(String[] args) throws Exception {
    handCalculations();
    examples();
    turns();
    gapsAndFlats();
    trends();
    System.out.println("Engine passed • " + count + " checks");
  }

  private static Config config(Bias bias, Line line, int window) {
    return new Config(14, 13, 8, 5, line, 20, 80, window, 40, 60, bias, 50, 5);
  }

  private static void handCalculations() {
    Config small = new Config(3, 3, 2, 2, Line.K, 20, 80, 2, 40, 60, Bias.UP, 3, 1);
    var engine = new PullbackEngine(small);
    // RSI seed gains = 4/3, losses = 1/3. Next pairs are 8/9 : 5/9 and 34/27 : 10/27.
    // With fixed bounds [0,20] raw K is 55, 65, 60, 70 starting at the third close.
    double[] prices = {10, 12, 11, 13, 12, 14};
    double[] rsi = {NaN, NaN, NaN, 80, 800.0 / 13, 3400.0 / 44};
    double[] k = {NaN, NaN, NaN, 60, 62.5, 65};
    double[] d = {NaN, NaN, NaN, NaN, 61.25, 63.75};
    for (int i = 0; i < prices.length; i++) {
      Result r = engine.accept(20, 0, prices[i]);
      near(rsi[i], r.rsi(), "Wilder RSI at " + i);
      near(k[i], r.k(), "Smoothed K at " + i);
      near(d[i], r.d(), "D at " + i);
    }

    // Default periods, fixed [0,100]. A falling close leaves the 8-bar K mean
    // independent from the 5-bar D mean. Seven gains then seven losses seed RSI at 50.
    engine = new PullbackEngine(Config.DEFAULT);
    Result r = null;
    for (int i = 0; i <= 23; i++) {
      double c = i <= 7 ? 50 + i : 64 - i;
      r = engine.accept(100, 0, c);
      if (i < 14) check(isNaN(r.rsi()), "RSI seed warm-up");
      if (i == 14) near(50, r.rsi(), "Balanced seed");
      if (i == 15) near(50 * 13.0 / 14, r.rsi(), "Wilder update");
      if (i < 19) check(isNaN(r.k()), "K warm-up");
      if (i == 19) near(48.5, r.k(), "8 readings from 52 through 45");
      if (i < 23) check(isNaN(r.d()), "D warm-up");
    }
    near(44.5, r.k(), "8-bar SMA at bar 24");
    near(46.5, r.d(), "5-bar SMA of K at bar 24");
    check(Config.DEFAULT.minBars() == 56, "Slope warm-up");
    check(config(Bias.UP, Line.K, 2).minBars() == 20, "Manual K warm-up");
    check(config(Bias.DOWN, Line.D, 2).minBars() == 24, "Manual D warm-up");
    check(config(Bias.TRIO, Line.K, 2).minBars() == 31, "Three averages warm-up");
  }

  private static void examples() throws Exception {
    for (String name : new String[] {"bullish", "bearish"}) {
      var data = fixture(name);
      var engine = new PullbackEngine(Config.DEFAULT);
      var veto = new PullbackEngine(config(name.equals("bullish") ? Bias.DOWN : Bias.UP, Line.K, 2));
      for (Row row : data) {
        Result result = engine.accept(row.high(), row.low(), row.close());
        String key = name + " " + row.bar();
        near(row.rsi(), result.rsi(), "RSI " + key);
        near(row.k(), result.k(), "K " + key);
        near(row.d(), result.d(), "D " + key);
        check(row.side() == result.side(), "Turn " + key);
        check(veto.accept(row.high(), row.low(), row.close()).side() == NONE, "Veto " + key);
        if (row.side() != NONE) {
          check(result.barsAgo() == 0, "Most recent extreme wins");
          near(data.get(row.bar() - 2).rsi(), result.turnFrom(), "Touch");
          near(row.k(), result.extreme(), "Extreme K");
          check(name.equals("bullish") ? result.k() < result.d() : result.k() > result.d(),
                "A favorable K/D crossing is unnecessary");
        }
      }
    }
  }

  private static Result testTurn(Config c, int trend, double a, double b, double z,
                                 double firstK, double touchK, double turnK) {
    var turns = new Turns(c);
    check(turns.accept(a, firstK, 50, trend).side() == NONE, "First observation");
    check(turns.accept(b, touchK, 50, trend).side() == NONE, "Touch alone is silent");
    return turns.accept(z, turnK, 50, trend);
  }

  private static void turns() {
    Config c = Config.DEFAULT;
    Result up = testTurn(c, 1, 55, 40, 41, 36, 20, 30);
    check(up.side() == BULLISH && up.barsAgo() == 1, "Inclusive 40/20 on prior bar");
    Result down = testTurn(c, -1, 45, 60, 59, 65, 80, 73);
    check(down.side() == BEARISH && down.barsAgo() == 1, "Inclusive 60/80 on prior bar");
    check(testTurn(c, 1, 54, 50, 53, 35, 35, 20).side() == BULLISH, "RSI 50 up");
    check(testTurn(c, -1, 46, 50, 48, 65, 65, 80).side() == BEARISH, "RSI 50 down");
    check(testTurn(c, 1, 55, 39.99, 46, 10, 10, 10).side() == NONE, "Below band");
    check(testTurn(c, -1, 45, 60.01, 53, 90, 90, 90).side() == NONE, "Above band");
    check(testTurn(c, 1, 55, 51, 56, 20, 20, 20).side() == NONE, "Wrong side of 50");
    check(testTurn(c, 1, 55, 45, 50, 16, 20.01, 25).side() == NONE, "Stale K");
    check(testTurn(c, -1, 42, 56, 50, 89, 79.99, 76).side() == NONE, "Stale high K");
    check(testTurn(c, 1, 46, 46, 50, 20, 20, 20).side() == NONE, "Flat touch");
    check(testTurn(c, 1, 52, 46, 46, 20, 20, 20).side() == NONE, "Flat turn");
    check(testTurn(c, 1, 41, 45, 47, 10, 10, 10).side() == NONE, "Already rising");
    check(testTurn(c, 0, 53, 46, 47, 15, 15, 15).side() == NONE, "Neutral trend veto");
    check(testTurn(c, -1, 53, 46, 47, 15, 15, 15).side() == NONE, "Opposite trend veto");
    check(testTurn(c, 1, 53, 46, 47, 15, 15, NaN).side() == NONE, "Broken K continuity");
    check(testTurn(c, 1, NaN, 46, 47, 15, 15, 15).side() == NONE, "Missing RSI history");
    check(testTurn(config(Bias.UP, Line.K, 1), 1, 55, 40, 41, 36, 20, 30).side() == NONE,
          "One-bar alignment excludes touch");
    check(testTurn(config(Bias.UP, Line.K, 3), 1, 55, 40, 41, 20, 30, 36).barsAgo() == 2,
          "Three-bar alignment includes older K");
    Config wide = new Config(14, 13, 8, 5, Line.K, 22, 78, 2, 39, 62, Bias.AUTO, 50, 5);
    check(testTurn(wide, 1, 45, 39, 42, 30, 22, 23).side() == BULLISH, "Looser bull limits");
    check(testTurn(wide, -1, 53, 62, 58, 70, 77, 78).side() == BEARISH, "Looser bear limits");
    var d = new Turns(config(Bias.AUTO, Line.D, 2));
    d.accept(53, 40, 33, 1);
    d.accept(46, 42, 19, 1);
    check(d.accept(48, 45, 24, 1).side() == BULLISH, "D selected with K outside");
    var later = new Turns(c);
    later.accept(53, 40, 50, 1);
    later.accept(46, 42, 50, 1);
    check(later.accept(48, 35, 50, 1).side() == NONE, "No extreme yet");
    check(later.accept(49, 20, 50, 1).side() == NONE, "Future extreme cannot confirm an old turn");
  }

  private static void gapsAndFlats() {
    var engine = new PullbackEngine(Config.DEFAULT);
    Result r = null;
    for (int i = 0; i < 100; i++) r = engine.accept(0, 0, 0);
    near(50, r.rsi(), "All-flat RSI");
    check(isNaN(r.k()) && isNaN(r.d()) && r.side() == NONE && r.trend() == 0,
          "No stochastic on a zero range");
    for (int i = 0; i < 7; i++) {
      r = engine.accept(1, -1, 0);
      check(isNaN(r.k()), "K must warm up again after zero range");
    }
    near(50, engine.accept(1, -1, 0).k(), "Recovered K");
    check(engine.accept(0, 1, 0).equals(Result.EMPTY), "Inverted H/L rejected");
    check(engine.accept(2, 1, 3).equals(Result.EMPTY), "Close outside range");
    check(engine.accept(Double.POSITIVE_INFINITY, 1, 2).equals(Result.EMPTY), "Infinite high");
    for (int i = 0; i < 60; i++) r = engine.accept(i + 1, i - 1, i);
    near(100, r.rsi(), "No losses");
    check(engine.accept(8, 5, NaN).equals(Result.EMPTY), "Invalid bar resets stream");
    for (int i = 0; i < 60; i++) {
      r = engine.accept(1 - i, -1 - i, -i);
      if (i < 14) check(isNaN(r.rsi()), "No stale Wilder state");
      if (i < 19) check(isNaN(r.k()), "No stale %K");
      if (i < 23) check(isNaN(r.d()), "No stale %D");
      if (i < 55) check(r.trend() == 0, "No stale trend");
    }
    near(0, r.rsi(), "All losses, including negative prices");
    check(r.trend() == -1 && r.side() == NONE, "Falling slope");
  }

  private static void trends() {
    for (int direction : new int[] {-1, 1}) {
      var engine = new PullbackEngine(config(Bias.TRIO, Line.K, 2));
      for (int i = 0; i < 30; i++) {
        double close = direction * i;
        check(engine.accept(close + 1, close - 1, close).trend() == 0, "Warm-up through bar 30");
      }
      // This turn bar moves EMA5 through SMA30. Its move must not alter its own trend context.
      double jump = -direction * 30;
      check(engine.accept(jump + 1, jump - 1, jump).trend() == direction, "Trio prior context");
      check(engine.accept(1, -1, 0).trend() == 0, "Mixed fast averages veto");
      engine.reset();
      for (int i = 0; i < 31; i++) {
        check(engine.accept(11, 9, 10).trend() == 0, "Equal averages veto");
      }
    }

    var slope = new PullbackEngine(Config.DEFAULT);
    for (int i = 0; i < 55; i++) slope.accept(i + 1, i - 1, i);
    check(slope.accept(-999, -1001, -1000).trend() == 1, "Turn close excluded from slope");
    check(slope.accept(-999, -1001, -1000).trend() == -1, "Next bar sees updated slope");
  }
}
