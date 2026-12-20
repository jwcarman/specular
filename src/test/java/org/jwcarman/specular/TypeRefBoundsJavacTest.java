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
import java.lang.reflect.ParameterizedType;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Date;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.stream.BaseStream;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Test;

/**
 * Holds {@code parameterized} to javac. {@code bounds-javac.txt} lists thousands of parameterized
 * types with javac's verdict on each — whether a field of that type compiles — and every one must
 * get the same answer here: a type javac rejects throws, a type it accepts does not.
 *
 * <p>{@link BoundsCorpusGeneratorTest} writes the file by asking javac about every declaration; run
 * it to regenerate the verdicts, or after adding a fixture class or an argument field here to grow
 * the corpus.
 */
@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
class TypeRefBoundsJavacTest {

  // ---- fixtures: the generic classes the declarations parameterize -----------------------------

  static class Node<T extends Comparable<T>> {}

  static class Pair<A, B extends A> {}

  static class Chain<A, B extends A, C extends B> {}

  static class Base<T extends Base<T>> {}

  static class Sub extends Base<Sub> {}

  static class SubSub extends Sub {}

  static class Foo<X> implements Comparable<Foo<X>> {
    @Override
    public int compareTo(Foo<X> other) {
      return 0;
    }
  }

  static class Box<T extends Number> implements Comparable<Box<T>> {
    @Override
    public int compareTo(Box<T> other) {
      return 0;
    }
  }

  static class LS<T extends List<String>> {}

  static class StrList extends ArrayList<String> {
    private static final long serialVersionUID = 1L;
  }

  static class PL2<A, B extends List<? extends A>> {}

  static class Num<T extends Number> {}

  static class Multi<T extends Number & Comparable<T>> {}

  static class NBox<T extends Comparable<? super T>> {}

  static class Ser<T extends Serializable> {}

  static class Ifc<T extends Runnable> {}

  static final class Fin {}

  static class Open {}

  static class SupB<A, B extends Comparable<A>> {}

  static class Rec<T extends Rec<T> & Comparable<T>> {}

  static class RecImpl extends Rec<RecImpl> implements Comparable<RecImpl> {
    @Override
    public int compareTo(RecImpl other) {
      return 0;
    }
  }

  static class Lst<E, L extends List<E>> {}

  static class Mp<K extends Comparable<K>, V extends Collection<K>> {}

  static class Sup<A extends Number, B extends Comparable<? super A>> {}

  static class Ext<A, B extends Map<A, ? extends A>> {}

  static class ArrayBound<T extends List<? extends Number[]>> {}

  static class GenericArrayBound<T extends List<? extends List<?>[]>> {}

  static class PrimitiveArrayBound<T extends List<? extends int[]>> {}

  static class CloneableBound<T extends Cloneable> {}

  static class StringListArrayBound<T extends List<? extends List<String>[]>> {}

  static class BaseArrayBound<T extends List<? extends Base<Sub>[]>> {}

  /** Raw on purpose: its supertypes reach ArrayList's variables unbound. */
  @SuppressWarnings("rawtypes") // the raw supertype is the point of this fixture
  static class RawList extends ArrayList {
    private static final long serialVersionUID = 1L;
  }

  static class ExtendsNumberListBound<T extends List<? extends Number>> {}

  static class RunnableArrayListBound<T extends List<? extends Runnable[]>> {}

  static class Holder<T> {
    class Inner {}
  }

  static class InnerBound<T extends Holder<Integer>.Inner> {}

  static class CapBound<T extends Num<? extends Number>> {}

  static class SuperListBound<T extends List<? super Integer>> {}

  static class ArrayListBound<T extends ArrayList<Integer>> {}

  static class RunnableListBound<T extends List<? extends Runnable>> {}

  static class OpenBound<T extends Open> {}

  static class FinBound<T extends Fin> {}

  static class ObjectArrayBound<T extends List<? extends Object[]>> {}

  static class NestedArrayBound<T extends List<? extends Number[][]>> {}

  static class MapBound<T extends Map<String, ?>> {}

  static class SuperMapBound<T extends Map<? super Integer, ? extends Number>> {}

  static class ComparableListBound<T extends List<? extends Comparable<?>>> {}

