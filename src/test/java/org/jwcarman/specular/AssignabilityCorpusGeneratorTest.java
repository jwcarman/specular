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
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.spi.ToolProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

/**
 * Regenerates {@code assignability-javac.txt}: asks javac, for every ordered pair of the types in
 * {@link TypeRefAssignableJavacTest.Types}, whether {@code T x = s;} compiles for an {@code s} of
 * type {@code S}.
 *
 * <p>Run with {@code mvn test -Dtest=AssignabilityCorpusGeneratorTest
 * -Dspecular.regenerateAssignability=true}.
 */
@EnabledIfSystemProperty(named = "specular.regenerateAssignability", matches = "true")
class AssignabilityCorpusGeneratorTest {

  private static final Path CORPUS =
      Path.of("src/test/resources/org/jwcarman/specular/" + TypeRefAssignableJavacTest.CORPUS);

  /** A diagnostic in javac's raw form: {@code AssignProbe.java:12:5: compiler.err.…: …}. */
  private static final Pattern DIAGNOSTIC =
      Pattern.compile("AssignProbe\\.java:(\\d+):\\d+: (compiler\\.(?:err|warn)\\.[\\w.]+)(.*)");

  private static final List<String> IMPORTS =
      List.of(
          "java.io.Serializable",
          "java.util.ArrayList",
          "java.util.Collection",
          "java.util.HashMap",
          "java.util.List",
          "java.util.Map",
          "java.util.concurrent.TimeUnit",
          "org.jwcarman.specular.TypeRefAssignableJavacTest.Outer");

  @Test
  void regenerate() throws IOException, URISyntaxException {
    List<String> pool = new ArrayList<>(TypeRefAssignableJavacTest.pool().keySet());
    List<String[]> pairs = new ArrayList<>();
    for (String source : pool) {
      for (String target : pool) {
        pairs.add(new String[] {source, target});
      }
    }

    StringBuilder probe = new StringBuilder("package org.jwcarman.specular;\n");
    IMPORTS.forEach(name -> probe.append("import ").append(name).append(";\n"));
    int firstLine = probe.toString().split("\n", -1).length + 1;
    probe.append("class AssignProbe<N extends Number, T, L extends List<String>> {\n");
    for (int i = 0; i < pairs.size(); i++) {
      probe
          .append("  void m")
          .append(i)
          .append("(")
          .append(pairs.get(i)[0])
          .append(" s) { ")
          .append(pairs.get(i)[1])
          .append(" x = s; }\n");
    }
    probe.append("}\n");

    Path work = Files.createTempDirectory("assign-probe");
    Path file = work.resolve("AssignProbe.java");
    Files.writeString(file, probe, StandardCharsets.UTF_8);
    StringWriter output = new StringWriter();
    ToolProvider javac =
        ToolProvider.findFirst("javac")
            .orElseThrow(() -> new IllegalStateException("no javac: run this on a JDK"));
    int status =
        javac.run(
            new PrintWriter(output),
            new PrintWriter(output),
            "-XDrawDiagnostics",
            "-Xlint:unchecked",
            "-proc:none",
            "-Xmaxerrs",
            "1000000",
            "-Xmaxwarns",
            "1000000",
            "-classpath",
            classpath(),
            "-d",
            work.resolve("classes").toString(),
            file.toString());
    assertThat(status).as("javac status:%n%s", output).isLessThanOrEqualTo(1);

    Map<Integer, String> verdicts = new HashMap<>();
    for (String line : output.toString().split("\\R")) {
      Matcher d = DIAGNOSTIC.matcher(line);
      if (d.find()) {
        int pair = Integer.parseInt(d.group(1)) - firstLine;
        if (d.group(2).startsWith("compiler.err")) {
          assertThat(d.group(2)).as(line).isEqualTo("compiler.err.prob.found.req");
          verdicts.put(pair, "no");
        } else {
          assertThat(d.group(3)).as(line).contains("unchecked");
          verdicts.putIfAbsent(pair, "unchecked");
        }
      }
    }

    List<String> lines = new ArrayList<>();
    lines.add(
        "# javac's verdict on T x = s for an s of type S, from AssignabilityCorpusGeneratorTest"
            + " with javac "
            + Runtime.version()
            + ".");
    lines.add("# verdict | S | T. yes: compiles; unchecked: only with an unchecked warning; no.");
    lines.add(
        "# Regenerate: mvn test -Dtest=AssignabilityCorpusGeneratorTest"
            + " -Dspecular.regenerateAssignability=true");
    for (int i = 0; i < pairs.size(); i++) {
      lines.add(
          verdicts.getOrDefault(i, "yes") + " | " + pairs.get(i)[0] + " | " + pairs.get(i)[1]);
    }
    Files.write(CORPUS, lines, StandardCharsets.UTF_8);
    assertThat(verdicts).containsValues("no", "unchecked");
  }

  /** The compiled tests, where the fixtures live. */
  private static String classpath() throws URISyntaxException {
    URI tests =
        TypeRefAssignableJavacTest.class
            .getProtectionDomain()
            .getCodeSource()
            .getLocation()
            .toURI();
    return Path.of(tests) + File.pathSeparator + System.getProperty("java.class.path");
  }
}
