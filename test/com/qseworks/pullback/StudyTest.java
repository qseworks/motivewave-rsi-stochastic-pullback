package com.qseworks.pullback;

import java.lang.reflect.Proxy;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.motivewave.platform.sdk.common.DataContext;
import com.motivewave.platform.sdk.common.DataSeries;
import com.motivewave.platform.sdk.common.Enums;
import com.motivewave.platform.sdk.draw.Marker;
import com.qseworks.pullback.PullbackEngine.Side;
import com.qseworks.pullback.RsiStochasticPullback.Values;

import static com.qseworks.pullback.Checks.*;

/** Feed synthetic bars through the actual study's public SDK lifecycle methods. */
public final class StudyTest {
  private record Event(int index, Object key, String message, Object price) {}

  private static final class Chart {
    final RsiStochasticPullback study = new RsiStochasticPullback();
    final List<Row> rows;
    final List<Event> events = new ArrayList<>();
    final BitSet done = new BitSet();
    final Map<Integer, Map<Object, Object>> outputs = new HashMap<>();
    final DataSeries series;
    final DataContext context;
    int size, closed, gap = -1;
    boolean loading, replay, alreadyTriggered;
    boolean latest = true, enabled = true;

    Chart(List<Row> example) {
      rows = new ArrayList<>(example);
      closed = size = rows.size();
      study.initialize(null);
      study.onLoad(null);
      series = DataSeries.class.cast(Proxy.newProxyInstance(getClass().getClassLoader(),
          new Class<?>[] {DataSeries.class}, (p, m, a) -> data(m.getName(), a)));
      context = DataContext.class.cast(Proxy.newProxyInstance(getClass().getClassLoader(),
          new Class<?>[] {DataContext.class}, (p, m, a) -> switch (m.getName()) {
            case "getDataSeries" -> series;
            case "isLoadingData" -> loading;
            case "isReplayMode" -> replay;
            case "isSignalEnabled" -> enabled;
            case "signal" -> {
              events.add(new Event((int) a[0], a[1], (String) a[2], a[3]));
              yield null;
            }
            case "toString" -> "Synthetic chart";
            default -> throw new AssertionError("Unexpected DataContext call " + m.getName());
          }));
    }

    private Object data(String method, Object[] a) {
      int i = a == null || a.length == 0 ? -1 : (int) a[0];
      if (a != null && (i >= size || i < 0)) throw new AssertionError("Bad index " + i);
      return switch (method) {
        case "size" -> size;
        case "hasData" -> size > 0;
        case "isLatestData" -> latest;
        case "isBarComplete" -> i < closed && i != gap;
        case "isComplete" -> done.get(i);
        case "isSignalTriggered" -> alreadyTriggered;
        case "getStartTime" -> time(i);
        case "getHigh", "getLow", "getClose" -> {
          if (i >= closed || i == gap) throw new AssertionError("Read a forming/missing price");
          var row = rows.get(i);
          yield method.equals("getHigh") ? row.high() : method.equals("getLow") ? row.low() : row.close();
        }
        case "setDouble", "setInt", "setBoolean" -> {
          values(i).put(a[1], a[2]);
          yield null;
        }
        case "getDouble" -> values(i).get(a[1]);
        case "setComplete" -> {
          done.set(i, a.length == 1 || (boolean) a[1]);
          yield null;
        }
        case "toString" -> "Synthetic series";
        default -> throw new AssertionError("Unexpected DataSeries call " + method);
      };
    }

    Map<Object, Object> values(int i) {
      return outputs.computeIfAbsent(i, index -> new HashMap<>());
    }
    double value(int i, Object key) {
      Object v = values(i).get(key);
      return v == null ? Double.NaN : ((Number) v).doubleValue();
    }
    void load() { study.onNewDataSeries(context); }
    void update() { study.onDataSeriesUpdated(context); }
    void close() { study.onBarClose(context); }
    void setting(String key, Object value) { study.getSettings().set(key, value); }
    void enable() { setting("alerts", true); }
    void apply() { study.onSettingsUpdated(context); }
    int figures() { return study.getFigures().size(); }
    void expectMarker(int index, Side side) {
      check(figures() == 1, "Exactly one marker");
      var marker = (Marker) study.getFigures().get(0);
      boolean up = side == Side.BULLISH;
      check(marker.getTime() == time(index), "Marker is on turn bar");
      near(up ? rows.get(index).low() : rows.get(index).high(), marker.getValue(), "Marker price");
      check(marker.getPosition() == (up ? Enums.Position.BOTTOM : Enums.Position.TOP), "Marker edge");
      check(marker.getType() == Enums.MarkerType.TRIANGLE, "Triangle marker");
      String popup = marker.getPopupMessage(0, 0, null);
      check(popup.contains(up ? "Bullish" : "Bearish") && popup.contains("RSI")
            && popup.contains("%K"), "Marker hover detail");
    }
  }

