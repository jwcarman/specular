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

import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
class TypeRefAssignableTest {

  @Nested
  class raw_types {

    @Test
    void identity_is_accepted() {
      assertThat(TypeRef.of(String.class).isAssignableFrom(String.class)).isTrue();
    }

    @Test
    void subtype_is_accepted() {
      assertThat(TypeRef.of(CharSequence.class).isAssignableFrom(String.class)).isTrue();
    }

    @Test
    void supertype_is_rejected() {
      assertThat(TypeRef.of(String.class).isAssignableFrom(Object.class)).isFalse();
    }

    @Test
    void unrelated_types_are_rejected() {
      assertThat(TypeRef.of(String.class).isAssignableFrom(Integer.class)).isFalse();
    }
  }

  @Nested
  class parameterized_invariance {

    @Test
    void identical_parameterization_is_accepted() {
      TypeRef<Map<String, String>> target = new TypeRef<>() {};
      TypeRef<Map<String, String>> source = new TypeRef<>() {};
      assertThat(target.isAssignableFrom(source)).isTrue();
    }

    @Test
    void narrower_value_type_into_wider_slot_is_rejected() {
      TypeRef<Map<String, Object>> target = new TypeRef<>() {};
      TypeRef<Map<String, String>> source = new TypeRef<>() {};
      assertThat(target.isAssignableFrom(source)).isFalse();
    }

    @Test
    void wider_value_type_into_narrower_slot_is_rejected() {
      TypeRef<Map<String, String>> target = new TypeRef<>() {};
      TypeRef<Map<String, Object>> source = new TypeRef<>() {};
      assertThat(target.isAssignableFrom(source)).isFalse();
    }
  }

  @Nested
  class wildcards {

    @Test
    void unbounded_wildcard_accepts_any_parameterization() {
      TypeRef<Map<?, ?>> target = new TypeRef<>() {};
      assertThat(target.isAssignableFrom(new TypeRef<Map<String, Integer>>() {})).isTrue();
    }

    @Test
    void upper_bounded_wildcard_accepts_in_bound_value() {
      TypeRef<Map<String, ? extends CharSequence>> target = new TypeRef<>() {};
      assertThat(target.isAssignableFrom(new TypeRef<Map<String, String>>() {})).isTrue();
    }

    @Test
    void upper_bounded_wildcard_rejects_out_of_bound_value() {
      TypeRef<Map<String, ? extends Number>> target = new TypeRef<>() {};
      assertThat(target.isAssignableFrom(new TypeRef<Map<String, String>>() {})).isFalse();
    }

    @Test
    void lower_bounded_wildcard_accepts_supertype_value() {
      TypeRef<List<? super Integer>> target = new TypeRef<>() {};
      assertThat(target.isAssignableFrom(new TypeRef<List<Number>>() {})).isTrue();
    }
  }

  @Nested
  class nested_generics {

    @Test
    void identical_nested_parameterization_is_accepted() {
      TypeRef<List<Map<String, String>>> target = new TypeRef<>() {};
      TypeRef<List<Map<String, String>>> source = new TypeRef<>() {};
      assertThat(target.isAssignableFrom(source)).isTrue();
    }

    @Test
    void mismatched_inner_parameterization_is_rejected() {
      TypeRef<List<Map<String, String>>> target = new TypeRef<>() {};
      TypeRef<List<Map<String, Integer>>> source = new TypeRef<>() {};
      assertThat(target.isAssignableFrom(source)).isFalse();
    }
  }

  @Nested
  class cross_kind {

    @Test
    void raw_subclass_of_parameterized_target_is_accepted() {
      TypeRef<Map<String, String>> target = new TypeRef<>() {};
      TypeRef<HashMap<String, String>> source = new TypeRef<>() {};
      assertThat(target.isAssignableFrom(source)).isTrue();
    }

    @Test
    void raw_target_accepts_parameterized_value() {
      TypeRef<?> target = TypeRef.of(Map.class);
      TypeRef<Map<String, String>> source = new TypeRef<>() {};
      assertThat(target.isAssignableFrom(source)).isTrue();
    }

    @Test
    void concrete_implementation_is_accepted_by_interface_type() {
      TypeRef<List<String>> target = new TypeRef<>() {};
      TypeRef<ArrayList<String>> source = new TypeRef<>() {};
      assertThat(target.isAssignableFrom(source)).isTrue();
    }
  }

  @Nested
  class A_wildcard {

    private final Type extendsNumber = argumentOf(new TypeRef<List<? extends Number>>() {});
    private final Type extendsInteger = argumentOf(new TypeRef<List<? extends Integer>>() {});
    private final Type superInteger = argumentOf(new TypeRef<List<? super Integer>>() {});

