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
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.lang.reflect.Field;
import java.lang.reflect.Type;
import java.lang.reflect.WildcardType;
import java.time.DayOfWeek;
import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
class TypeRefInspectionTest {

  static class Holder<N extends Number> {
    List<String> names;
    N number;
    List<? extends Number> upper;
    List<? super Integer> lower;
    List<?> unbounded;
  }

  static class Plain {
    class Member {}
  }

  static class Outer<T> {
    class Inner {}

    static class Nested {}
  }

  private static TypeRef<?> field(String name) throws NoSuchFieldException {
    return TypeRef.fieldType(Holder.class.getDeclaredField(name));
  }

  private static TypeRef<?> argumentOf(String name) throws NoSuchFieldException {
    return field(name).typeArguments().get(0);
  }

  @Nested
  class Projecting_a_reference_of_unknown_type {

    @Test
    void reaches_a_supertype() throws NoSuchFieldException {
      Field names = Holder.class.getDeclaredField("names");

      assertThat(TypeRef.fieldType(names).supertype(Collection.class))
          .isEqualTo(new TypeRef<Collection<String>>() {});
    }

    @Test
    void reaches_a_type_argument() throws NoSuchFieldException {
      Field names = Holder.class.getDeclaredField("names");

      assertThat(TypeRef.fieldType(names).typeArgument(Collection.class, 0))
          .contains(TypeRef.of(String.class));
    }

    @Test
    void answers_empty_for_a_class_it_does_not_extend() throws NoSuchFieldException {
      Field names = Holder.class.getDeclaredField("names");

      assertThat(TypeRef.fieldType(names).typeArgument(Map.class, 0)).isEmpty();
    }

    @Test
    void rejects_a_class_it_does_not_extend() throws NoSuchFieldException {
      TypeRef<?> names = TypeRef.fieldType(Holder.class.getDeclaredField("names"));

      assertThatThrownBy(() -> names.supertype(Map.class))
          .isInstanceOf(IllegalArgumentException.class)
          .hasMessageContaining("not a subtype");
    }
  }

  @Nested
  class Shape_checks {

    @Test
    void recognise_an_array() {
      assertThat(TypeRef.of(String[].class).isArray()).isTrue();
      assertThat(new TypeRef<List<String>[]>() {}.isArray()).isTrue();
      assertThat(TypeRef.of(String.class).isArray()).isFalse();
    }

    @Test
    void recognise_a_primitive() {
      assertThat(TypeRef.of(int.class).isPrimitive()).isTrue();
      assertThat(TypeRef.of(Integer.class).isPrimitive()).isFalse();
      assertThat(new TypeRef<List<String>>() {}.isPrimitive()).isFalse();
    }

    @Test
    void recognise_a_parameterized_type() {
      assertThat(new TypeRef<List<String>>() {}.isParameterized()).isTrue();
      assertThat(TypeRef.of(List.class).isParameterized()).isFalse();
    }

    @Test
    void recognise_a_wildcard() throws NoSuchFieldException {
      assertThat(argumentOf("unbounded").isWildcard()).isTrue();
      assertThat(TypeRef.of(String.class).isWildcard()).isFalse();
    }

    @Test
    void recognise_a_type_variable() throws NoSuchFieldException {
      assertThat(field("number").isTypeVariable()).isTrue();
      assertThat(TypeRef.of(String.class).isTypeVariable()).isFalse();
    }

    @Test
    void recognise_a_raw_type() {
      assertThat(TypeRef.of(List.class).isRaw()).isTrue();
      assertThat(TypeRef.of(Outer.Inner.class).isRaw()).isTrue();
      assertThat(TypeRef.of(Outer.Nested.class).isRaw()).isFalse();
      assertThat(TypeRef.of(String.class).isRaw()).isFalse();
      assertThat(new TypeRef<List<String>>() {}.isRaw()).isFalse();
    }

    @Test
    void not_count_an_inner_class_of_a_non_generic_class_as_raw() {
      assertThat(TypeRef.of(Plain.Member.class).isRaw()).isFalse();
    }

    @Test
    void recognise_an_array_of_a_raw_type_as_raw() {
      assertThat(TypeRef.of(List[].class).isRaw()).isTrue();
      assertThat(TypeRef.of(List[][].class).isRaw()).isTrue();
      assertThat(TypeRef.of(String[].class).isRaw()).isFalse();
    }
  }

  @Nested
  class Wrapping_and_unwrapping {

    @Test
    void wraps_a_primitive() {
      TypeRef<Integer> wrapped = TypeRef.of(int.class).wrap();

      assertThat(wrapped).isEqualTo(TypeRef.of(Integer.class));
    }

    @Test
    void wraps_void() {
      assertThat(TypeRef.of(void.class).wrap()).isEqualTo(TypeRef.of(Void.class));
    }

    @Test
    void leaves_a_reference_type_alone_when_wrapping() {
      TypeRef<List<String>> list = new TypeRef<>() {};

      assertThat(list.wrap()).isSameAs(list);
    }

