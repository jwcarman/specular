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
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/**
 * {@code parameterized} and {@code where} accept exactly the types javac accepts. Every expectation
 * here was checked against javac: the declaration compiles if and only if the test expects it to be
 * accepted.
 */
@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
class TypeRefBoundsTest {

  static class Node<T extends Comparable<T>> {}

  static class Pair<A, B extends A> {}

  static class Chain<A, B extends A, C extends B> {}

  static class Base<T extends Base<T>> {}

  static class Sub extends Base<Sub> {}

  static class Foo<X> implements Comparable<Foo<X>> {
    @Override
    public int compareTo(Foo<X> other) {
      return 0;
    }
  }

  static class Older implements Comparable<Older> {
    @Override
    public int compareTo(Older other) {
      return 0;
    }
  }

  /** Comparable only as an {@code Older}: a {@code Comparable<? super Newer>}. */
  static class Newer extends Older {}

  static class Strings<T extends List<String>> {}

  static class StringList extends ArrayList<String> {
    private static final long serialVersionUID = 1L;
  }

  static class Numbers<T extends Number> {}

  static class SelfComparable<T extends Comparable<? super T>> {}

  static class ComparableTo<A, B extends Comparable<A>> {}

  static class SortedBag<K extends Comparable<K>, V extends Collection<K>> {}

  static class ArrayBound<T extends List<? extends Number[]>> {}

  static class GenericArrayBound<T extends List<? extends List<?>[]>> {}

  static class PrimitiveArrayBound<T extends List<? extends int[]>> {}

  /** One field per argument; each field's type argument is the argument under test. */
  static class Args {
    List<String> string;
    List<Integer> integer;
    List<Number> number;
    List<TimeUnit> timeUnit;
    List<Sub> sub;
    List<StringList> stringList;
    List<Foo<String>> fooOfString;
    List<Foo<?>> fooOfAnything;
    List<Newer> newer;
    List<?> anything;
    List<? extends Number> extendsNumber;
    List<? extends String> extendsString;
    List<? extends Integer> extendsInteger;
    List<? super Number> superNumber;
    List<? super String> superString;
    List<? extends ArrayList<Integer>> extendsArrayListOfInteger;
    List<? extends Comparable<String>> extendsComparableOfString;
    List<List<Number>> listOfNumber;
    List<List<Integer[]>> listOfIntegerArrays;
    List<List<String[]>> listOfStringArrays;
    List<List<int[]>> listOfIntArrays;
    List<List<long[]>> listOfLongArrays;
    List<? extends List<Integer[]>> extendsListOfIntegerArrays;
    List<? extends List<String[]>> extendsListOfStringArrays;
    List<? extends List<int[]>> extendsListOfIntArrays;
    List<List<List<String>[]>> listOfGenericArrays;
    List<List<ArrayList<String>[]>> listOfArrayListArrays;
  }

  private static TypeRef<?> arg(String name) {
    try {
      return TypeRef.of(
          ((ParameterizedType) Args.class.getDeclaredField(name).getGenericType())
              .getActualTypeArguments()[0]);
    } catch (NoSuchFieldException e) {
      throw new AssertionError(e);
    }
  }

  private static void rejected(Class<?> raw, String... names) {
    TypeRef<?>[] arguments = new TypeRef<?>[names.length];
    for (int i = 0; i < names.length; i++) {
      arguments[i] = arg(names[i]);
    }
    assertThatThrownBy(() -> TypeRef.parameterized(raw, arguments))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("is not within the bound of");
  }

  /** {@code of(Class)} captures a generic class raw. */
  private static void rejectedRaw(Class<?> raw, Class<?> argument) {
    TypeRef<?> rawArgument = TypeRef.of(argument);
    assertThatThrownBy(() -> TypeRef.parameterized(raw, rawArgument))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("is not within the bound of");
  }

