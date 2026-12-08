package org.sebsy.cicd;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Arrange / Act / Assert, one behaviour per test — the shape the labs extend. */
class VersionTest {

  @Test
  @DisplayName("parse reads MAJOR.MINOR.PATCH")
  void parse_reads_the_three_numbers() {
    Version version = Version.parse("1.4.2");

    assertEquals(1, version.major());
    assertEquals(4, version.minor());
    assertEquals(2, version.patch());
  }

  @Test
  @DisplayName("a feature resets the patch")
  void next_minor_resets_the_patch() {
    Version next = Version.parse("1.4.2").nextMinor();

    assertEquals("1.5.0", next.toString());
  }

  @Test
  @DisplayName("versions compare number by number, not as text")
  void compare_is_numeric() {
    assertTrue(Version.parse("1.10.0").compareTo(Version.parse("1.9.0")) > 0);
  }

  @Test
  @DisplayName("a malformed version is rejected, never guessed")
  void parse_rejects_garbage() {
    assertThrows(IllegalArgumentException.class, () -> Version.parse("1.4"));
  }
}
