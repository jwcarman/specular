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

import java.io.Serializable;
import java.lang.reflect.Type;
import java.lang.reflect.TypeVariable;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
class TypeBindingsTest {

  static class Bounded<N extends ArrayList<String>> {}

  static class MultiBounded<T extends Serializable & Comparable<T>> {}

  private static final TypeVariable<?> COLLECTION_E = Collection.class.getTypeParameters()[0];

  @Nested
  class A_class_context {

    @Test
    void binds_through_its_interfaces() {
      class Strings extends ArrayList<String> {
        private static final long serialVersionUID = 1L;
      }

      assertThat(TypeBindings.of(Strings.class, Collection.class))
          .hasValueSatisfying(
              bindings -> assertThat(bindings).containsEntry(COLLECTION_E, String.class));
    }

    @Test
    void reaches_object_from_an_interface() {
      assertThat(TypeBindings.of(List.class, Object.class))
          .hasValueSatisfying(bindings -> assertThat(bindings).isEmpty());
    }

    @Test
    void is_empty_when_not_a_subtype() {
      assertThat(TypeBindings.of(String.class, List.class)).isEmpty();
    }

    @Test
    void is_empty_for_a_primitive() {
      assertThat(TypeBindings.of(int.class, Object.class)).isEmpty();
    }

    @Test
    void leaves_the_supertypes_of_a_raw_type_unbound() {
      assertThat(TypeBindings.of(ArrayList.class, Collection.class)).contains(Map.of());
    }

    @Test
    void leaves_a_raw_supertype_unbound() {
      assertThat(TypeBindings.of(TypeRefProjectionTest.RawSub.class, Collection.class))
          .contains(Map.of());
    }

    @Test
    void leaves_the_variables_of_a_raw_type_unbound() {
      assertThat(TypeBindings.of(List.class, List.class))
          .hasValueSatisfying(bindings -> assertThat(bindings).isEmpty());
    }
  }

  @Nested
  class A_variable_context {

    @Test
    void binds_through_whichever_bound_reaches_the_target() {
      TypeVariable<?> variable = MultiBounded.class.getTypeParameters()[0];

      assertThat(TypeBindings.of(variable, Comparable.class))
          .contains(Map.of(Comparable.class.getTypeParameters()[0], variable));
    }

    @Test
    void binds_through_its_bound() {
      Type variable = Bounded.class.getTypeParameters()[0];

      assertThat(TypeBindings.of(variable, Collection.class))
          .hasValueSatisfying(
              bindings -> assertThat(bindings).containsEntry(COLLECTION_E, String.class));
    }
  }

  @Nested
  class A_wildcard_context {

    @Test
    void binds_through_its_upper_bound() {
      Type wildcard =
          new SyntheticWildcardType(
              new Type[] {new TypeRef<List<Integer>>() {}.type()}, new Type[0]);

      assertThat(TypeBindings.of(wildcard, Collection.class))
          .hasValueSatisfying(
              bindings -> assertThat(bindings).containsEntry(COLLECTION_E, Integer.class));
    }

    @Test
    void is_empty_when_no_bound_is_a_subtype() {
      Type wildcard = new SyntheticWildcardType(new Type[0], new Type[] {Integer.class});

      assertThat(TypeBindings.of(wildcard, Collection.class)).isEmpty();
    }
  }

  @Nested
  class A_malformed_parameterized_type {

    @Test
    void binds_only_the_arguments_it_has() {
      Type tooFew = new SyntheticParameterizedType(Map.class, new Type[] {String.class});

      assertThat(TypeBindings.of(tooFew, Map.class))
          .contains(Map.of(Map.class.getTypeParameters()[0], String.class));
    }

    @Test
    void ignores_arguments_beyond_the_parameters() {
      Type tooMany =
          new SyntheticParameterizedType(List.class, new Type[] {String.class, Long.class});

      assertThat(TypeBindings.of(tooMany, List.class))
          .contains(Map.of(List.class.getTypeParameters()[0], String.class));
    }
  }

  @Nested
  class An_array_class_context {

    @Test
    void reaches_the_supertypes_every_array_has() {
      assertThat(TypeBindings.of(String[].class, Object.class)).contains(Map.of());
    }

    @Test
    void reaches_no_other_class() {
      assertThat(TypeBindings.of(String[].class, List.class)).isEmpty();
    }
  }

  @Nested
  class A_type_implementation_it_does_not_know {

    @Test
    void binds_nothing() {
      Type foreign = new Type() {};

      assertThat(TypeBindings.of(foreign, List.class)).isEmpty();
    }
  }

  @Nested
  class A_generic_array_context {

    @Test
    void binds_nothing() {
      Type array = new TypeRef<List<String>[]>() {}.type();

      assertThat(TypeBindings.of(array, List.class)).isEmpty();
    }
  }
}
