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

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Method;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.lang.reflect.WildcardType;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
class TypeRefErasureTest {

  /** Method-level type variables that no target class can resolve. */
  interface Signatures {
    <T> void unbounded(T value);

    <N extends Number> void bounded(N value);

    <C extends Comparable<C>> void recursive(C value);

    <A, B extends A> void boundedByVariable(B value);

    <T> void variableArray(T[] value);

    void parameterizedArray(List<String>[] value);

    void nestedArray(List<String>[][] value);

    void wildcards(List<? extends Number> upper, List<? super Integer> lower, List<?> unbounded);
  }

  private static Type parameter(String name, int index) {
    for (Method method : Signatures.class.getMethods()) {
      if (method.getName().equals(name)) {
        return method.getGenericParameterTypes()[index];
      }
    }
    throw new IllegalStateException("No method " + name);
  }

  private static Type argumentOf(String name, int index) {
    return ((ParameterizedType) parameter(name, index)).getActualTypeArguments()[0];
  }

  private static Class<?> erasureOf(Type type) {
    return TypeRef.of(type).erasure();
  }

  @Nested
  class Classes {

    @Test
    void erase_to_themselves() {
      assertThat(TypeRef.of(String.class).erasure()).isEqualTo(String.class);
    }

    @Test
    void include_primitives() {
      assertThat(TypeRef.of(int.class).erasure()).isEqualTo(int.class);
    }

    @Test
    void include_arrays() {
      assertThat(TypeRef.of(String[].class).erasure()).isEqualTo(String[].class);
    }
  }

  @Nested
  class Parameterized_types {

    @Test
    void erase_to_their_raw_type() {
      TypeRef<Map<String, List<Integer>>> ref = new TypeRef<>() {};

      assertThat(ref.erasure()).isEqualTo(Map.class);
    }
  }

  @Nested
  class Type_variables {

    @Test
    void erase_to_object_when_unbounded() {
      assertThat(erasureOf(parameter("unbounded", 0))).isEqualTo(Object.class);
    }

    @Test
    void erase_to_their_first_bound() {
      assertThat(erasureOf(parameter("bounded", 0))).isEqualTo(Number.class);
    }

    @Test
    void erase_a_parameterized_bound_to_its_raw_type() {
      assertThat(erasureOf(parameter("recursive", 0))).isEqualTo(Comparable.class);
    }

    @Test
    void erase_a_bound_that_is_itself_a_variable() {
      assertThat(erasureOf(parameter("boundedByVariable", 0))).isEqualTo(Object.class);
    }
  }

  @Nested
  class Generic_arrays {

    @Test
    void erase_a_variable_component() {
      assertThat(erasureOf(parameter("variableArray", 0))).isEqualTo(Object[].class);
    }

    @Test
    void erase_a_parameterized_component() {
      assertThat(erasureOf(parameter("parameterizedArray", 0))).isEqualTo(List[].class);
    }

    @Test
    void erase_every_dimension() {
      assertThat(erasureOf(parameter("nestedArray", 0))).isEqualTo(List[][].class);
    }
  }

  @Nested
  class Wildcards {

    @Test
    void erase_to_their_upper_bound() {
      assertThat(erasureOf(argumentOf("wildcards", 0))).isEqualTo(Number.class);
    }

    @Test
    void erase_to_object_when_only_lower_bounded() {
      assertThat(erasureOf(argumentOf("wildcards", 1))).isEqualTo(Object.class);
    }

    @Test
    void erase_to_object_when_unbounded() {
      assertThat(erasureOf(argumentOf("wildcards", 2))).isEqualTo(Object.class);
    }

    @Test
    void erase_to_object_when_the_upper_bound_array_is_empty() {
      WildcardType empty =
          new WildcardType() {
            @Override
            public Type[] getUpperBounds() {
              return new Type[0];
            }

            @Override
            public Type[] getLowerBounds() {
              return new Type[0];
            }
          };

      assertThat(erasureOf(empty)).isEqualTo(Object.class);
    }
  }

  @Nested
  class Unknown_type_implementations {

    @Test
    void erase_to_object() {
      Type foreign = new Type() {};

      assertThat(erasureOf(foreign)).isEqualTo(Object.class);
    }
  }
}