  private static void accepted(Class<?> raw, String... names) {
    TypeRef<?>[] arguments = new TypeRef<?>[names.length];
    for (int i = 0; i < names.length; i++) {
      arguments[i] = arg(names[i]);
    }
    assertThat(TypeRef.parameterized(raw, arguments).rawClass()).isEqualTo(raw);
  }

  @Nested
  class Raw_arguments_need_an_unchecked_conversion_and_are_rejected {

    @Test
    void enum_set_of_raw_enum() {
      rejectedRaw(EnumSet.class, Enum.class);
    }

    @Test
    void node_of_raw_comparable() {
      rejectedRaw(Node.class, Comparable.class);
    }

    @Test
    void base_of_raw_base() {
      rejectedRaw(Base.class, Base.class);
    }

    @Test
    void strings_of_raw_array_list() {
      rejectedRaw(Strings.class, ArrayList.class);
    }
  }

  @Nested
  class Concrete_arguments {

    @Test
    void accept_a_recursive_bound_that_fits() {
      accepted(EnumSet.class, "timeUnit");
      accepted(Base.class, "sub");
      accepted(Node.class, "fooOfString");
    }

    @Test
    void accept_a_subclass_that_binds_the_bound() {
      accepted(Strings.class, "stringList");
    }

    @Test
    void accept_a_bound_met_through_a_supertype() {
      accepted(SelfComparable.class, "newer");
    }

    @Test
    void reject_a_wildcard_parameterization_that_is_not_the_bound() {
      rejected(Node.class, "fooOfAnything");
    }

    @Test
    void reject_a_class_outside_the_bound() {
      rejected(Numbers.class, "string");
    }
  }

  @Nested
  class Wildcard_arguments {

    @Test
    void accept_any_unbounded_wildcard() {
      accepted(EnumSet.class, "anything");
      accepted(Node.class, "anything");
    }

    @Test
    void reject_an_upper_bound_that_cannot_be_cast_to_the_bound() {
      rejected(EnumSet.class, "extendsString");
    }

    @Test
    void reject_an_upper_bound_with_a_provably_different_argument() {
      rejected(Strings.class, "extendsArrayListOfInteger");
    }

    @Test
    void reject_a_lower_bound_outside_the_bound() {
      rejected(Numbers.class, "superString");
    }

    @Test
    void reject_an_upper_bound_that_would_need_two_parameterizations_of_one_interface() {
      rejected(SelfComparable.class, "extendsComparableOfString");
      accepted(SelfComparable.class, "extendsString");
    }
  }

  @Nested
  class Arrays_within_a_bound {

    @Test
    void accept_an_array_of_a_subtype() {
      accepted(ArrayBound.class, "listOfIntegerArrays");
      accepted(ArrayBound.class, "extendsListOfIntegerArrays");
    }

    @Test
    void reject_an_array_of_an_unrelated_type() {
      rejected(ArrayBound.class, "listOfStringArrays");
      rejected(ArrayBound.class, "extendsListOfStringArrays");
    }

    @Test
    void reject_a_primitive_array_where_an_object_array_is_bound() {
      rejected(ArrayBound.class, "listOfIntArrays");
      rejected(ArrayBound.class, "extendsListOfIntArrays");
    }

    @Test
    void match_primitive_arrays_exactly() {
      accepted(PrimitiveArrayBound.class, "listOfIntArrays");
      rejected(PrimitiveArrayBound.class, "listOfLongArrays");
    }

    @Test
    void accept_a_generic_array_of_a_subtype() {
      accepted(GenericArrayBound.class, "listOfGenericArrays");
      accepted(GenericArrayBound.class, "listOfArrayListArrays");
      rejected(GenericArrayBound.class, "listOfStringArrays");
    }
  }

  @Nested
  class Bounds_that_name_another_parameter {

    @Test
    void accept_an_argument_under_the_other() {
      accepted(Pair.class, "number", "integer");
    }

    @Test
    void reject_an_argument_not_under_the_other() {
      rejected(Pair.class, "integer", "number");
    }

