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

import java.io.File;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.lang.reflect.Field;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.spi.ToolProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

/**
 * Regenerates {@code bounds-javac.txt}, the javac verdicts {@link TypeRefBoundsJavacTest} holds
 * {@code parameterized} to. It is skipped unless asked for:
 *
 * <pre>
 * mvn test -Dtest=BoundsCorpusGeneratorTest -Dspecular.regenerateBounds=true
 * </pre>
 *
 * <p>Each declaration is a field of a parameterized type, built from the fixtures and the written
 * arguments of {@link TypeRefBoundsJavacTest}, and javac decides whether it compiles. To grow the
 * corpus, add a fixture class or an argument field there and run this again. Declarations are
 * compiled one batch per generic class, through the JDK's {@code javac} tool provider; if javac
 * crashes on a batch — it overflows its stack on some wildcard chains — each declaration in it is
 * compiled on its own.
 */
@EnabledIfSystemProperty(named = "specular.regenerateBounds", matches = "true")
class BoundsCorpusGeneratorTest {

  private static final Path CORPUS =
      Path.of("src/test/resources/org/jwcarman/specular/bounds-javac.txt");

  /** Classes taking one argument, tried with every written argument. */
  private static final List<String> ONE =
      List.of(
          "Node",
          "Base",
          "Foo",
          "Box",
          "LS",
          "Num",
          "Multi",
          "NBox",
          "Ser",
          "Ifc",
          "Rec",
          "EnumSet",
          "ArrayBound",
          "GenericArrayBound",
          "PrimitiveArrayBound",
          "CloneableBound",
          "MapBound",
          "SuperMapBound",
          "StringListArrayBound",
          "BaseArrayBound",
          "ExtendsNumberListBound",
          "RunnableArrayListBound",
          "InnerBound",
          "CapBound",
          "SuperListBound",
          "ArrayListBound",
          "RunnableListBound",
          "OpenBound",
          "FinBound",
          "ObjectArrayBound",
          "NestedArrayBound",
          "ComparableListBound",
          "NumberListListBound",
          "NumberListMapBound",
          "ClassListBound",
          "EnumComparableListBound",
          "SelfItemBound",
          "ItemBound");

  /** Classes taking two arguments, tried with every pair drawn from {@link #PAIRED}. */
  private static final List<String> TWO = List.of("Pair", "PL2", "SupB", "Lst", "Mp", "Sup", "Ext");

  private static final List<String> PAIRED =
      List.of(
          "String",
          "Integer",
          "Number",
          "Object",
          "Comparable<Integer>",
          "Comparable<Number>",
          "List<Integer>",
          "List<Number>",
          "ArrayList<Integer>",
          "List<? extends Number>",
          "Set<Integer>",
          "Map<Integer,Integer>",
          "?",
          "? extends Number",
          "? extends Integer",
          "? super Integer",
          "? super Number",
          "List");

  private static final List<String> CHAINED =
      List.of("Number", "Integer", "Object", "?", "? extends Number", "? super Integer");

  /** Declarations javac crashes on even alone, left out of the corpus and listed in its header. */
  private static final List<String> UNDECIDED = new ArrayList<>();

  private static final long JAVAC_STACK_BYTES = 512L * 1024 * 1024;

  /** A diagnostic in javac's raw form: {@code BoundsProbe.java:12:5: compiler.err.…: …}. */
  private static final Pattern ERROR =
      Pattern.compile("BoundsProbe\\.java:(\\d+):\\d+: (compiler\\.err\\.[\\w.]+)");

  /** The JDK classes the declarations name, imported by simple name. */
  private static final List<String> JDK_IMPORTS =
      List.of(
          "java.util.ArrayList",
          "java.util.Collection",
          "java.util.Date",
          "java.io.Serializable",
          "java.util.EnumMap",
          "java.util.EnumSet",
          "java.util.HashMap",
          "java.util.List",
          "java.util.Map",
          "java.util.Set",
          "java.util.concurrent.TimeUnit",
          "java.util.stream.BaseStream",
          "java.util.stream.IntStream",
          "java.util.stream.Stream");

  @Test
  void regenerate() throws IOException, URISyntaxException {
    List<String> declarations = declarations();
    Map<String, List<String>> byClass = new LinkedHashMap<>();
    for (String declaration : declarations) {
      byClass
          .computeIfAbsent(
              declaration.substring(0, declaration.indexOf('<')), k -> new ArrayList<>())
          .add(declaration);
    }
    Map<String, Boolean> verdicts = new TreeMap<>(Comparator.naturalOrder());
    for (List<String> batch : byClass.values()) {
      verdicts.putAll(verdicts(batch));
    }

    List<String> lines = new ArrayList<>();
    lines.add(
        "# javac's verdict on each declaration, from BoundsCorpusGeneratorTest with javac "
            + Runtime.version()
            + ".");
    lines.add(
        "# A type that javac rejects must make TypeRef.parameterized throw; one it accepts"
            + " must not.");
    lines.add(
        "# Regenerate: mvn test -Dtest=BoundsCorpusGeneratorTest -Dspecular.regenerateBounds=true");
    UNDECIDED.forEach(
        d -> lines.add("# javac crashes on this even alone, so it is left out: " + d));
    verdicts.entrySet().stream()
        .sorted(
            Comparator.comparing((Map.Entry<String, Boolean> e) -> rawName(e.getKey()))
                .thenComparing(Map.Entry::getKey))
        .forEach(e -> lines.add((e.getValue() ? "accept " : "reject ") + e.getKey()));
    Files.write(CORPUS, lines, StandardCharsets.UTF_8);

    assertThat(verdicts)
        .hasSize(declarations.size() - UNDECIDED.size())
        .containsValues(true, false);
  }

