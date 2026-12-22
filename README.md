# RSI + Stochastic Pullback for MotiveWave

This price overlay marks a completed RSI turn when Stochastic is near an extreme and the trend agrees. Look for a **teal triangle below the low** on a bullish pullback or a **coral triangle above the high** on a bearish one. Hover over a triangle to see the RSI turn, the Stochastic reading and when it occurred.

**[Earlier v1.0.0 JAR](https://github.com/qseworks/motivewave-rsi-stochastic-pullback/releases/download/v1.0.0/RSIStochasticPullback.jar)** · [Release notes](https://github.com/qseworks/motivewave-rsi-stochastic-pullback/releases/tag/v1.0.0) · [Installation](#install-and-check-the-study) · [Build and test](#build-and-test)

![Two synthetic pullbacks with a teal triangle below the bullish turn and a coral triangle above the bearish turn on bar 69.](docs/pullbacks.png)

*The packaged study generated both markers from [synthetic bars](#reproduce-the-examples). The preview shows bars 45–69. The captions and highlighted columns explain the examples.*

## Install and check the study

1. Use the supplied **`RSIStochasticPullback.jar`** or [build it locally](#build-and-test). The linked v1.0.0 release predates the menu change. The study requires a Java 25 compatible version of MotiveWave. The JAR is the only file needed for installation.
2. In MotiveWave, open **Study → All Studies → Import** and select the JAR. On the chart, select **Study → qseworks → RSI + Stochastic Pullback**. You can also search by name. [MotiveWave’s import instructions](https://docs.motivewave.com/knowledge-base/study/add-a-custom-study)
3. Start with several hundred standard time-based candles. Leave alerts off. Look for the study name on the price chart. Cursor data includes RSI, smoothed %K, %D, trend (+1, 0, −1) and both pullback flags.
4. Hover over a marker. Compare its bar with the preceding two bars using the [mechanical rules](#mechanical-rules). Step through that section in replay. The forming bar should stay unmarked. Reload the same history with the same settings and check for a single marker at that time.

### The study name appears but there are no triangles

This study draws only qualifying turns on the price chart. It has no separate oscillator panel. A valid chart can have **zero matches**, especially on a longer timeframe. The first possible default marker is on the 56th closed bar.

On a temporary chart, check that the markers are enabled under **Periods & display**. Load more history or try another timeframe. To inspect one direction, select **Manual uptrend** or **Manual downtrend** under **Pullback**. For a display check, you can temporarily widen the RSI zones to 30–50 and 50–70, set the Stochastic thresholds to 40 and 60, and set **Bars including turn** to 3. These settings change which bars qualify. Restore the defaults after checking.

### Optional live alerts

Under **Periods & display**, turn on **Enable live close signals**. In MotiveWave’s **Signals** tab, enable the desired directions and choose how to receive them. Hiding a marker leaves its alert setting unchanged.

The study emits at most one event per new bar start time on a sequential close at the latest bar. It suppresses initial loads, bulk catch-up, settings edits, replay, historical views and duplicate close callbacks. Distinct bars sharing one start time can share this alert limit. The study places no orders and has no account logic.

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

- All rows must agree. Zone boundaries count. Equal consecutive RSI readings fail the strict turn. Only the completed turn is marked. There is no early setup marker or backdating. A candle pattern, a %K/%D cross, divergence and a moving-average cross are all separate considerations. See *Moving Averages, RSI, and Stochastic – Part 3* (1 Aug 2019).
- **SMA slope** is the default trend proxy. Compare the 50-close simple moving average at p with its value five bars earlier. A rise selects up, a fall selects down and equality vetoes both. The length and spacing are adjustable.
- **5 EMA and 10 SMA vs 30 SMA** requires both shorter averages above the 30 SMA at p for up, or both below for down. Equality or disagreement vetoes both. Seed the EMA with five closes, then use weight 1/3. This optional rule mirrors a trend example in *RSI/Stochastic Combination* (11 Apr 2019). **Manual** applies one chosen direction to the entire visible history and bypasses the average filter.
- **Measure** selects %K (default) or %D. **Bars including turn** checks t and up to the preceding N−1 closed bars. The most recent qualifying value wins. A value arriving later cannot qualify an earlier turn. Adjust the RSI floor, ceiling and Stochastic limits to change the tolerance.

### Calculations and missing data

- **Wilder RSI** uses close changes. Seed average gain and average loss with the simple means of the first 14 positive and negative parts, counting zeroes. Update each as `(13 × previous average + current part) / 14`. RSI is `100 × average gain / (average gain + average loss)`. No losses gives 100, no gains gives 0, and both zero gives 50.
- **Stochastic** uses the highest high H and lowest low L of 13 bars including the current bar. Raw %K is `100 × (close − L) / (H − L)`. Smoothed %K is an 8-bar simple mean of raw %K. %D is a 5-bar simple mean of smoothed %K. Each period is adjustable. A zero range breaks the smoothing and alignment windows until fresh readings exist.
- On continuous valid data, the first default RSI, %K and %D appear on bars 15, 20 and 24. The first possible default marker is bar 56. Comparisons use unrounded values. Non-finite high, low or close, a close outside the range or an incomplete interior bar restarts warm-up. Session boundaries alone do not reset the study. Earlier history or revised prices can change the Wilder seed and subsequent results.

## Reproduce the examples

The [bullish](fixtures/bullish.csv) and [bearish](fixtures/bearish.csv) CSVs contain fictional bars and expected values for the tests. Row numbers start at one. Both examples produce exactly one marker at **bar 69** with the default settings.

| Example | RSI at 68 → 69 | %K at 69 | %D at 69 | Marker price |
| --- | --- | --- | --- | --- |
| Bullish | 41.09 → 45.30 | 5.27 | 17.38 | 142.75 low |
| Bearish | 58.91 → 54.70 | 94.73 | 82.62 | 157.25 high |

## Build and test

Use Bash, JDK 25 or newer and a local MotiveWave SDK. Run one of these commands from the repository root.

```sh
./build.sh           # Build and run all headless tests against the packaged JAR
./build.sh jar       # Build only, for machines with just the SDK
./build.sh bundle    # Test and produce the JAR and clean source/test ZIP in dist/
```

Set `JAVA_HOME` to select a JDK. `MW_HOME` defaults to `/Applications/MotiveWave.app/Contents`. Override `MW_SDK` for a separate `mwave_sdk.jar` and `MW_RUNTIME` for the desktop Java and JavaFX classpath used in tests. Building never deploys to an extensions folder. The archives exclude vendor binaries and lesson material.

### Verification

The v1.0.0 JAR loaded in MotiveWave and displayed both marker directions on desktop charts. The current JAR passed the `qseworks` menu check, 1,102 calculation checks and 1,528 SDK callback checks. These cover the oscillator examples, timing, warm-up, missing data, trend filters, chart copies, marker placement, replay and signal dispatch. The callback harness uses synthetic data services and an SDK `SettingsBase` bridge for the desktop theme.

Live notification delivery and exact agreement with built-in oscillator implementations remain unverified. The markers flag candidates for review. No trading performance was measured.

**SHA-256 for the current `qseworks` JAR**

```text
b73aa82397597fcaa7181e4e07510e92405d728049902da8bac000b105a56fcb
```

**SHA-256 for the v1.0.0 JAR**

```text
11467f332bc4d7e86fb1d41ecde8bb97355ffefa42903751b847145d7a95c11c
```

## MotiveWave documentation


[SDK guide](https://www.motivewave.com/sdk/MotiveWave_SDK_Programming_Guide.md) · [Study lifecycle](https://www.motivewave.com/sdk/api/study.md) · [Setting descriptors](https://www.motivewave.com/sdk/api/common.desc.md) · [Drawing markers](https://www.motivewave.com/sdk/api/draw.md) · [Data and signals](https://www.motivewave.com/sdk/api/common.md)