    private static Type argumentOf(TypeRef<?> list) {
      return list.typeArguments().get(0).type();
    }

    @Test
    void as_the_target_accepts_a_type_within_its_bounds() {
      assertThat(TypeRef.of(extendsNumber).isAssignableFrom(Integer.class)).isTrue();
    }

    @Test
    void as_the_target_rejects_a_type_outside_its_bounds() {
      assertThat(TypeRef.of(extendsNumber).isAssignableFrom(String.class)).isFalse();
    }

    @Test
    void as_the_source_is_assignable_to_its_upper_bound() {
      assertThat(TypeRef.of(Number.class).isAssignableFrom(extendsInteger)).isTrue();
    }

    @Test
    void as_the_source_is_captured_so_its_bound_can_meet_a_parameterized_target() {
      Type extendsListOfString = argumentOf(new TypeRef<List<? extends List<String>>>() {});

      assertThat(new TypeRef<Collection<String>>() {}.isAssignableFrom(extendsListOfString))
          .isTrue();
    }

    @Test
    void as_the_source_keeps_the_type_arguments_of_an_array_bound() {
      Type extendsArrayOfListOfInteger =
          argumentOf(new TypeRef<List<? extends List<Integer>[]>>() {});

      assertThat(new TypeRef<List<String>[]>() {}.isAssignableFrom(extendsArrayOfListOfInteger))
          .isFalse();
      assertThat(new TypeRef<List<Integer>[]>() {}.isAssignableFrom(extendsArrayOfListOfInteger))
          .isTrue();
    }

    @Test
    void as_the_source_with_only_a_lower_bound_is_assignable_only_to_object() {
      assertThat(TypeRef.of(Number.class).isAssignableFrom(superInteger)).isFalse();
      assertThat(TypeRef.of(Object.class).isAssignableFrom(superInteger)).isTrue();
    }
  }

  /**
   * Reflection never builds a {@code GenericArrayType} of a primitive, but other code can. Such a
   * type is the same type as the class array, and javac converts neither by boxing nor by widening
   * the component.
   */
  @Nested
  class A_generic_array_of_a_primitive {

    private final Type ofInt = new SyntheticGenericArrayType(int.class);
    private final Type ofInteger = new SyntheticGenericArrayType(Integer.class);
    private final Type ofLong = new SyntheticGenericArrayType(long.class);

    @Test
    void accepts_the_matching_primitive_array_class() {
      assertThat(TypeRef.of(ofInt).isAssignableFrom(int[].class)).isTrue();
    }

    @Test
    void is_assignable_to_the_matching_primitive_array_class() {
      assertThat(TypeRef.of(int[].class).isAssignableFrom(ofInt)).isTrue();
    }

    @Test
    void does_not_box_a_primitive_array_class() {
      assertThat(TypeRef.of(ofInteger).isAssignableFrom(int[].class)).isFalse();
    }

    @Test
    void does_not_widen_a_primitive_array_class() {
      assertThat(TypeRef.of(ofLong).isAssignableFrom(int[].class)).isFalse();
    }

    @Test
    void does_not_unbox_a_wrapper_array_class() {
      assertThat(TypeRef.of(ofInt).isAssignableFrom(Integer[].class)).isFalse();
    }

    @Test
    void does_not_box_into_a_generic_wrapper_array() {
      assertThat(TypeRef.of(ofInteger).isAssignableFrom(ofInt)).isFalse();
    }

    @Test
    void does_not_unbox_from_a_generic_wrapper_array() {
      assertThat(TypeRef.of(ofInt).isAssignableFrom(ofInteger)).isFalse();
    }

    @Test
    void is_not_assignable_to_a_wrapper_array_class() {
      assertThat(TypeRef.of(Integer[].class).isAssignableFrom(ofInt)).isFalse();
    }

    @Test
    void is_not_assignable_to_a_wider_primitive_array_class() {
      assertThat(TypeRef.of(long[].class).isAssignableFrom(ofInt)).isFalse();
    }
  }

  @Nested
  class A_null_source {

    private final TypeRef<String> target = TypeRef.of(String.class);

    @Test
    void is_rejected_by_the_type_overload() {
      assertThatThrownBy(() -> target.isAssignableFrom((Type) null))
          .isInstanceOf(NullPointerException.class);
    }

    @Test
    void is_rejected_by_the_class_overload() {
      assertThatThrownBy(() -> target.isAssignableFrom((Class<?>) null))
          .isInstanceOf(NullPointerException.class);
    }

    @Test
    void is_rejected_by_the_reference_overload() {
      assertThatThrownBy(() -> target.isAssignableFrom((TypeRef<?>) null))
          .isInstanceOf(NullPointerException.class);
    }
  }
}