  /** Every declaration of the grid, in the written form {@code bounds-javac.txt} uses. */
  private static List<String> declarations() {
    List<String> arguments = new ArrayList<>(writtenArguments());
    arguments.addAll(TypeRefBoundsJavacTest.RAW.keySet());
    arguments.sort(Comparator.naturalOrder());

    List<String> declarations = new ArrayList<>();
    for (String raw : ONE) {
      arguments.forEach(a -> declarations.add(raw + "<" + a + ">"));
    }
    for (String raw : TWO) {
      for (String a : PAIRED) {
        PAIRED.forEach(b -> declarations.add(raw + "<" + a + ", " + b + ">"));
      }
    }
    for (String a : arguments) {
      declarations.add("EnumMap<" + a + ", String>");
      declarations.add("EnumMap<" + a + ", ?>");
    }
    for (String b : arguments) {
      for (String a : List.of("String", "Integer", "?")) {
        declarations.add("BaseStream<" + a + ", " + b + ">");
      }
    }
    for (String a : CHAINED) {
      for (String b : CHAINED) {
        CHAINED.forEach(c -> declarations.add("Chain<" + a + ", " + b + ", " + c + ">"));
      }
    }
    Set<String> known = new HashSet<>(arguments);
    for (String declaration : declarations) {
      String inside = declaration.substring(declaration.indexOf('<') + 1, declaration.length() - 1);
      for (String argument : TypeRefBoundsJavacTest.splitArguments(inside)) {
        assertThat(known).as("argument of %s", declaration).contains(argument);
      }
    }
    return declarations;
  }

  private static List<String> writtenArguments() {
    List<String> written = new ArrayList<>();
    for (Field field : TypeRefBoundsJavacTest.Args.class.getDeclaredFields()) {
      written.add(field.getAnnotation(TypeRefBoundsJavacTest.Written.class).value());
    }
    return written;
  }

  /**
   * javac's verdict on each declaration of one batch: compiled together, or one by one if javac
   * crashes on the batch.
   */
  private static Map<String, Boolean> verdicts(List<String> batch)
      throws IOException, URISyntaxException {
    try {
      return compile(batch);
    } catch (IllegalStateException crashed) {
      Map<String, Boolean> verdicts = new LinkedHashMap<>();
      for (String declaration : batch) {
        try {
          verdicts.putAll(compile(List.of(declaration)));
        } catch (IllegalStateException undecided) {
          // javac cannot decide this one at all: it has no verdict to record.
          UNDECIDED.add(declaration);
        }
      }
      return verdicts;
    }
  }

  private static Map<String, Boolean> compile(List<String> declarations)
      throws IOException, URISyntaxException {
    StringBuilder source = new StringBuilder("package org.jwcarman.specular;\n");
    JDK_IMPORTS.forEach(name -> source.append("import ").append(name).append(";\n"));
    for (Class<?> fixture : TypeRefBoundsJavacTest.class.getDeclaredClasses()) {
      source.append("import ").append(fixture.getCanonicalName()).append(";\n");
    }
    int firstLine = source.toString().split("\n", -1).length + 1;
    source.append("class BoundsProbe {\n");
    for (int i = 0; i < declarations.size(); i++) {
      source.append("  ").append(declarations.get(i)).append(" f").append(i).append(";\n");
    }
    source.append("}\n");

    Path work = Files.createTempDirectory("bounds-probe");
    Path file = work.resolve("BoundsProbe.java");
    Files.writeString(file, source, StandardCharsets.UTF_8);
    StringWriter output = new StringWriter();
    String[] arguments = {
      "-XDrawDiagnostics",
      "-proc:none",
      "-Xmaxerrs",
      "1000000",
      "-classpath",
      classpath(),
      "-d",
      work.resolve("classes").toString(),
      file.toString()
    };
    int status = runJavac(output, arguments);
    if (status > 1) {
      // 1 is "errors found"; anything higher is javac failing in itself.
      throw new IllegalStateException("javac exited with " + status + ":\n" + output);
    }

    Set<Integer> rejected = new HashSet<>();
    for (String line : output.toString().split("\\R")) {
      Matcher error = ERROR.matcher(line);
      if (error.find()) {
        assertThat(error.group(2)).as(line).isEqualTo("compiler.err.not.within.bounds");
        rejected.add(Integer.parseInt(error.group(1)) - firstLine);
      }
    }
    Map<String, Boolean> verdicts = new LinkedHashMap<>();
    for (int i = 0; i < declarations.size(); i++) {
      verdicts.put(declarations.get(i), !rejected.contains(i));
    }
    return verdicts;
  }

  /**
   * Runs javac on a thread with a deep stack: some wildcard chains recurse further than a test
   * thread's stack allows, though javac's own launcher copes.
   */
  private static int runJavac(StringWriter output, String... arguments) {
    ToolProvider javac =
        ToolProvider.findFirst("javac")
            .orElseThrow(() -> new IllegalStateException("no javac: run this on a JDK"));
    int[] status = new int[1];
    Thread thread =
        new Thread(
            null,
            () ->
                status[0] = javac.run(new PrintWriter(output), new PrintWriter(output), arguments),
            "javac",
            JAVAC_STACK_BYTES);
    thread.start();
    try {
      thread.join();
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException("interrupted waiting for javac", e);
    }
    return status[0];
  }

  /** The compiled tests, where the fixtures live. */
  private static String classpath() throws URISyntaxException {
    URI tests =
        TypeRefBoundsJavacTest.class.getProtectionDomain().getCodeSource().getLocation().toURI();
    return Path.of(tests) + File.pathSeparator + System.getProperty("java.class.path");
  }

  private static String rawName(String declaration) {
    return declaration.substring(0, declaration.indexOf('<'));
  }
}
