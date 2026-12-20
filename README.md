# RSI + Stochastic Pullback

A **MotiveWave price overlay** for reviewing countertrend moves. A teal triangle below a completed bar flags a bullish RSI turn near an oversold Stochastic. A coral triangle above a bar flags the bearish counterpart. Hover over a marker for the RSI turn, the Stochastic reading and its timing. These are watch candidates. The study has no order or account logic.

## Import and try it in five minutes

1. On a disposable chart in a Java 25 compatible version of MotiveWave, choose **Study → All Studies → Import** and select **`dist/RSIStochasticPullback.jar`** or the separately downloaded JAR. Search for **RSI + Stochastic Pullback** or open **Study → QSE Works**. See [MotiveWave’s import instructions](https://docs.motivewave.com/knowledge-base/study/add-a-custom-study).
2. Start with several hundred standard, time-based candles. Leave alerts off. Check the last completed candle and scroll back. The study draws markers on price. Its RSI, smoothed %K, %D, trend (+1, 0, −1) and two pullback flags are available in cursor data.
3. Find a triangle. Hover and compare with the prior two bars. For a teal marker, RSI must have fallen into 40–50 on the preceding bar and then risen. %K must be at or below 20 on the turn or preceding bar. For coral, look for a rise into 50–60 followed by a drop and %K at or above 80. The marker belongs on the bar that proves the turn.
4. On the **Pullback** tab choose **Manual downtrend**. All bullish markers should disappear. Choose **Manual uptrend** to see only bullish candidates. If examples are scarce, temporarily set the floor to 30, ceiling to 70, extremes to 40 and 60, and **Bars including turn** to 3. Restore the defaults after this check.
5. Step through that section in replay. The forming bar should stay unmarked. After a qualifying close, reload with the same history and settings and check for a single marker at that time. Replay and reload stay silent.

**Optional live alerts.** Under **Periods & display**, switch on **Enable live close signals**. In MotiveWave’s **Signals** tab enable each desired direction and choose how to receive it. Each marker can be hidden independently of signals. This study emits at most one event per new start time on a sequential, latest-bar close callback. It suppresses initial loads, bulk catch-up, settings edits, replay, historical views and repeated callbacks. Distinct bars sharing one start time can share this alert limit.

## Kennedy’s pattern and the choices in this study

In Jeffrey Kennedy’s *RSI/Stochastic Combo* (21 Dec 2017) and *My 3 Favorite Trade Setups* (17 Jan 2018), an uptrend provides the context for RSI support around 40–50 with Stochastic near oversold. In a downtrend the corresponding pair is RSI resistance around 50–60 with Stochastic near overbought. His lessons allow some latitude around these zones.

The Combo transcript specifies RSI 14 and Stochastic 13/8/5. *Technical Pages – RSI/Stochastic* (20 Feb 2018) confirms the Stochastic settings and describes three moving averages. *Taking Another Look at My RSI/Stochastic Page* (3 Aug 2021) discusses the conventional 20/80 extremes. *Stochastic Basics* (13 May 2014) describes two smoothing stages in a 14/3/3 example. The exact assignment of the unequal 8 and 5 and the averaging method remain implementation choices.

### Mechanical rules

Let **t** be the latest completed bar, **p** the preceding bar and **q** the bar before p.

| Condition | Bullish | Bearish |
| --- | --- | --- |
| Trend at p | Up | Down |
| RSI turn | RSI(q) > RSI(p) < RSI(t) | RSI(q) < RSI(p) > RSI(t) |
| RSI(p) | 40 through 50 | 50 through 60 |
| Smoothed %K | ≤ 20 at t or p | ≥ 80 at t or p |
| Marker | Below low of t | Above high of t |

- All rows must agree. Zone boundaries count, equal consecutive RSI readings fail the strict turn. Only the completed turn is marked. There is no early setup marker or backdating. A candle pattern, a %K/%D cross, divergence and a moving-average cross are all separate considerations. See *Moving Averages, RSI, and Stochastic – Part 3* (1 Aug 2019).
- **SMA slope** is the default trend proxy. Compare the 50-close simple moving average at p with its value five bars earlier. A rise selects up, a fall selects down and equality vetoes both. The length and spacing are adjustable.
- **5 EMA and 10 SMA vs 30 SMA** requires both shorter averages above the 30 SMA at p for up, or both below for down. Equality or disagreement vetoes both. Seed the EMA with five closes, then use weight 1/3. This optional rule mirrors a trend example in *RSI/Stochastic Combination* (11 Apr 2019). **Manual** applies one chosen direction to the entire visible history and bypasses the average filter.
- **Measure** selects %K (default) or %D. **Bars including turn** checks t and up to the preceding N−1 closed bars. The most recent qualifying value wins. A value arriving later cannot qualify an earlier turn. Adjust the RSI floor, ceiling and Stochastic limits to change the tolerance.

### Calculations and missing data

- **Wilder RSI** uses close changes. Seed average gain and average loss with the simple means of the first 14 positive and negative parts, counting zeroes. Update each as `(13 × previous average + current part) / 14`. RSI is `100 × average gain / (average gain + average loss)`. No losses gives 100, no gains gives 0, and both zero gives 50.
- **Stochastic** uses the highest high H and lowest low L of 13 bars including the current bar. Raw %K is `100 × (close − L) / (H − L)`. Smoothed %K is an 8-bar simple mean of raw %K. %D is a 5-bar simple mean of smoothed %K. Each period is adjustable. A zero range breaks the smoothing and alignment windows until fresh readings exist.
- On continuous valid data, the first default RSI, %K and %D appear on bars 15, 20 and 24. The first possible default marker is bar 56. Comparisons use unrounded values. Non-finite high, low or close, a close outside the range or an incomplete interior bar restarts warm-up. Session boundaries alone do not reset the study. Earlier history or revised prices can change the Wilder seed and subsequent results.

## Reproduce the examples

The two CSVs in `fixtures/` contain fictional bars and expected values for the tests. Row numbers start at one. Both examples produce exactly one marker at **bar 69** with the default settings.

| Example | RSI at 68 → 69 | %K at 69 | %D at 69 | Marker price |
| --- | --- | --- | --- | --- |
| Bullish | 41.09 → 45.30 | 5.27 | 17.38 | 142.75 low |
| Bearish | 58.91 → 54.70 | 94.73 | 82.62 | 157.25 high |

From the source directory with Bash, JDK 25 or newer and the local MotiveWave SDK, run the following commands.

```sh
./build.sh           # Build and run all headless tests against the packaged JAR
./build.sh jar       # Build only, for machines with just the SDK
./build.sh bundle    # Test and produce the JAR and clean source/test ZIP in dist/
```

Set `JAVA_HOME` to select a JDK. `MW_HOME` defaults to `/Applications/MotiveWave.app/Contents`. Override `MW_SDK` for a separate `mwave_sdk.jar` and `MW_RUNTIME` for the desktop Java and JavaFX classpath used in tests. Building never deploys to an extensions folder. The archives exclude vendor binaries and lesson material.

**Verification scope.** The packaged class and descriptors load with the installed SDK. Tests cover hand-calculated oscillators, both CSVs, warm-up, validity, timing, trend vetoes, chart copies, settings, marker placement and signal dispatch. The callback harness uses synthetic data services and an SDK `SettingsBase` bridge for the desktop theme. Actual desktop import, chart rendering, native indicator parity and live alert delivery remain unverified. No performance or profitability testing was performed.

[SDK guide](https://www.motivewave.com/sdk/MotiveWave_SDK_Programming_Guide.md) · [Study lifecycle](https://www.motivewave.com/sdk/api/study.md) · [Setting descriptors](https://www.motivewave.com/sdk/api/common.desc.md) · [Drawing markers](https://www.motivewave.com/sdk/api/draw.md) · [Data and signals](https://www.motivewave.com/sdk/api/common.md)