  static class NumberListListBound<T extends List<? extends List<? extends Number>>> {}

  static class NumberListMapBound<T extends Map<String, ? extends List<? extends Number>>> {}

  static class ClassListBound<T extends List<? extends Class<?>>> {}

  static class EnumComparableListBound<T extends List<? extends Comparable<? extends Enum<?>>>> {}

  /**
   * A bound naming a static nested class of the bounded class itself: {@code Item} does not see
   * {@code T}, so {@code T}'s argument is no type argument of {@code Item}.
   */
  static class SelfItemBound<T extends List<? extends SelfItemBound.Item<?>>> {
    static class Item<U> {}
  }

  static class ItemBound<T extends SelfItemBound.Item<? extends Number>> {}

  static final Map<String, Class<?>> CLASSES =
      Map.ofEntries(
          Map.entry("Node", Node.class),
          Map.entry("Pair", Pair.class),
          Map.entry("Chain", Chain.class),
          Map.entry("Base", Base.class),
          Map.entry("Foo", Foo.class),
          Map.entry("Box", Box.class),
          Map.entry("LS", LS.class),
          Map.entry("PL2", PL2.class),
          Map.entry("Num", Num.class),
          Map.entry("Multi", Multi.class),
          Map.entry("NBox", NBox.class),
          Map.entry("Ser", Ser.class),
          Map.entry("Ifc", Ifc.class),
          Map.entry("SupB", SupB.class),
          Map.entry("Rec", Rec.class),
          Map.entry("Lst", Lst.class),
          Map.entry("Mp", Mp.class),
          Map.entry("Sup", Sup.class),
          Map.entry("Ext", Ext.class),
          Map.entry("ArrayBound", ArrayBound.class),
          Map.entry("GenericArrayBound", GenericArrayBound.class),
          Map.entry("PrimitiveArrayBound", PrimitiveArrayBound.class),
          Map.entry("CloneableBound", CloneableBound.class),
          Map.entry("MapBound", MapBound.class),
          Map.entry("SuperMapBound", SuperMapBound.class),
          Map.entry("StringListArrayBound", StringListArrayBound.class),
          Map.entry("BaseArrayBound", BaseArrayBound.class),
          Map.entry("ExtendsNumberListBound", ExtendsNumberListBound.class),
          Map.entry("RunnableArrayListBound", RunnableArrayListBound.class),
          Map.entry("InnerBound", InnerBound.class),
          Map.entry("CapBound", CapBound.class),
          Map.entry("SuperListBound", SuperListBound.class),
          Map.entry("ArrayListBound", ArrayListBound.class),
          Map.entry("RunnableListBound", RunnableListBound.class),
          Map.entry("OpenBound", OpenBound.class),
          Map.entry("FinBound", FinBound.class),
          Map.entry("ObjectArrayBound", ObjectArrayBound.class),
          Map.entry("NestedArrayBound", NestedArrayBound.class),
          Map.entry("ComparableListBound", ComparableListBound.class),
          Map.entry("NumberListListBound", NumberListListBound.class),
          Map.entry("NumberListMapBound", NumberListMapBound.class),
          Map.entry("ClassListBound", ClassListBound.class),
          Map.entry("EnumComparableListBound", EnumComparableListBound.class),
          Map.entry("SelfItemBound", SelfItemBound.class),
          Map.entry("ItemBound", ItemBound.class),
          Map.entry("EnumSet", EnumSet.class),
          Map.entry("EnumMap", EnumMap.class),
          Map.entry("BaseStream", BaseStream.class));

  /** Arguments written as a bare generic class: raw, so captured with {@code of(Class)}. */
  static final Map<String, Class<?>> RAW =
      Map.ofEntries(
          Map.entry("Comparable", Comparable.class),
          Map.entry("Enum", Enum.class),
          Map.entry("Foo", Foo.class),
          Map.entry("Box", Box.class),
          Map.entry("Base", Base.class),
          Map.entry("ArrayList", ArrayList.class),
          Map.entry("List", List.class),
          Map.entry("Rec", Rec.class),
          Map.entry("Map", Map.class),
          Map.entry("HashMap", HashMap.class),
          Map.entry("Set", Set.class),
          Map.entry("Collection", Collection.class),
          Map.entry("Stream", Stream.class));

