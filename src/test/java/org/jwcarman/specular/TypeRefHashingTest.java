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

import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.lang.reflect.WildcardType;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/**
 * Every shape of {@link Type} a reference can hold must hash consistently with equality, whichever
 * implementation produced it.
 */
@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
class TypeRefHashingTest {

  /** A {@link Type} from outside the JDK and outside this library. */
  private record Foreign(String name) implements Type {
    @Override
    public String getTypeName() {
      return name;
    }
  }

  private static <E> TypeRef<E[]> arrayOfVariable() {
    return new TypeRef<E[]>() {};
  }

  private static <E> TypeRef<List<? extends E>> wildcardOfVariable() {
    return new TypeRef<List<? extends E>>() {};
  }

  private static <E> TypeRef<List<? super E>> lowerWildcardOfVariable() {
    return new TypeRef<List<? super E>>() {};
  }

  private static <E> TypeRef<List<E>> listOfVariable() {
    return new TypeRef<List<E>>() {};
  }

  private static <F> TypeRef<List<F>> listOfOtherVariable() {
    return new TypeRef<List<F>>() {};
  }

  static class Generic<T> {
    class Inner {}
  }

  @Nested
  class Equal_references {

    @Test
    void hash_alike_when_both_hold_an_array_type() {
      assertThat(new TypeRef<String[]>() {}).hasSameHashCodeAs(new TypeRef<String[]>() {});
    }

    @Test
    void hash_alike_when_both_hold_a_wildcard() {
      assertThat(new TypeRef<List<? extends Number>>() {})
          .hasSameHashCodeAs(new TypeRef<List<? extends Number>>() {});
    }

    @Test
    void hash_alike_when_both_hold_a_lower_bounded_wildcard() {
      assertThat(new TypeRef<List<? super Integer>>() {})
          .hasSameHashCodeAs(new TypeRef<List<? super Integer>>() {});
    }

    @Test
    void hash_alike_when_both_hold_a_type_variable() {
      assertThat(listOfVariable()).hasSameHashCodeAs(listOfVariable());
    }

    @Test
    void hash_alike_when_both_hold_an_array_of_a_variable() {
      assertThat(arrayOfVariable()).hasSameHashCodeAs(arrayOfVariable());
    }

    @Test
    void hash_alike_when_both_hold_a_wildcard_over_a_variable() {
      assertThat(wildcardOfVariable()).hasSameHashCodeAs(wildcardOfVariable());
    }

    @Test
    void hash_alike_when_both_hold_a_nested_owner_type() {
      assertThat(new TypeRef<Map.Entry<String, Integer>>() {})
          .hasSameHashCodeAs(new TypeRef<Map.Entry<String, Integer>>() {});
    }

    @Test
    void hash_alike_when_both_hold_a_foreign_type_implementation() {
      assertThat(TypeRef.of(new Foreign("x"))).hasSameHashCodeAs(TypeRef.of(new Foreign("x")));
    }
  }

  @Nested
  class Different_references {

    @Test
    void do_not_hash_alike() {
      assertThat(new TypeRef<List<String>>() {}.hashCode())
          .isNotEqualTo(new TypeRef<List<Integer>>() {}.hashCode());
    }

    @Test
    void do_not_hash_alike_when_any_part_differs() {
      assertThat(
              List.of(
                  new TypeRef<Map<String, Integer>>() {},
                  new TypeRef<Map<Integer, String>>() {},
                  new TypeRef<Generic<String>.Inner>() {},
                  new TypeRef<Generic<Integer>.Inner>() {},
                  new TypeRef<List<String>[]>() {},
                  new TypeRef<List<Integer>[]>() {},
                  new TypeRef<List<String>>() {},
                  new TypeRef<List<? extends Number>>() {},
                  new TypeRef<List<? super Number>>() {},
                  new TypeRef<List<? extends Integer>>() {},
                  listOfVariable(),
                  listOfOtherVariable()))
          .extracting(TypeRef::hashCode)
          .doesNotHaveDuplicates();
    }

    @Test
    void are_not_equal_to_a_non_reference() {
      Object notAReference = "not a reference";

      assertThat(new TypeRef<List<String>>() {}).isNotEqualTo(notAReference);
    }
  }

  @Nested
  class A_foreign_type {