    @Test
    void reject_an_argument_under_a_wildcard_with_no_lower_bound() {
      rejected(Pair.class, "anything", "string");
      rejected(Pair.class, "extendsNumber", "integer");
    }

    @Test
    void accept_an_argument_under_a_wildcard_lower_bound() {
      accepted(Pair.class, "superNumber", "integer");
    }

    @Test
    void accept_a_wildcard_inside_the_substituted_bound() {
      accepted(ComparableTo.class, "anything", "string");
    }

    @Test
    void take_a_wildcard_inside_a_type_argument_as_written() {
      // javac accepts SortedBag<?, List<Number>>: Collection<?> contains List<Number>, whatever
      // K's own bound says.
      accepted(SortedBag.class, "anything", "listOfNumber");
    }

    @Test
    void read_an_unbounded_wildcard_through_its_parameter_bound() {
      accepted(Chain.class, "number", "anything", "extendsNumber");
      rejected(Pair.class, "anything", "extendsNumber");
    }
  }

  @Nested
  class Where {

    static <E extends Enum<E>> TypeRef<EnumSet<E>> enumSetOf(TypeRef<E> element) {
      return new TypeRef<EnumSet<E>>() {}.where(new TypeParameter<E>() {}, element);
    }

    static <N extends Number> TypeRef<List<N>> listOf(TypeRef<N> element) {
      return new TypeRef<List<N>>() {}.where(new TypeParameter<N>() {}, element);
    }

    static <K, V extends K> TypeRef<Pair<K, V>> pairOf(TypeRef<K> key, TypeRef<V> value) {
      return new TypeRef<Pair<K, V>>() {}.where(new TypeParameter<K>() {}, key)
          .where(new TypeParameter<V>() {}, value);
    }

    static <E extends Number> TypeRef<Numbers<E>[]> arrayOf(TypeRef<E> element) {
      return new TypeRef<Numbers<E>[]>() {}.where(new TypeParameter<E>() {}, element);
    }

    static <E> TypeRef<List<? super E>> consumerOf(TypeRef<E> element) {
      return new TypeRef<List<? super E>>() {}.where(new TypeParameter<E>() {}, element);
    }

    @Test
    void checks_a_template_inside_an_array() {
      assertThat(arrayOf(TypeRef.of(Integer.class)))
          .isEqualTo(new TypeRef<Numbers<Integer>[]>() {});
    }

    @Test
    void checks_a_template_inside_a_lower_bounded_wildcard() {
      assertThat(consumerOf(TypeRef.of(Integer.class)))
          .isEqualTo(new TypeRef<List<? super Integer>>() {});
    }

    @Test
    void accepts_an_argument_within_the_bound() {
      assertThat(enumSetOf(TypeRef.of(TimeUnit.class)).isParameterized()).isTrue();
    }

    @Test
    void rejects_an_argument_that_breaks_a_bound_in_the_template() {
      TypeRef<TimeUnit> notAnEnum = TypeRef.of(String.class).coerced();
      assertThatThrownBy(() -> enumSetOf(notAnEnum))
          .isInstanceOf(IllegalArgumentException.class)
          .hasMessageContaining("is not within the bound of");
    }

    @Test
    void rejects_an_argument_outside_the_variable_own_bound() {
      TypeRef<Integer> notANumber = TypeRef.of(String.class).coerced();
      assertThatThrownBy(() -> listOf(notANumber))
          .isInstanceOf(IllegalArgumentException.class)
          .hasMessageContaining("is not within the bound of N");
    }

    @Test
    void checks_a_bound_once_the_variable_it_names_is_filled() {
      assertThat(pairOf(TypeRef.of(Number.class), TypeRef.of(Integer.class)).isParameterized())
          .isTrue();
      TypeRef<Number> number = TypeRef.of(Number.class);
      TypeRef<Number> notUnderNumber = TypeRef.of(String.class).coerced();
      assertThatThrownBy(() -> pairOf(number, notUnderNumber))
          .isInstanceOf(IllegalArgumentException.class)
          .hasMessageContaining("is not within the bound of");
    }
  }
}