  // ---- the arguments: each field's type argument, keyed by how it is written ------------------

  @Retention(RetentionPolicy.RUNTIME)
  @Target(ElementType.FIELD)
  @interface Written {
    String value();
  }

  static class Args {
    @Written("?")
    List<?> a0;

    @Written("? extends ArrayList<String>")
    List<? extends ArrayList<String>> a1;

    @Written("? extends Box<?>")
    List<? extends Box<?>> a2;

    @Written("? extends Comparable<?>")
    List<? extends Comparable<?>> a3;

    @Written("? extends Comparable<String>")
    List<? extends Comparable<String>> a4;

    @Written("? extends Enum<?>")
    List<? extends Enum<?>> a5;

    @Written("? extends Fin")
    List<? extends Fin> a6;

    @Written("? extends Foo<?>")
    List<? extends Foo<?>> a7;

    @Written("? extends Integer")
    List<? extends Integer> a8;

    @Written("? extends List<Integer>")
    List<? extends List<Integer>> a9;

    @Written("? extends List<String>")
    List<? extends List<String>> a10;

    @Written("? extends Number")
    List<? extends Number> a11;

    @Written("? extends Number[]")
    List<? extends Number[]> a12;

    @Written("? extends Open")
    List<? extends Open> a13;

    @Written("? extends RecImpl")
    List<? extends RecImpl> a14;

    @Written("? extends Runnable")
    List<? extends Runnable> a15;

    @Written("? extends String")
    List<? extends String> a16;

    @Written("? extends Sub")
    List<? extends Sub> a17;

    @Written("? super ArrayList<String>")
    List<? super ArrayList<String>> a18;

    @Written("? super Integer")
    List<? super Integer> a19;

    @Written("? super Number")
    List<? super Number> a20;

    @Written("? super RecImpl")
    List<? super RecImpl> a21;

    @Written("? super String")
    List<? super String> a22;

    @Written("? super Sub")
    List<? super Sub> a23;

    @Written("? super TimeUnit")
    List<? super TimeUnit> a24;

    @Written("ArrayList<Integer>")
    List<ArrayList<Integer>> a25;

    @Written("ArrayList<String>")
    List<ArrayList<String>> a26;

    @Written("Base<Sub>")
    List<Base<Sub>> a27;

    @Written("Box<?>")
    List<Box<?>> a28;

    @Written("Box<Integer>")
    List<Box<Integer>> a29;

    @Written("Collection<Integer>")
    List<Collection<Integer>> a30;

    @Written("Comparable<Integer>")
    List<Comparable<Integer>> a31;

    @Written("Comparable<Number>")
    List<Comparable<Number>> a32;

    @Written("Comparable<Object>")
    List<Comparable<Object>> a33;

    @Written("Comparable<String>")
    List<Comparable<String>> a34;

    @Written("Date")
    List<Date> a35;

    @Written("Enum<?>")
    List<Enum<?>> a36;

    @Written("Fin")
    List<Fin> a37;

    @Written("Foo<?>")
    List<Foo<?>> a38;

    @Written("Foo<String>")
    List<Foo<String>> a39;

    @Written("HashMap<Number,Integer>")
    List<HashMap<Number, Integer>> a40;

    @Written("IntStream")
    List<IntStream> a41;

    @Written("Integer")
    List<Integer> a42;

    @Written("Integer[]")
    List<Integer[]> a43;

    @Written("List<? extends Number>")
    List<List<? extends Number>> a44;

    @Written("List<? extends String>")
    List<List<? extends String>> a45;

    @Written("List<Integer>")
    List<List<Integer>> a46;

    @Written("List<Number>")
    List<List<Number>> a47;

    @Written("List<String>")
    List<List<String>> a48;

    @Written("Map<Integer,Integer>")
    List<Map<Integer, Integer>> a49;

    @Written("Map<Number,Number>")
    List<Map<Number, Number>> a50;

    @Written("Number")
    List<Number> a51;

    @Written("Number[]")
    List<Number[]> a52;

    @Written("Object")
    List<Object> a53;

