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

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Serializable;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.lang.reflect.Field;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Test;

/**
 * Holds {@link TypeRef#isAssignableFrom(Type)} to javac's own verdicts.
 *
 * <p>{@code assignability-javac.txt} records, for every ordered pair of the types written in {@link
 * Types}, whether javac compiles {@code T x = s;} for an {@code s} of type {@code S}: cleanly
 * ({@code yes}), only with an unchecked warning ({@code unchecked}), or not at all ({@code no}).
 * {@link AssignabilityCorpusGeneratorTest} regenerates it.
 */
@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
class TypeRefAssignableJavacTest {

  static final String CORPUS = "assignability-javac.txt";

  @Retention(RetentionPolicy.RUNTIME)
  @Target(ElementType.FIELD)
  @interface Written {
    String value();
  }

  static class Outer<X> {
    class Inner {}

    /** Static: it does not see {@code X}, so its owner is the raw {@code Outer}. */
    static class Nested<Y> {}

    /** An inner class whose supertype is a static nested class, given the outer's argument. */
    class Sub extends Nested<X> {}
  }

  /** The type pool: each field's type is the one its annotation writes. */
  static class Types<N extends Number, T, L extends List<String>> {
    @Written("int")
    int t00;

    @Written("long")
    long t01;

    @Written("double")
    double t02;

    @Written("boolean")
    boolean t03;

    @Written("char")
    char t04;

    @Written("byte")
    byte t05;

    @Written("Integer")
    Integer t06;

    @Written("Long")
    Long t07;

    @Written("Number")
    Number t08;

    @Written("Object")
    Object t09;

    @Written("String")
    String t10;

    @Written("CharSequence")
    CharSequence t11;

    @Written("Serializable")
    Serializable t12;

    @Written("Cloneable")
    Cloneable t13;

    @Written("Comparable<String>")
    Comparable<String> t14;

    @Written("Comparable<Integer>")
    Comparable<Integer> t15;

    @Written("Comparable<? super Integer>")
    Comparable<? super Integer> t16;

    @Written("Comparable<? extends Number>")
    Comparable<? extends Number> t17;

    @Written("Comparable<?>")
    Comparable<?> t18;

    @Written("List")
    @SuppressWarnings("rawtypes") // a raw type is one of the cases javac judges
    List t19;

    @Written("List<String>")
    List<String> t20;

    @Written("List<Integer>")
    List<Integer> t21;

    @Written("List<Number>")
    List<Number> t22;

    @Written("List<Object>")
    List<Object> t23;

    @Written("List<?>")
    List<?> t24;

    @Written("List<? extends Number>")
    List<? extends Number> t25;

    @Written("List<? super Integer>")
    List<? super Integer> t26;

    @Written("List<? extends Integer>")
    List<? extends Integer> t27;

    @Written("ArrayList")
    @SuppressWarnings("rawtypes") // a raw type is one of the cases javac judges
    ArrayList t28;

    @Written("ArrayList<String>")
    ArrayList<String> t29;

    @Written("ArrayList<Integer>")
    ArrayList<Integer> t30;

    @Written("ArrayList<? extends Number>")
    ArrayList<? extends Number> t31;

    @Written("Collection<String>")
    Collection<String> t32;

    @Written("Collection<? extends Object>")
    Collection<? extends Object> t33;

    @Written("Iterable<String>")
    Iterable<String> t34;

    @Written("Map")
    @SuppressWarnings("rawtypes") // a raw type is one of the cases javac judges
    Map t35;

    @Written("Map<String, Integer>")
    Map<String, Integer> t36;

    @Written("Map<String, ? extends Number>")
    Map<String, ? extends Number> t37;

    @Written("HashMap<String, Integer>")
    HashMap<String, Integer> t38;

    @Written("List<List<String>>")
    List<List<String>> t39;

    @Written("List<? extends List<String>>")
    List<? extends List<String>> t40;

    @Written("List<ArrayList<String>>")
    List<ArrayList<String>> t41;

    @Written("List<? extends List<? extends Number>>")
    List<? extends List<? extends Number>> t42;

    @Written("int[]")
    int[] t43;

    @Written("long[]")
    long[] t44;

    @Written("Integer[]")
    Integer[] t45;

    @Written("Number[]")
    Number[] t46;

    @Written("Object[]")
    Object[] t47;

    @Written("String[]")
    String[] t48;

    @Written("Object[][]")
    Object[][] t49;

    @Written("String[][]")
    String[][] t50;

    @Written("Serializable[]")
    Serializable[] t51;

    @Written("Cloneable[]")
    Cloneable[] t52;

    @Written("List<String>[]")
    List<String>[] t53;

    @Written("List<?>[]")
    List<?>[] t54;

    @Written("List[]")
    @SuppressWarnings("rawtypes") // a raw type is one of the cases javac judges
    List[] t55;

    @Written("Comparable<String>[]")
    Comparable<String>[] t56;

    @Written("Outer<String>.Inner")
    Outer<String>.Inner t57;

    @Written("Outer<Integer>.Inner")
    Outer<Integer>.Inner t58;

    @Written("Outer<?>.Inner")
    Outer<?>.Inner t59;

    @Written("Outer.Inner")
    @SuppressWarnings("rawtypes") // a raw type is one of the cases javac judges
    Outer.Inner t60;

    @Written("TimeUnit")
    TimeUnit t61;

    @Written("Enum<TimeUnit>")
    Enum<TimeUnit> t62;