  public static void main(String[] args) throws Exception {
    var origin = RsiStochasticPullback.class.getProtectionDomain().getCodeSource().getLocation();
    check(Path.of(origin.toURI()).toRealPath().equals(Path.of(args[0]).toRealPath()), "Run shipped JAR");
    for (String name : List.of("bullish", "bearish")) {
      var rows = fixture(name);
      history(rows);
      streaming(rows);
      suppression(rows);
    }
    var bull = fixture("bullish");
    editsAndRewind(bull);
    copyAndCatchUp(bull);
    System.out.println("Study passed • " + count + " checks on SDK callbacks, markers and signals");
  }

  private static long time(int index) { return 1_700_000_000_000L + 60_000L * index; }

  private static void history(List<Row> rows) {
    Chart chart = new Chart(rows);
    chart.enable();
    chart.load();
    int last = rows.size() - 1;
    Side side = rows.get(last).side();
    chart.expectMarker(last, side);
    for (int i = 0; i <= last; i++) {
      Row row = rows.get(i);
      check(chart.done.get(i), "Closed bar complete " + i);
      near(row.rsi(), chart.value(i, Values.RSI), "Cursor RSI");
      near(row.k(), chart.value(i, Values.K), "Cursor K");
      near(row.d(), chart.value(i, Values.D), "Cursor D");
      check(chart.values(i).get(Values.BULLISH).equals(row.side() == Side.BULLISH), "Bull export");
      check(chart.values(i).get(Values.BEARISH).equals(row.side() == Side.BEARISH), "Bear export");
    }
    near(side == Side.BULLISH ? 1 : -1, chart.value(last, Values.TREND), "Trend export");
    chart.update();
    chart.close();
    chart.study.recalculate(chart.context);
    chart.study.clearState();
    chart.load();
    chart.close();
    chart.expectMarker(last, side);
    check(chart.events.isEmpty(), "No alert for history or duplicate close after reload");
  }

  private static void streaming(List<Row> rows) {
    Chart chart = new Chart(rows);
    int last = rows.size() - 1;
    Row turn = rows.get(last);
    chart.enable();
    chart.closed = chart.size = 20;
    chart.load();
    for (int i = 20; i <= last; i++) {
      chart.size++;
      chart.update();
      chart.study.onBarOpen(chart.context);
      chart.study.onBarUpdate(chart.context);
      chart.close();
      check(chart.figures() == 0 && chart.events.isEmpty(), "No intrabar output at " + i);
      check(!chart.done.get(i) && chart.values(i).isEmpty(), "No data on open bar");
      chart.closed++;
      chart.close();
      near(rows.get(i).rsi(), chart.value(i, Values.RSI), "Streaming RSI");
      near(rows.get(i).k(), chart.value(i, Values.K), "Streaming K");
      near(rows.get(i).d(), chart.value(i, Values.D), "Streaming D");
    }
    chart.expectMarker(last, turn.side());
    chart.close();
    chart.close();
    chart.update();
    chart.apply();
    chart.study.recalculate(chart.context);
    chart.load();
    chart.close();
    chart.expectMarker(last, turn.side());
    check(chart.events.size() == 1, "One event after repeated close and reload");
    Event event = chart.events.get(0);
    check(event.index == last && event.key == turn.side(), "Signal bar and direction");
    near(turn.close(), ((Number) event.price).doubleValue(), "Signal close");
    check(event.message.contains("on turn"), "Signal identifies timing");
  }

