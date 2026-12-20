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

import java.lang.reflect.Method;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/** Projecting a reference onto a supertype, from raw, template and nested starting points. */
@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
class TypeRefProjectionTest {

  @SuppressWarnings("rawtypes") // a raw subclass is a starting point under test
  static class RawSub extends ArrayList {
    private static final long serialVersionUID = 1L;
  }

  abstract static class Mid<X> extends TypeRef<List<X>> {}

  static class Outer<T> {
    class Inner {}

    class Inner2 extends Inner {}
  }

  private static final Type LIST_E = List.class.getTypeParameters()[0];

  private static <E> TypeRef<ArrayList<E>> arrayListTemplate() {
    return new TypeRef<ArrayList<E>>() {};
  }

  private static <E> TypeRef<E[]> arrayTemplate(TypeRef<E> element) {
    return new TypeRef<E[]>() {}.where(new TypeParameter<E>() {}, element);
  }

  @Nested
  class A_raw_context {

    @Test
    void binds_nothing_on_the_way_up() {
      assertThat(TypeBindings.of(RawSub.class, List.class))
          .hasValueSatisfying(bindings -> assertThat(bindings).isEmpty());
    }

    @Test
    void leaves_the_declaring_class_variable_in_a_member_type() throws NoSuchMethodException {
      Method get = List.class.getMethod("get", int.class);

      assertThat(TypeRef.returnType(get, RawSub.class)).isEqualTo(TypeRef.of(LIST_E));
    }

    @Test
    void erases_an_inner_class_of_a_raw_outer() {
      assertThat(TypeRef.of(Outer.Inner2.class).supertype(Outer.Inner.class).type())
          .isEqualTo(Outer.Inner.class);
    }

    @Test
    @SuppressWarnings("rawtypes") // capturing through a raw subclass is what is under test
    void cannot_capture_through_a_raw_subclass() {
      assertThatThrownBy(() -> new Mid() {})
          .isInstanceOf(IllegalArgumentException.class)
          .hasMessageContaining("parameterized");
    }
  }

  @Nested
  class A_template {

    @Test
    void projects_onto_a_supertype_keeping_its_variable() {
      TypeRef<ArrayList<Object>> template = arrayListTemplate();

      TypeRef<?> projected = template.supertype(List.class);

      assertThat(projected.type()).isEqualTo(listOf(template.typeArguments().get(0).type()));
    }

    @Test
    void answers_a_type_argument_with_its_variable() {
      TypeRef<ArrayList<Object>> template = arrayListTemplate();

      assertThat(template.typeArgument(List.class, 0)).contains(template.typeArguments().get(0));
    }

    private static Type listOf(Type element) {
      return new SyntheticParameterizedType(List.class, new Type[] {element});
    }
  }

  @Nested
  class A_non_generic_supertype {

    @Test
    void keeps_a_generic_owner() {
      TypeRef<Outer<String>.Inner2> ref = new TypeRef<>() {};

      assertThat(ref.supertype(Outer.Inner.class)).isEqualTo(new TypeRef<Outer<String>.Inner>() {});
    }

    @Test
    void is_checked_for_being_a_supertype() {
      TypeRef<Integer> ref = TypeRef.of(String.class).coerced();

      assertThatThrownBy(() -> ref.supertype(Integer.class))
          .isInstanceOf(IllegalArgumentException.class)
          .hasMessageContaining("not a subtype");
    }

    @Test
    void is_reached_from_a_generic_array() {
      TypeRef<List<String>[]> ref = new TypeRef<>() {};

      assertThat(ref.supertype(Object[].class)).isEqualTo(TypeRef.of(Object[].class));
    }

    @Test
    void is_reached_from_a_class_array() {
      TypeRef<String[]> ref = TypeRef.of(String[].class);

      assertThat(ref.supertype(Object[].class)).isEqualTo(TypeRef.of(Object[].class));
    }

    @Test
    void is_not_reached_from_a_primitive_array() {
      TypeRef<Object[]> ref = TypeRef.of(int[].class).coerced();

      assertThatThrownBy(() -> ref.supertype(Object[].class))
          .isInstanceOf(IllegalArgumentException.class);
    }
  }

  @Nested
  class An_array_of_a_variable_filled_with_a_wildcard {

    @Test
    void widens_to_an_array_of_the_upper_bound() {
      TypeRef<Number> wildcard =
          new TypeRef<List<? extends Number>>() {}.typeArguments().get(0).coerced();

      assertThat(arrayTemplate(wildcard)).isEqualTo(TypeRef.of(Number[].class));
    }
  }
}