    @Written("Comparable<TimeUnit>")
    Comparable<TimeUnit> t63;

    @Written("Enum<?>")
    Enum<?> t64;

    @Written("N")
    N t65;

    @Written("T")
    T t66;

    @Written("L")
    L t67;

    @Written("N[]")
    N[] t68;

    @Written("T[]")
    T[] t69;

    @Written("List<N>")
    List<N> t70;

    @Written("List<T>")
    List<T> t71;

    @Written("List<? extends N>")
    List<? extends N> t72;

    @Written("List<? super N>")
    List<? super N> t73;

    @Written("List<List>")
    @SuppressWarnings("rawtypes") // a raw type is one of the cases javac judges
    List<List> t74;

    @Written("List<? extends List>")
    @SuppressWarnings("rawtypes") // a raw type is one of the cases javac judges
    List<? extends List> t75;

    @Written("List<ArrayList>")
    @SuppressWarnings("rawtypes") // a raw type is one of the cases javac judges
    List<ArrayList> t76;

    @Written("Collection<? extends List>")
    @SuppressWarnings("rawtypes") // a raw type is one of the cases javac judges
    Collection<? extends List> t77;

    @Written("List<? extends Comparable<?>>")
    List<? extends Comparable<?>> t78;

    @Written("List<ArrayList<Integer>>")
    List<ArrayList<Integer>> t79;

    @Written("List<List<Integer>>")
    List<List<Integer>> t80;

    @Written("List<? extends List<?>>")
    List<? extends List<?>> t81;

    @Written("Collection<? extends Collection<? extends Number>>")
    Collection<? extends Collection<? extends Number>> t82;

    @Written("Iterable<? extends Iterable<? extends Comparable<?>>>")
    Iterable<? extends Iterable<? extends Comparable<?>>> t83;

    @Written("Map<String, List<Integer>>")
    Map<String, List<Integer>> t84;

    @Written("Map<String, ? extends List<? extends Number>>")
    Map<String, ? extends List<? extends Number>> t85;

    @Written("Map<? extends CharSequence, ? extends Collection<?>>")
    Map<? extends CharSequence, ? extends Collection<?>> t86;

    @Written("List<Class<Integer>>")
    List<Class<Integer>> t87;

    @Written("List<? extends Class<?>>")
    List<? extends Class<?>> t88;

    @Written("List<TimeUnit>")
    List<TimeUnit> t89;

    @Written("List<? extends Enum<?>>")
    List<? extends Enum<?>> t90;

    @Written("List<? extends Comparable<? extends Enum<?>>>")
    List<? extends Comparable<? extends Enum<?>>> t91;

    @Written("List<Outer<String>.Inner>")
    List<Outer<String>.Inner> t92;

    @Written("List<? extends Outer<?>.Inner>")
    List<? extends Outer<?>.Inner> t93;

    @Written("List<List<List<Integer>>>")
    List<List<List<Integer>>> t94;

    @Written("List<? super List<Integer>>")
    List<? super List<Integer>> t95;

    @Written("List<List<? extends Number>>")
    List<List<? extends Number>> t96;

    @Written("Comparable<List<Integer>>")
    Comparable<List<Integer>> t97;

    @Written("Outer.Nested<String>")
    Outer.Nested<String> t98;

    @Written("Outer.Nested<Integer>")
    Outer.Nested<Integer> t99;

    @Written("Outer.Nested<?>")
    Outer.Nested<?> t100;

    @Written("Outer.Nested<? extends Number>")
    Outer.Nested<? extends Number> t101;

    @Written("Outer<Integer>.Sub")
    Outer<Integer>.Sub t102;

    @Written("Outer<String>.Sub")
    Outer<String>.Sub t103;

    @Written("List<Outer.Nested<String>>")
    List<Outer.Nested<String>> t104;

    @Written("List<? extends Outer.Nested<?>>")
    List<? extends Outer.Nested<?>> t105;
  }

  /** Each written type of the pool, reflected. */
  static Map<String, Type> pool() {
    Map<String, Type> pool = new LinkedHashMap<>();
    for (Field field : Types.class.getDeclaredFields()) {
      if (!field.isSynthetic()) { // coverage tools add their own fields
        pool.put(field.getAnnotation(Written.class).value(), field.getGenericType());
      }
    }
    return pool;
  }

  record Verdict(String source, String target, String javac) {}

  static List<Verdict> corpus() throws IOException {
    List<Verdict> verdicts = new ArrayList<>();
    try (InputStream in = TypeRefAssignableJavacTest.class.getResourceAsStream(CORPUS);
        BufferedReader reader =
            new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
      for (String line = reader.readLine(); line != null; line = reader.readLine()) {
        if (!line.startsWith("#") && !line.isBlank()) {
          String[] parts = line.split(" \\| ");
          verdicts.add(new Verdict(parts[1], parts[2], parts[0]));
        }
      }
    }
    return verdicts;
  }

  @Test
  void agrees_with_javac_on_every_pair() throws IOException {
    Map<String, Type> pool = pool();
    List<String> disagreements = new ArrayList<>();
    for (Verdict v : corpus()) {
      boolean expected = !v.javac().equals("no");
      boolean actual = TypeRef.of(pool.get(v.target())).isAssignableFrom(pool.get(v.source()));
      if (actual != expected) {
        disagreements.add(v.javac() + " | " + v.source() + " | " + v.target());
      }
    }
    assertThat(disagreements).isEmpty();
  }
}
