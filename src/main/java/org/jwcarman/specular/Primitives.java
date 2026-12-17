/*
 * Copyright © 2026 James Carman
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.jwcarman.specular;

import java.util.Map;
import java.util.Set;

/** The primitive types, their wrappers, and which primitives widen to which (JLS §5.1.2). */
final class Primitives {

  private static final Map<Class<?>, Class<?>> WRAPPERS =
      Map.of(
          boolean.class, Boolean.class,
          byte.class, Byte.class,
          char.class, Character.class,
          short.class, Short.class,
          int.class, Integer.class,
          long.class, Long.class,
          float.class, Float.class,
          double.class, Double.class,
          void.class, Void.class);

  private static final Map<Class<?>, Class<?>> PRIMITIVES =
      Map.of(
          Boolean.class, boolean.class,
          Byte.class, byte.class,
          Character.class, char.class,
          Short.class, short.class,
          Integer.class, int.class,
          Long.class, long.class,
          Float.class, float.class,
          Double.class, double.class,
          Void.class, void.class);

  private static final Map<Class<?>, Set<Class<?>>> WIDENINGS =
      Map.of(
          byte.class, Set.of(short.class, int.class, long.class, float.class, double.class),
          short.class, Set.of(int.class, long.class, float.class, double.class),
          char.class, Set.of(int.class, long.class, float.class, double.class),
          int.class, Set.of(long.class, float.class, double.class),
          long.class, Set.of(float.class, double.class),
          float.class, Set.of(double.class));

  private Primitives() {}

  /** The wrapper of a primitive ({@code Void} for {@code void}); {@code null} for anything else. */
  static Class<?> wrapper(Class<?> primitive) {
    return WRAPPERS.get(primitive);
  }

  /**
   * The primitive a wrapper holds ({@code void} for {@code Void}); {@code null} for anything else.
   */
  static Class<?> primitive(Class<?> wrapper) {
    return PRIMITIVES.get(wrapper);
  }

  /** Whether {@code from} converts to {@code to} by identity or widening primitive conversion. */
  static boolean widens(Class<?> from, Class<?> to) {
    return from.equals(to) || WIDENINGS.getOrDefault(from, Set.of()).contains(to);
  }
}