    @Written("Object[]")
    List<Object[]> a54;

    @Written("Open")
    List<Open> a55;

    @Written("Rec<RecImpl>")
    List<Rec<RecImpl>> a56;

    @Written("RecImpl")
    List<RecImpl> a57;

    @Written("Runnable")
    List<Runnable> a58;

    @Written("List<Integer[]>")
    List<List<Integer[]>> listOfIntegerArrays;

    @Written("List<String[]>")
    List<List<String[]>> listOfStringArrays;

    @Written("List<int[]>")
    List<List<int[]>> listOfIntArrays;

    @Written("List<long[]>")
    List<List<long[]>> listOfLongArrays;

    @Written("List<List<String>[]>")
    List<List<List<String>[]>> listOfGenericArrays;

    @Written("? extends List<Integer[]>")
    List<? extends List<Integer[]>> extendsListOfIntegerArrays;

    @Written("? extends List<int[]>")
    List<? extends List<int[]>> extendsListOfIntArrays;

    @Written("HashMap<String, ?>")
    List<HashMap<String, ?>> hashMapOfStringToAnything;

    @Written("Map<Integer, ?>")
    List<Map<Integer, ?>> mapOfIntegerToAnything;

    @Written("Map<Object, Integer>")
    List<Map<Object, Integer>> mapOfObjectToInteger;

    @Written("HashMap<Number, ? extends Integer>")
    List<HashMap<Number, ? extends Integer>> hashMapOfNumberToExtendsInteger;

    @Written("? extends Map<String, ?>")
    List<? extends Map<String, ?>> extendsMapOfStringToAnything;

    @Written("? extends Map<Integer, Integer>")
    List<? extends Map<Integer, Integer>> extendsMapOfIntegerToInteger;

    @Written("Cloneable")
    List<Cloneable> cloneable;

    @Written("? extends Cloneable")
    List<? extends Cloneable> extendsCloneable;

    @Written("Holder<Integer>.Inner")
    List<Holder<Integer>.Inner> x00;

    @Written("Holder<String>.Inner")
    List<Holder<String>.Inner> x01;

    @Written("? extends Holder<String>.Inner")
    List<? extends Holder<String>.Inner> x02;

    @Written("? extends Holder<Integer>.Inner")
    List<? extends Holder<Integer>.Inner> x03;

    @Written("Num<?>")
    List<Num<?>> x04;

    @Written("Num<? super Integer>")
    List<Num<? super Integer>> x05;

    @Written("Num<Integer>")
    List<Num<Integer>> x06;

    @Written("? extends Num<?>")
    List<? extends Num<?>> x07;

    @Written("Num<? extends Integer>")
    List<Num<? extends Integer>> x08;

    @Written("List<? super Number>")
    List<List<? super Number>> x09;

    @Written("List<? super Integer>")
    List<List<? super Integer>> x10;

    @Written("List<?>")
    List<List<?>> x11;

    @Written("List<? extends Integer>")
    List<List<? extends Integer>> x12;

    @Written("List<? extends Runnable>")
    List<List<? extends Runnable>> x13;

    @Written("List<Thread>")
    List<List<Thread>> x14;

    @Written("? extends Collection<? extends Number>")
    List<? extends Collection<? extends Number>> x15;

    @Written("? extends Collection<String>")
    List<? extends Collection<String>> x16;

    @Written("? super ArrayList<Integer>")
    List<? super ArrayList<Integer>> x17;

    @Written("List<Runnable[]>")
    List<List<Runnable[]>> x18;

    @Written("? extends List<Runnable[]>")
    List<? extends List<Runnable[]>> x19;

    @Written("? extends List<Object[]>")
    List<? extends List<Object[]>> x20;

    @Written("? extends List<Serializable[]>")
    List<? extends List<Serializable[]>> x21;

    @Written("? extends List<Cloneable>")
    List<? extends List<Cloneable>> x22;

    @Written("List<int[][]>")
    List<List<int[][]>> x23;

    @Written("? extends List<int[][]>")
    List<? extends List<int[][]>> x24;

    @Written("List<Integer[][]>")
    List<List<Integer[][]>> x25;

    @Written("List<Object[][]>")
    List<List<Object[][]>> x26;