  private static void suppression(List<Row> rows) {
    for (String mode : List.of("default", "loading", "replay", "past", "disabled", "triggered")) {
      Chart chart = new Chart(rows);
      if (!mode.equals("default")) chart.enable();
      chart.closed--;
      chart.load();
      chart.loading = mode.equals("loading");
      chart.replay = mode.equals("replay");
      chart.latest = !mode.equals("past");
      chart.enabled = !mode.equals("disabled");
      chart.alreadyTriggered = mode.equals("triggered");
      chart.closed++;
      chart.close();
      chart.loading = chart.replay = chart.alreadyTriggered = false;
      chart.latest = chart.enabled = true;
      chart.enable();
      chart.close();
      chart.expectMarker(rows.size() - 1, rows.getLast().side());
      check(chart.events.isEmpty(), "Signal suppressed in " + mode);
    }
    Chart hidden = new Chart(rows);
    hidden.enable();
    String key = rows.getLast().side() == Side.BULLISH ? "bull" : "bear";
    hidden.setting(key, hidden.study.getSettings().getMarker(key).clone().enabled(false));
    hidden.closed--;
    hidden.load();
    hidden.closed++;
    hidden.close();
    check(hidden.figures() == 0 && hidden.events.size() == 1, "Marker and alert independent");
  }

  private static void copyAndCatchUp(List<Row> rows) {
    Chart chart = new Chart(rows);
    chart.enable();
    chart.closed--;
    chart.load();
    var copy = chart.study.clone();
    check(copy != null && copy != chart.study, "Independent study copy");
    chart.closed++;
    copy.onBarClose(chart.context);
    check(copy.getFigures().size() == 1 && chart.figures() == 0, "Copy draws independently");
    check(chart.events.isEmpty(), "Unprimed copy stays silent");
    chart.close();
    chart.expectMarker(68, Side.BULLISH);
    check(chart.events.size() == 1, "Original engine unaffected by copy");

    Chart gap = new Chart(rows);
    gap.enable();
    gap.closed = gap.size = 40;
    gap.load();
    gap.closed = gap.size = rows.size();
    gap.close();
    gap.expectMarker(68, Side.BULLISH);
    check(gap.events.isEmpty(), "Multi-bar catch-up cannot send old signals");
  }

  private static void editsAndRewind(List<Row> rows) {
    Chart chart = new Chart(rows);
    chart.enable();
    chart.load();
    chart.setting("trend", "DOWN");
    chart.apply();
    check(chart.figures() == 0 && Boolean.FALSE.equals(chart.values(68).get(Values.BULLISH)),
          "Manual veto clears marker and export");
    chart.setting("trend", "UP");
    chart.apply();
    chart.expectMarker(68, Side.BULLISH);
    chart.setting("line", "D");
    chart.setting("oversold", 15);
    chart.apply();
    check(chart.figures() == 0 && chart.study.getMinBars() == 24, "D versus K selection");
    chart.setting("line", "K");
    chart.apply();
    chart.expectMarker(68, Side.BULLISH);
    chart.setting("trend", "TRIO");
    chart.apply();
    check(chart.study.getMinBars() == 31, "Trend option updates history");
    chart.setting("trend", "AUTO");
    chart.apply();
    chart.closed--;
    chart.update();
    check(chart.figures() == 0 && !chart.done.get(68) && Double.isNaN(chart.value(68, Values.K)),
          "Reopening last bar removes previous output");
    chart.closed++;
    chart.close();
    chart.expectMarker(68, Side.BULLISH);
    chart.closed = chart.size = 60;
    chart.update();
    check(chart.figures() == 0, "Rewind removed future marker");
    chart.closed = chart.size = 69;
    chart.close();
    chart.expectMarker(68, Side.BULLISH);
    chart.gap = 65;
    chart.update();
    check(chart.figures() == 0 && Double.isNaN(chart.value(68, Values.RSI)), "Gap restarts RSI");
    chart.gap = -1;
    chart.update();
    chart.expectMarker(68, Side.BULLISH);
    chart.rows.add(0, new Row(0, 99, 100.25f, 98.75f, 100, 0, 0, 0, Side.NONE));
    chart.closed = ++chart.size;
    chart.load();
    chart.expectMarker(69, Side.BULLISH);
    chart.size = chart.closed = 0;
    chart.load();
    chart.close();
    check(chart.figures() == 0 && chart.events.isEmpty(), "No alert on edits, rewind or new history");
  }
}
