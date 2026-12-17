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

import java.lang.reflect.Type;

/**
 * Assignment conversion (JLS §5.2): whether {@code T x = s;} compiles for an {@code s} of type
 * {@code S}, an unchecked warning allowed. A test holds it to javac's verdicts.
 */
final class Assignability {

  private Assignability() {}

  static boolean isAssignable(Type from, Type to) {
    if (from instanceof Class<?> source && source.isPrimitive()) {
      if (to instanceof Class<?> target && target.isPrimitive()) {
        return Primitives.widens(source, target);
      }
      // Boxing, then widening reference conversion: int to Integer, Number or Comparable<Integer>.
      return TypeBounds.isAssignableReference(Primitives.wrapper(source), to);
    }
    if (to instanceof Class<?> target && target.isPrimitive()) {
      // Unboxing, then widening primitive conversion: Integer to int or long.
      Class<?> unboxed = Primitives.primitive(TypeRef.of(from).erasure());
      return unboxed != null && Primitives.widens(unboxed, target);
    }
    return TypeBounds.isAssignableReference(from, to);
  }
}
