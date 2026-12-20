package com.motivewave.platform.sdk.common;

import java.util.Set;
import com.motivewave.platform.sdk.common.desc.SettingsDescriptor;

/**
 * Test-only bridge for the desktop theme-dependent Settings constructor.
 * Uses the installed SDK's SettingsBase for descriptors and setting access.
 * Never placed on the JAR inspection classpath ahead of the real SDK.
 */
public final class Settings extends SettingsBase {
  public Settings(SettingsDescriptor descriptor) { super(descriptor); }
  @Override public Settings clone() { return (Settings) super.clone(); }
  public boolean isBarUpdates() { return false; }
  public Set<String> getGuides() { return Set.of(); }
}
