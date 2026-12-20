package com.qseworks.pullback;

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.motivewave.platform.sdk.common.Coordinate;
import com.motivewave.platform.sdk.common.DataContext;
import com.motivewave.platform.sdk.common.DataSeries;
import com.motivewave.platform.sdk.common.Defaults;
import com.motivewave.platform.sdk.common.Enums;
import com.motivewave.platform.sdk.common.NVP;
import com.motivewave.platform.sdk.common.Settings;
import com.motivewave.platform.sdk.common.desc.BooleanDescriptor;
import com.motivewave.platform.sdk.common.desc.DiscreteDescriptor;
import com.motivewave.platform.sdk.common.desc.IntegerDescriptor;
import com.motivewave.platform.sdk.common.desc.MarkerDescriptor;
import com.motivewave.platform.sdk.common.desc.ValueDependency;
import com.motivewave.platform.sdk.common.desc.ValueDescriptor;
import com.motivewave.platform.sdk.draw.Marker;
import com.motivewave.platform.sdk.study.Study;
import com.motivewave.platform.sdk.study.StudyHeader;

import com.qseworks.pullback.PullbackEngine.Bias;
import com.qseworks.pullback.PullbackEngine.Config;
import com.qseworks.pullback.PullbackEngine.Line;
import com.qseworks.pullback.PullbackEngine.Result;
import com.qseworks.pullback.PullbackEngine.Side;

@StudyHeader(namespace = "com.qseworks", id = "QSE_RSI_STOCHASTIC_PULLBACK",
    name = "RSI + Stochastic Pullback", label = "RSI + Stochastic Pullback",
    desc = "Marks a closed-bar RSI turn from a trend support or resistance zone near a Stochastic extreme.",
    menu = "QSE Works", overlay = true, signals = true, supportsBarUpdates = false)
public final class RsiStochasticPullback extends Study {
  enum Values { RSI, K, D, TREND, BULLISH, BEARISH }

  private static final String PERIOD = "rsiPeriod", RANGE = "range",
      SMOOTH_K = "smoothK", SMOOTH_D = "smoothD", LINE = "line",
      OVERSOLD = "oversold", OVERBOUGHT = "overbought", BARS = "alignment",
      SUPPORT = "support", RESISTANCE = "resistance", TREND = "trend",
      AVERAGE = "average", SLOPE = "slope", BULL = "bull", BEAR = "bear", ALERTS = "alerts";

  @Override public void initialize(Defaults defaults) {
    var sd = createSD();
    Config c = Config.DEFAULT;
    var rules = sd.addTab("Pullback");
    var trend = rules.addGroup("Trend at the RSI touch");
    trend.addRow(new DiscreteDescriptor(TREND, "Direction", c.bias().name(), List.of(
        new NVP("SMA slope", "AUTO"), new NVP("5 EMA and 10 SMA vs 30 SMA", "TRIO"),
        new NVP("Manual uptrend", "UP"), new NVP("Manual downtrend", "DOWN"))));
    trend.addRow(new IntegerDescriptor(AVERAGE, "SMA length", c.average(), 2, 500, 1));
    trend.addRow(new IntegerDescriptor(SLOPE, "Compare with bars ago", c.slope(), 1, 100, 1));
    sd.addDependency(new ValueDependency(TREND, AVERAGE, "AUTO"));
    sd.addDependency(new ValueDependency(TREND, SLOPE, "AUTO"));

    var zones = rules.addGroup("RSI turns around the 50 midline");
    zones.addRow(new IntegerDescriptor(SUPPORT, "Bullish zone floor", c.support(), 0, 50, 1));
    zones.addRow(new IntegerDescriptor(RESISTANCE, "Bearish zone ceiling", c.resistance(), 50, 100, 1));

    var timing = rules.addGroup("Stochastic extreme");
    timing.addRow(new DiscreteDescriptor(LINE, "Measure", c.line().name(), List.of(
        new NVP("Smoothed %K", "K"), new NVP("%D", "D"))));
    timing.addRow(new IntegerDescriptor(OVERSOLD, "Oversold at or below", c.oversold(), 0, 49, 1));
    timing.addRow(new IntegerDescriptor(OVERBOUGHT, "Overbought at or above", c.overbought(), 51, 100, 1));
    timing.addRow(new IntegerDescriptor(BARS, "Bars including turn", c.alignment(), 1, 10, 1)
        .setDescription("1 checks the turn bar alone. 2 includes the previous closed bar."));

    var other = sd.addTab("Periods & display");
    var periods = other.addGroup("Oscillator periods");
    periods.addRow(new IntegerDescriptor(PERIOD, "Wilder RSI", c.rsi(), 2, 250, 1));
    periods.addRow(new IntegerDescriptor(RANGE, "Stochastic range", c.range(), 1, 250, 1));
    periods.addRow(new IntegerDescriptor(SMOOTH_K, "%K smoothing (SMA)", c.smoothK(), 1, 100, 1));
    periods.addRow(new IntegerDescriptor(SMOOTH_D, "%D smoothing (SMA)", c.smoothD(), 1, 100, 1));
    var marks = other.addGroup("Price markers");
    marks.addRow(marker(BULL, "Bullish", new Color(0x009E83)));
    marks.addRow(marker(BEAR, "Bearish", new Color(0xE1524B)));
    other.addGroup("Alerts").addRow(
        new BooleanDescriptor(ALERTS, "Enable live close signals", false)
            .setDescription("Also enable the desired direction in MotiveWave's Signals tab."));
    sd.addQuickSettings(TREND, LINE, BARS, ALERTS);

    var rd = createRD();
    rd.setLabelSettings(PERIOD, RANGE, SMOOTH_K, SMOOTH_D);
    rd.setIDSettings(PERIOD, RANGE, SMOOTH_K, SMOOTH_D, TREND, AVERAGE, SLOPE,
                     LINE, SUPPORT, RESISTANCE, OVERSOLD, OVERBOUGHT, BARS);
    rd.exportValue(new ValueDescriptor(Values.RSI, "Wilder RSI", PERIOD));
    rd.exportValue(new ValueDescriptor(Values.K, "Smoothed %K", RANGE, SMOOTH_K));
    rd.exportValue(new ValueDescriptor(Values.D, "Stochastic %D", RANGE, SMOOTH_K, SMOOTH_D));
    rd.exportValue(new ValueDescriptor(Values.TREND, Enums.ValueType.INTEGER, "Trend at touch"));
    rd.exportValue(new ValueDescriptor(Values.BULLISH, Enums.ValueType.BOOLEAN, "Bullish pullback"));
    rd.exportValue(new ValueDescriptor(Values.BEARISH, Enums.ValueType.BOOLEAN, "Bearish pullback"));
    rd.declareSignal(Side.BULLISH, "Bullish RSI + Stochastic pullback");
    rd.declareSignal(Side.BEARISH, "Bearish RSI + Stochastic pullback");
    setMinBars(c.minBars());
  }

