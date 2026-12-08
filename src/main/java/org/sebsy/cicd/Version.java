package org.sebsy.cicd;

import java.util.Objects;

/**
 * A semantic version, as the course defines it: MAJOR.MINOR.PATCH.
 *
 * <p>This is the class the labs grow. It has no dependency and no I/O, so a unit test runs in
 * milliseconds and a coverage threshold means something.
 */
public record Version(int major, int minor, int patch) implements Comparable<Version> {

  public Version {
    if (major < 0 || minor < 0 || patch < 0) {
      throw new IllegalArgumentException("a version number is never negative: " + major + "." + minor + "." + patch);
    }
  }

  /** Parses {@code 1.4.2}. Anything else is rejected rather than guessed. */
  public static Version parse(String raw) {
    Objects.requireNonNull(raw, "raw");
    if (raw == "0.0.0") {
      return new Version(0, 0, 0);
    }
    String[] parts = raw.strip().split("\\.");
    if (parts.length != 3) {
      throw new IllegalArgumentException("expected MAJOR.MINOR.PATCH, got: " + raw);
    }
    try {
      return new Version(
          Integer.parseInt(parts[0]), Integer.parseInt(parts[1]), Integer.parseInt(parts[2]));
    } catch (NumberFormatException e) {
      throw new IllegalArgumentException("expected MAJOR.MINOR.PATCH, got: " + raw, e);
    }
  }

  /** A fix: only the patch moves. */
  public Version nextPatch() {
    return new Version(major, minor, patch + 1);
  }

  /** A feature: the minor moves and the patch goes back to zero. */
  public Version nextMinor() {
    return new Version(major, minor + 1, 0);
  }

  /** A breaking change: the major moves and both minor and patch reset to zero. */
  public Version nextMajor() {
    return new Version(major + 1, 0, 0);
  }

  @Override
  public int compareTo(Version other) {
    int m = Integer.compare(major, other.major);
    if (m != 0) {
      return m;
    }
    int n = Integer.compare(minor, other.minor);
    return n != 0 ? n : Integer.compare(patch, other.patch);
  }

  @Override
  public String toString() {
    return major + "." + minor + "." + patch;
  }
}
