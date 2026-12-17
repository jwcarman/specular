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

import java.lang.reflect.Type;
import java.lang.reflect.WildcardType;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/** Structural equality between references, whatever {@link Type} implementations they hold. */
@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
class TypeRefEqualityTest {

  static class Outer<X> {
    class Inner {}
  }

  static Outer<String>.Inner stringInner;
  static Outer<Integer>.Inner integerInner;
  static Map.Entry<String, String> entry;

  private static TypeRef<?> field(String name) throws NoSuchFieldException {
    return TypeRef.of(TypeRefEqualityTest.class.getDeclaredField(name).getGenericType());
  }

  private static TypeRef<?> argumentOf(TypeRef<?> list) {
    return list.typeArguments().get(0);
  }

  @Nested
  class Parameterized_types {

    @Test
    void differ_when_their_owners_differ() throws NoSuchFieldException {
      assertThat(field("stringInner")).isNotEqualTo(field("integerInner"));
    }

    @Test
    void differ_when_only_one_has_an_owner() throws NoSuchFieldException {
      TypeRef<?> ownerless =
          TypeRef.of(
              new SyntheticParameterizedType(
                  null, Map.Entry.class, new Type[] {String.class, String.class}));

      assertThat(ownerless).isNotEqualTo(field("entry"));
      assertThat(field("entry")).isNotEqualTo(ownerless);
    }
  }

  @Nested
  class Generic_arrays {

    @Test
    void differ_when_their_components_differ() {
      TypeRef<?> strings = new TypeRef<List<String>[]>() {};
      TypeRef<?> integers = new TypeRef<List<Integer>[]>() {};

      assertThat(strings).isNotEqualTo(integers);
    }

    @Test
    void never_equal_a_class() {
      TypeRef<?> generic = new TypeRef<List<String>[]>() {};
      TypeRef<?> erased = TypeRef.of(List[].class);

      assertThat(generic).isNotEqualTo(erased);
    }
  }

  @Nested
  class Wildcards {

    @Test
    void differ_when_their_upper_bounds_differ() {
      assertThat(argumentOf(new TypeRef<List<? extends Number>>() {}))
          .isNotEqualTo(argumentOf(new TypeRef<List<? extends Integer>>() {}));
    }

    @Test
    void differ_when_their_lower_bounds_differ() {
      assertThat(argumentOf(new TypeRef<List<? super Integer>>() {}))
          .isNotEqualTo(argumentOf(new TypeRef<List<? super Number>>() {}));
    }

    @Test
    void differ_when_one_has_more_upper_bounds() {
      TypeRef<?> twoBounds = TypeRef.of(withUpperBounds(Number.class, Comparable.class));

      assertThat(twoBounds).isNotEqualTo(TypeRef.of(withUpperBounds(Number.class)));
    }

    @Test
    void with_no_upper_bound_equal_one_bounded_by_object() {
      assertThat(TypeRef.of(withUpperBounds()))
          .isEqualTo(argumentOf(new TypeRef<List<?>>() {}))
          .isNotEqualTo(argumentOf(new TypeRef<List<? extends Number>>() {}));
    }

    private static WildcardType withUpperBounds(Type... bounds) {
      return new WildcardType() {
        @Override
        public Type[] getUpperBounds() {
          return bounds.clone();
        }

        @Override
        public Type[] getLowerBounds() {
          return new Type[0];
        }
      };
    }
  }
}