  private static MarkerDescriptor marker(String id, String label, Color color) {
    return new MarkerDescriptor(id, label, Enums.MarkerType.TRIANGLE, Enums.Size.MEDIUM,
        color, color.darker(), true, true);
  }

  private Config settings() {
    Settings s = getSettings();
    Config c = Config.DEFAULT;
    return new Config(
        s.getInteger(PERIOD, c.rsi()), s.getInteger(RANGE, c.range()),
        s.getInteger(SMOOTH_K, c.smoothK()), s.getInteger(SMOOTH_D, c.smoothD()),
        Line.valueOf(s.getString(LINE, c.line().name())),
        s.getInteger(OVERSOLD, c.oversold()), s.getInteger(OVERBOUGHT, c.overbought()),
        s.getInteger(BARS, c.alignment()), s.getInteger(SUPPORT, c.support()),
        s.getInteger(RESISTANCE, c.resistance()), Bias.valueOf(s.getString(TREND, c.bias().name())),
        s.getInteger(AVERAGE, c.average()), s.getInteger(SLOPE, c.slope()));
  }

  @Override public void onLoad(Defaults defaults) { setMinBars(settings().minBars()); }

  // Reuse only a sequential prefix. Explicit loads and edits replay from the left.
  private PullbackEngine engine;
  private Config config;
  private int processed, lastSize;
  private long firstTime, lastTime;
  private float lastHigh, lastLow, lastClose;
  private long handledThrough = Long.MIN_VALUE;

  @Override public synchronized RsiStochasticPullback clone() {
    // MotiveWave clones a study when copying it to another chart. Its rolling
    // buffers must never be shared across two instances or instruments.
    var copy = (RsiStochasticPullback) super.clone();
    if (copy != null) {
      copy.engine = null;
      copy.handledThrough = Long.MIN_VALUE;
    }
    return copy;
  }

  @Override public synchronized void clearState() {
    engine = null;
    super.clearState();
  }

  @Override public synchronized void onNewDataSeries(DataContext ctx) {
    engine = null;
    super.onNewDataSeries(ctx);
  }

  @Override public synchronized void recalculate(DataContext ctx) {
    engine = null;
    super.recalculate(ctx);
  }

  @Override public synchronized void onSettingsUpdated(DataContext ctx) {
    engine = null;
    setMinBars(settings().minBars());
    calculateValues(ctx);
  }

  @Override protected synchronized void calculateValues(DataContext ctx) {
    refresh(ctx, false);
  }