    @Test
    void hashes_by_structure_not_by_its_own_name() {
      ParameterizedType listOfString = (ParameterizedType) new TypeRef<List<String>>() {}.type();
      Type renamed =
          new ParameterizedType() {
            @Override
            public Type[] getActualTypeArguments() {
              return listOfString.getActualTypeArguments();
            }

            @Override
            public Type getRawType() {
              return listOfString.getRawType();
            }

            @Override
            public Type getOwnerType() {
              return listOfString.getOwnerType();
            }

            @Override
            public String getTypeName() {
              return "a list of strings";
            }
          };

      assertThat(TypeRef.of(renamed))
          .isEqualTo(TypeRef.of(listOfString))
          .hasSameHashCodeAs(TypeRef.of(listOfString));
    }

    @Test
    void a_lower_bounded_wildcard_over_a_variable_is_unresolved() {
      assertThat(lowerWildcardOfVariable().unresolvedVariables())
          .extracting(java.lang.reflect.TypeVariable::getName)
          .containsExactly("E");
    }

    @Test
    void has_no_unresolved_variables() {
      assertThat(TypeRef.of(new Foreign("x")).unresolvedVariables()).isEmpty();
    }

    @Test
    void has_no_single_erased_class() {
      TypeRef<?> ref = TypeRef.of(new Foreign("x"));

      assertThatThrownBy(ref::rawClass).isInstanceOf(IllegalArgumentException.class);
    }
  }

  @Nested
  class A_type_parameter {

    @Test
    void equals_another_capture_of_the_same_variable() {
      assertThat(parameterOfList()).isEqualTo(parameterOfList());
    }

    @Test
    void hashes_like_another_capture_of_the_same_variable() {
      assertThat(parameterOfList()).hasSameHashCodeAs(parameterOfList());
    }

    @Test
    void equals_itself() {
      // Two references, one object: the identity short-circuit is what is under test.
      Object parameter = parameterOfList();
      Object sameObject = parameter;

      assertThat(parameter).isEqualTo(sameObject);
    }

    @Test
    void does_not_equal_a_different_variable() {
      assertThat(parameterOfList()).isNotEqualTo(parameterOfMap());
    }

    @Test
    void does_not_equal_a_non_parameter() {
      Object notAParameter = "not a parameter";

      assertThat(parameterOfList()).isNotEqualTo(notAParameter);
    }

    @Test
    void names_the_variable_it_captured() {
      assertThat(parameterOfList()).hasToString("TypeParameter<E>");
    }

    private <E> TypeParameter<E> parameterOfList() {
      return new TypeParameter<>() {};
    }

    private <K> TypeParameter<K> parameterOfMap() {
      return new TypeParameter<>() {};
    }
  }

  @Nested
  class Substituting_into_a_type_with_other_variables {

    @Test
    void reports_the_variables_that_are_available() {
      TypeRef<String> argument = TypeRef.of(String.class);

      assertThatThrownBy(() -> mismatchedSubstitution(argument))
          .isInstanceOf(IllegalArgumentException.class)
          .hasMessageContaining("no type variable")
          .hasMessageContaining("it has");
    }
  }

  private static <K, V, Z> TypeRef<Map<K, V>> mismatchedSubstitution(TypeRef<Z> other) {
    return new TypeRef<Map<K, V>>() {}.where(new TypeParameter<Z>() {}, other);
  }

  @Nested
  class A_wildcard_with_no_declared_upper_bound {

    /** List of the given argument, built directly so nothing normalises the wildcard first. */
    private static Type listOf(Type argument) {
      return new SyntheticParameterizedType(null, List.class, new Type[] {argument});
    }

    /** A wildcard reporting {@code upper=[]}, which means {@code ? extends Object}. */
    private static WildcardType emptyUpperBounds() {
      return new WildcardType() {
        @Override
        public Type[] getUpperBounds() {
          return new Type[0];
        }

        @Override
        public Type[] getLowerBounds() {
          return new Type[0];
        }
      };
    }

    @Test
    void hashes_like_an_explicitly_unbounded_wildcard() {
      TypeRef<?> sparse = TypeRef.of(listOf(emptyUpperBounds()));
      TypeRef<List<?>> captured = new TypeRef<>() {};

      assertThat(sparse).isEqualTo(captured).hasSameHashCodeAs(captured);
    }

    @Test
    void is_found_in_a_hash_map() {
      Map<TypeRef<?>, String> cache = new HashMap<>();
      cache.put(new TypeRef<List<?>>() {}, "registered");

      TypeRef<?> sparse = TypeRef.of(listOf(emptyUpperBounds()));

      assertThat(cache).containsEntry(sparse, "registered");
    }
  }
}