    @Written("? extends List<Runnable[][]>")
    List<? extends List<Runnable[][]>> x27;

    @Written("List<ArrayList<String>[]>")
    List<List<ArrayList<String>[]>> x28;

    @Written("List<Object[]>")
    List<List<Object[]>> x29;

    @Written("? extends List<List<String>[]>")
    List<? extends List<List<String>[]>> x30;

    @Written("? extends Comparable<Integer>")
    List<? extends Comparable<Integer>> x31;

    @Written("? extends Serializable")
    List<? extends Serializable> x32;

    @Written("? extends Thread")
    List<? extends Thread> x33;

    @Written("? extends Iterable<String>")
    List<? extends Iterable<String>> x34;

    @Written("? extends CharSequence")
    List<? extends CharSequence> x35;

    @Written("? extends List<? super Integer>")
    List<? extends List<? super Integer>> y00;

    @Written("? extends List<? super Number>")
    List<? extends List<? super Number>> y01;

    @Written("? extends List<? super String>")
    List<? extends List<? super String>> y02;

    @Written("? extends List<? extends String>")
    List<? extends List<? extends String>> y03;

    @Written("? extends List<? extends Integer>")
    List<? extends List<? extends Integer>> y04;

    @Written("? extends List<?>")
    List<? extends List<?>> y05;

    @Written("? extends List<? extends Object>")
    List<? extends List<? extends Object>> y06;

    @Written("? extends List<? extends Runnable>")
    List<? extends List<? extends Runnable>> y07;

    @Written("? extends List<? extends Cloneable>")
    List<? extends List<? extends Cloneable>> y08;

    @Written("? extends List<? extends Runnable[]>")
    List<? extends List<? extends Runnable[]>> y09;

    @Written("? extends List<? extends int[]>")
    List<? extends List<? extends int[]>> y10;

    @Written("? extends List<? extends long[]>")
    List<? extends List<? extends long[]>> y11;

    @Written("? extends List<? extends Integer[]>")
    List<? extends List<? extends Integer[]>> y12;

    @Written("? super List<? extends Number>")
    List<? super List<? extends Number>> y13;

    @Written("? extends List<? super Integer[]>")
    List<? extends List<? super Integer[]>> y14;

    @Written("? extends List<? super Object[]>")
    List<? extends List<? super Object[]>> y15;

    @Written("RawList")
    List<RawList> y16;

    @Written("? extends RawList")
    List<? extends RawList> y17;

    @Written("? super RawList")
    List<? super RawList> y18;

    @Written("List<StrList[]>")
    List<List<StrList[]>> z00;

    @Written("? extends List<StrList[]>")
    List<? extends List<StrList[]>> z01;

    @Written("List<Sub[]>")
    List<List<Sub[]>> z02;

    @Written("List<StrList[][]>")
    List<List<StrList[][]>> z03;

    @Written("List<List<Integer>>")
    List<List<List<Integer>>> n00;

    @Written("List<ArrayList<Integer>>")
    List<List<ArrayList<Integer>>> n01;

    @Written("List<List<String>>")
    List<List<List<String>>> n02;

    @Written("List<TimeUnit>")
    List<List<TimeUnit>> n03;

    @Written("List<Class<Integer>>")
    List<List<Class<Integer>>> n04;

    @Written("List<Class<? extends Number>>")
    List<List<Class<? extends Number>>> n05;

    @Written("List<Object>")
    List<List<Object>> n06;

    @Written("Map<String,List<Integer>>")
    List<Map<String, List<Integer>>> n07;

    @Written("Map<String,ArrayList<Integer>>")
    List<Map<String, ArrayList<Integer>>> n08;

    @Written("Map<String,List<String>>")
    List<Map<String, List<String>>> n09;

    @Written("Map<Object,List<Integer>>")
    List<Map<Object, List<Integer>>> n10;

    @Written("List<List<List<Integer>>>")
    List<List<List<List<Integer>>>> n11;

    @Written("? extends List<List<Integer>>")
    List<? extends List<List<Integer>>> n12;

    @Written("List<? extends Enum<TimeUnit>>")
    List<List<? extends Enum<TimeUnit>>> n13;