  // Never dispatch a signal from a calculation pass, a tick, or a bar open.
  @Override public synchronized void onBarClose(DataContext ctx) {
    if (ctx == null) return;
    DataSeries bars = ctx.getDataSeries();
    if (bars == null || bars.size() == 0 || !bars.isBarComplete(bars.size() - 1)) return;
    refresh(ctx, true);
  }

  private void refresh(DataContext ctx, boolean closeEvent) {
    DataSeries bars = ctx == null ? null : ctx.getDataSeries();
    if (bars == null || bars.size() == 0) {
      engine = null;
      clearFigures();
      return;
    }
    int size = bars.size();
    int count = bars.isBarComplete(size - 1) ? size : size - 1;
    Config requested = settings();
    boolean append = engine != null && requested.equals(config) && processed > 0
        && count >= processed && count <= processed + 1
        && (closeEvent || size == lastSize + 1)
        && firstTime == bars.getStartTime(0) && bars.isComplete(processed - 1)
        && lastTime == bars.getStartTime(processed - 1)
        && lastHigh == bars.getHigh(processed - 1) && lastLow == bars.getLow(processed - 1)
        && lastClose == bars.getClose(processed - 1);

    // A reload is silent even if the last historical bar happens to qualify.
    // Preserve the time watermark across rewinds, recalculations and settings edits.
    boolean live = closeEvent && append && count == processed + 1
        && bars.getStartTime(count - 1) > handledThrough && bars.isLatestData()
        && !ctx.isReplayMode() && !ctx.isLoadingData() && getSettings().is(ALERTS, false);
    if (count > 0) handledThrough = Math.max(handledThrough, bars.getStartTime(count - 1));

    List<Marker> figures = append ? null : new ArrayList<>();
    if (!append) {
      config = requested;
      engine = new PullbackEngine(config);
      processed = 0;
      firstTime = bars.getStartTime(0);
    }
    lastSize = size;
    String message = null;
    Side signal = Side.NONE;
    for (int i = processed; i < count; i++) {
      if (!bars.isBarComplete(i)) {
        engine.reset();
        clearBar(bars, i);
        continue;
      }
      lastHigh = bars.getHigh(i);
      lastLow = bars.getLow(i);
      lastClose = bars.getClose(i);
      lastTime = bars.getStartTime(i);
      Result result = engine.accept(lastHigh, lastLow, lastClose);
      writeValues(bars, i, result);
      bars.setComplete(i);
      if (result.side() == Side.NONE) continue;

      boolean up = result.side() == Side.BULLISH;
      String popup = describe(result);
      var style = getSettings().getMarker(up ? BULL : BEAR);
      if (style != null && style.isEnabled()) {
        var anchor = new Coordinate(lastTime, up ? lastLow : lastHigh);
        var position = up ? Enums.Position.BOTTOM : Enums.Position.TOP;
        var marker = new Marker(anchor, position, style, popup);
        if (append) addFigure(marker);
        else figures.add(marker);
      }
      if (live && i == count - 1) {
        message = popup;
        signal = result.side();
      }
    }
    processed = count;
    if (count < size && bars.isComplete(count)) clearBar(bars, count);
    if (!append) setFigures(figures);
    if (signal != Side.NONE && ctx.isSignalEnabled(signal)
        && !bars.isSignalTriggered(count - 1, signal)) {
      ctx.signal(count - 1, signal, message, lastClose);
    }
  }

  private static void clearBar(DataSeries bars, int i) {
    writeValues(bars, i, Result.EMPTY);
    bars.setComplete(i, false);
  }

  private static void writeValues(DataSeries bars, int i, Result result) {
    put(bars, i, Values.RSI, result.rsi());
    put(bars, i, Values.K, result.k());
    put(bars, i, Values.D, result.d());
    bars.setInt(i, Values.TREND, result.trend());
    bars.setBoolean(i, Values.BULLISH, result.side() == Side.BULLISH);
    bars.setBoolean(i, Values.BEARISH, result.side() == Side.BEARISH);
  }

  private static void put(DataSeries bars, int i, Values key, double value) {
    if (Double.isFinite(value)) bars.setDouble(i, key, value);
    else if (bars.getDouble(i, key) != null) bars.setDouble(i, key, null);
  }

  private String describe(Result result) {
    String when = switch (result.barsAgo()) {
      case 0 -> "on turn";
      case 1 -> "one bar earlier";
      default -> result.barsAgo() + " bars earlier";
    };
    return String.format(Locale.ROOT, "%s pullback | RSI %.2f to %.2f | %%%s %.2f %s",
        result.side() == Side.BULLISH ? "Bullish" : "Bearish", result.turnFrom(),
        result.rsi(), config.line().name(), result.extreme(), when);
  }
}