    @Test
    void leaves_a_class_that_is_not_primitive_alone_when_wrapping() {
      TypeRef<String> string = TypeRef.of(String.class);

      assertThat(string.wrap()).isSameAs(string);
    }

    @Test
    void leaves_a_parameterized_type_alone_when_unwrapping() {
      TypeRef<List<String>> list = new TypeRef<>() {};

      assertThat(list.unwrap()).isSameAs(list);
    }

    @Test
    void unwraps_a_wrapper() {
      TypeRef<Integer> unwrapped = TypeRef.of(Integer.class).unwrap();

      assertThat(unwrapped).isEqualTo(TypeRef.of(int.class));
    }

    @Test
    void unwraps_void() {
      assertThat(TypeRef.of(Void.class).unwrap()).isEqualTo(TypeRef.of(void.class));
    }

    @Test
    void leaves_a_non_wrapper_alone_when_unwrapping() {
      TypeRef<String> string = TypeRef.of(String.class);

      assertThat(string.unwrap()).isSameAs(string);
    }
  }

  @Nested
  class The_owner_type {

    @Test
    void is_the_parameterized_outer_of_an_inner_class() {
      TypeRef<Outer<String>.Inner> inner = new TypeRef<>() {};

      assertThat(inner.ownerType()).contains(new TypeRef<Outer<String>>() {});
    }

    @Test
    void is_the_declaring_class_of_a_nested_class() {
      assertThat(TypeRef.of(Outer.Nested.class).ownerType()).contains(TypeRef.of(Outer.class));
    }

    @Test
    void is_empty_for_a_top_level_type() {
      assertThat(new TypeRef<List<String>>() {}.ownerType()).isEmpty();
      assertThat(TypeRef.of(String.class).ownerType()).isEmpty();
    }

    @Test
    void is_empty_for_an_array() {
      assertThat(TypeRef.of(String[].class).ownerType()).isEmpty();
      assertThat(new TypeRef<List<String>[]>() {}.ownerType()).isEmpty();
    }

    @Test
    void is_empty_for_a_wildcard_or_a_variable() throws NoSuchFieldException {
      assertThat(argumentOf("unbounded").ownerType()).isEmpty();
      assertThat(field("number").ownerType()).isEmpty();
    }
  }

  @Nested
  class Bounds {

    @Test
    void of_an_upper_bounded_wildcard() throws NoSuchFieldException {
      TypeRef<?> upper = argumentOf("upper");

      assertThat(upper.upperBounds()).containsExactly(TypeRef.of(Number.class));
      assertThat(upper.lowerBounds()).isEmpty();
    }

    @Test
    void of_a_lower_bounded_wildcard() throws NoSuchFieldException {
      TypeRef<?> lower = argumentOf("lower");

      assertThat(lower.upperBounds()).containsExactly(TypeRef.of(Object.class));
      assertThat(lower.lowerBounds()).containsExactly(TypeRef.of(Integer.class));
    }

    @Test
    void of_a_wildcard_with_no_upper_bound_array() {
      TypeRef<?> empty =
          TypeRef.of(
              new WildcardType() {
                @Override
                public Type[] getUpperBounds() {
                  return new java.lang.reflect.Type[0];
                }

                @Override
                public Type[] getLowerBounds() {
                  return new java.lang.reflect.Type[0];
                }
              });

      assertThat(empty.upperBounds()).containsExactly(TypeRef.of(Object.class));
    }

    @Test
    void of_a_type_variable() throws NoSuchFieldException {
      assertThat(field("number").upperBounds()).containsExactly(TypeRef.of(Number.class));
      assertThat(field("number").lowerBounds()).isEmpty();
    }

    @Test
    void of_a_class_are_empty() {
      assertThat(TypeRef.of(String.class).upperBounds()).isEmpty();
      assertThat(TypeRef.of(String.class).lowerBounds()).isEmpty();
    }
  }

  @Nested
  class Building_a_parameterized_type {

    @Test
    void rejects_an_argument_outside_its_bound() {
      TypeRef<String> string = TypeRef.of(String.class);

      assertThatThrownBy(() -> TypeRef.parameterized(EnumSet.class, string))
          .isInstanceOf(IllegalArgumentException.class)
          .hasMessageContaining("bound");
    }

    @Test
    void accepts_an_argument_within_a_recursive_bound() {
      TypeRef<DayOfWeek> day = TypeRef.of(DayOfWeek.class);

      TypeRef<EnumSet<DayOfWeek>> set = TypeRef.parameterized(EnumSet.class, day);

      assertThat(set).isEqualTo(new TypeRef<EnumSet<DayOfWeek>>() {});
    }

    @Test
    void accepts_a_wildcard_argument() throws NoSuchFieldException {
      TypeRef<?> unbounded = argumentOf("unbounded");

      assertThat(TypeRef.parameterized(EnumSet.class, unbounded).type().getTypeName())
          .isEqualTo("java.util.EnumSet<?>");
    }
  }
}
