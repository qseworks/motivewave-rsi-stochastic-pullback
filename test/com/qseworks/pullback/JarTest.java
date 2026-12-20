package com.qseworks.pullback;

import java.io.DataInputStream;
import java.nio.file.Path;
import java.util.jar.JarFile;
import com.motivewave.platform.sdk.study.Study;
import com.motivewave.platform.sdk.study.StudyHeader;

import static com.qseworks.pullback.PullbackEngine.Side.*;

/** Runs with the installed SDK first and no substitute for its Settings class. */
public final class JarTest {
  public static void main(String[] args) throws Exception {
    Path jar = Path.of(args[0]).toRealPath();
    int classes = 0, studies = 0;
    try (var file = new JarFile(jar.toFile())) {
      for (var entry : file.stream().toList()) {
        if (entry.isDirectory()) continue;
        String path = entry.getName();
        require(path.matches("com/qseworks/pullback/(PullbackEngine|RsiStochasticPullback)(\\$\\w+)?\\.class"),
                "Unexpected JAR payload " + path);
        try (var input = new DataInputStream(file.getInputStream(entry))) {
          require(input.readInt() == 0xcafebabe && input.readUnsignedShort() == 0
                  && input.readUnsignedShort() == 69, "Expected Java 25 class " + path);
        }
        Class<?> type = Class.forName(path.substring(0, path.length() - 6).replace('/', '.'));
        require(Path.of(type.getProtectionDomain().getCodeSource().getLocation().toURI()).toRealPath().equals(jar),
                "Class did not load from packaged JAR");
        classes++;
        StudyHeader header = type.getAnnotation(StudyHeader.class);
        if (header == null) continue;
        studies++;
        require(Study.class.isAssignableFrom(type) && !header.strategy() && header.overlay()
                && header.signals() && !header.supportsBarUpdates(), "Study flags");
        require(header.name().equals("RSI + Stochastic Pullback")
                && header.id().equals("QSE_RSI_STOCHASTIC_PULLBACK")
                && header.menu().equals("QSE Works"), "Study identity");
        Study study = (Study) type.getConstructor().newInstance();
        study.initialize(null);
        var descriptor = study.getSettingsDescriptor();
        var runtime = study.getRuntimeDescriptor();
        require(descriptor.getTabs().size() == 2, "Settings tabs");
        require(Boolean.FALSE.equals(descriptor.getDefaultValue("alerts")), "Alerts off by default");
        require(runtime.getSignals().size() == 2 && runtime.getSignal(BULLISH) != null
                && runtime.getSignal(BEARISH) != null, "Signal keys");
        require(runtime.getExportedValues().size() == 6, "Cursor outputs");
        require(study.getMinBars() == 56, "Default history");
      }
    }
    require(studies == 1, "Expected one study");
    System.out.println("JAR passed • " + classes + " Java 25 classes, one study, six exports, two signal keys");
  }

  private static void require(boolean ok, String message) {
    if (!ok) throw new AssertionError(message);
  }
}
