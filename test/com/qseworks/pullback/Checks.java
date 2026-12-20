package com.qseworks.pullback;

import static com.qseworks.pullback.PullbackEngine.Side;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

final class Checks {
  static int count;
  private Checks() {}

  static void check(boolean condition, String description) {
    count++;
    if (!condition) throw new AssertionError(description);
  }

  static void near(double expected, double actual, String description) {
    check(Double.isNaN(expected) ? Double.isNaN(actual) : Math.abs(expected - actual) <= 1e-8,
          description + " expected " + expected + " got " + actual);
  }

  record Row(int bar, float open, float high, float low, float close,
             double rsi, double k, double d, Side side) {
    static Row parse(String line) {
      String[] v = line.split(",", -1);
      return new Row(Integer.parseInt(v[0]), Float.parseFloat(v[1]), Float.parseFloat(v[2]),
          Float.parseFloat(v[3]), Float.parseFloat(v[4]), number(v[5]), number(v[6]),
          number(v[7]), Side.valueOf(v[8]));
    }
    private static double number(String text) {
      return text.isEmpty() ? Double.NaN : Double.parseDouble(text);
    }
  }

  static List<Row> fixture(String name) throws Exception {
    var rows = Files.readAllLines(Path.of("fixtures", name + ".csv")).stream()
        .skip(1).map(Row::parse).toList();
    check(rows.size() == 69, "Fixture length");
    return rows;
  }
}
