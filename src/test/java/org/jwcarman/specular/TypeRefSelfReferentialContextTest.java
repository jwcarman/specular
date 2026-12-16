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

import java.lang.reflect.Field;
import java.lang.reflect.TypeVariable;
import java.util.List;
import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/**
 * A context whose arguments name the declaring class's own variables, as happens when walking a
 * recursive generic structure field by field. Each binding is applied once, all at the same time:
 * the context's arguments are answers, not further questions.
 */
@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
class TypeRefSelfReferentialContextTest {

  static class Pair<A, B> {
    A first;
    Pair<B, A> swapped;
  }

  static class Node<T, U> {
    T value;
    Node<U, String> next;
    Node<List<T>, U> nested;
  }

  abstract static class Param<X> extends TypeParameter<X> {}

  static class Envelope<E> {}

  private static Field field(Class<?> owner, String name) throws NoSuchFieldException {
    return owner.getDeclaredField(name);
  }

  private static TypeVariable<?> variable(Class<?> owner, int index) {
    return owner.getTypeParameters()[index];
  }

  @Nested
  class Resolving_a_field {

    @Test
    void swaps_two_variables_instead_of_reporting_a_cycle() throws NoSuchFieldException {
      TypeRef<?> context = TypeRef.fieldType(field(Pair.class, "swapped"));

      TypeRef<?> first = TypeRef.fieldType(field(Pair.class, "first"), context);

      assertThat(first).isEqualTo(TypeRef.of(variable(Pair.class, 1)));
    }

    @Test
    void does_not_follow_one_binding_into_the_next() throws NoSuchFieldException {
      TypeRef<?> context = TypeRef.fieldType(field(Node.class, "next"));

      TypeRef<?> value = TypeRef.fieldType(field(Node.class, "value"), context);

      assertThat(value).isEqualTo(TypeRef.of(variable(Node.class, 1)));
    }

    @Test
    void substitutes_a_variable_bound_to_a_type_naming_itself() throws NoSuchFieldException {
      TypeRef<?> context = TypeRef.fieldType(field(Node.class, "nested"));

      TypeRef<?> value = TypeRef.fieldType(field(Node.class, "value"), context);

      assertThat(value.type().getTypeName())
          .isEqualTo("java.util.List<" + variable(Node.class, 0).getName() + ">");
    }
  }

  @Nested
  class Asking_for_a_type_argument {

    @Test
    void answers_a_swapped_variable_with_the_other_variable() throws NoSuchFieldException {
      TypeRef<?> swapped = TypeRef.fieldType(field(Pair.class, "swapped"));

      assertThat(swapped.typeArgument(variable(Pair.class, 0)))
          .contains(TypeRef.of(variable(Pair.class, 1)));
    }
  }

  @Nested
  class A_type_parameter_declared_through_a_subclass {

    @Test
    void captures_the_variable_it_was_given() {
      TypeRef<Envelope<String>> built = envelopeOf(TypeRef.of(String.class));

      assertThat(built).isEqualTo(new TypeRef<Envelope<String>>() {});
    }

    private static <E> TypeRef<Envelope<E>> envelopeOf(TypeRef<E> element) {
      return new TypeRef<Envelope<E>>() {}.where(new Param<E>() {}, element);
    }
  }
}