    @Written("List<List>")
    @SuppressWarnings("rawtypes") // a raw type is one of the cases javac judges
    List<List<List>> n14;

    @Written("List<SelfItemBound.Item<String>>")
    List<List<SelfItemBound.Item<String>>> s00;

    @Written("List<SelfItemBound.Item<?>>")
    List<List<SelfItemBound.Item<?>>> s01;

    @Written("SelfItemBound.Item<Integer>")
    List<SelfItemBound.Item<Integer>> s02;

    @Written("SelfItemBound.Item<String>")
    List<SelfItemBound.Item<String>> s03;

    @Written("? extends SelfItemBound.Item<?>")
    List<? extends SelfItemBound.Item<?>> s04;

    @Written("List<? super String>")
    List<List<? super String>> w00;

    @Written("List<? super Object>")
    List<List<? super Object>> w01;

    @Written("List<? super Long>")
    List<List<? super Long>> w02;

    @Written("Set<Integer>")
    List<Set<Integer>> a59;

    @Written("StrList")
    List<StrList> a60;

    @Written("Stream<String>")
    List<Stream<String>> a61;

    @Written("String")
    List<String> a62;

    @Written("Sub")
    List<Sub> a63;

    @Written("SubSub")
    List<SubSub> a64;

    @Written("Thread")
    List<Thread> a65;

    @Written("Thread.State")
    List<Thread.State> a66;

    @Written("TimeUnit")
    List<TimeUnit> a67;

    @Written("int[]")
    List<int[]> a68;
  }

  @Test
  void every_declaration_gets_javacs_verdict() throws IOException {
    Map<String, TypeRef<?>> arguments = new HashMap<>();
    for (Field field : Args.class.getDeclaredFields()) {
      if (field.isSynthetic()) {
        continue; // coverage tools add their own fields
      }
      arguments.put(
          field.getAnnotation(Written.class).value(),
          TypeRef.of(((ParameterizedType) field.getGenericType()).getActualTypeArguments()[0]));
    }
    RAW.forEach((name, raw) -> arguments.put(name, TypeRef.of(raw)));

    List<String> disagreements = new ArrayList<>();
    int checked = 0;
    for (String line : lines()) {
      boolean javacAccepts = line.startsWith("accept ");
      String declaration = line.substring(line.indexOf(' ') + 1);
      Class<?> raw = CLASSES.get(declaration.substring(0, declaration.indexOf('<')));
      TypeRef<?>[] typeArguments =
          splitArguments(
                  declaration.substring(declaration.indexOf('<') + 1, declaration.length() - 1))
              .stream()
              .map(arguments::get)
              .toArray(TypeRef<?>[]::new);
      boolean accepted;
      try {
        TypeRef.parameterized(raw, typeArguments);
        accepted = true;
      } catch (IllegalArgumentException rejected) {
        accepted = false;
      }
      if (accepted != javacAccepts) {
        disagreements.add((javacAccepts ? "javac accepts " : "javac rejects ") + declaration);
      }
      checked++;
    }
    assertThat(checked).isGreaterThan(3000);
    assertThat(disagreements).isEmpty();
  }

  private static List<String> lines() throws IOException {
    List<String> lines = new ArrayList<>();
    try (InputStream in = TypeRefBoundsJavacTest.class.getResourceAsStream("bounds-javac.txt");
        BufferedReader reader =
            new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
      String line;
      while ((line = reader.readLine()) != null) {
        if (!line.isBlank() && !line.startsWith("#")) {
          lines.add(line);
        }
      }
    }
    return lines;
  }

  /** Splits at the commas between arguments, not those inside an argument's own brackets. */
  static List<String> splitArguments(String arguments) {
    List<String> parts = new ArrayList<>();
    int depth = 0;
    int start = 0;
    for (int i = 0; i < arguments.length(); i++) {
      char c = arguments.charAt(i);
      if (c == '<') {
        depth++;
      } else if (c == '>') {
        depth--;
      } else if (c == ',' && depth == 0) {
        parts.add(arguments.substring(start, i).trim());
        start = i + 1;
      }
    }
    parts.add(arguments.substring(start).trim());
    return parts;
  }
}
