<h1>
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="docs/assets/logo/lockup-dark.svg">
    <img alt="Specular" src="docs/assets/logo/lockup.svg" width="420">
  </picture>
</h1>

[![CI](https://github.com/jwcarman/specular/actions/workflows/maven.yml/badge.svg)](https://github.com/jwcarman/specular/actions/workflows/maven.yml)
[![Maven Central](https://img.shields.io/maven-central/v/org.jwcarman/specular)](https://central.sonatype.com/namespace/org.jwcarman)
[![Javadoc](https://img.shields.io/badge/javadoc-API-blue)](https://jwcarman.org/specular/api/latest/)
[![License](https://img.shields.io/badge/License-Apache%202.0-blue.svg)](https://opensource.org/licenses/Apache-2.0)
[![Java](https://img.shields.io/badge/dynamic/xml?url=https://raw.githubusercontent.com/jwcarman/specular/main/pom.xml&query=//*[local-name()='java.release']/text()&label=Java&color=orange)](https://github.com/jwcarman/specular/blob/main/pom.xml)
[![CodeQL](https://github.com/jwcarman/specular/actions/workflows/codeql.yml/badge.svg)](https://github.com/jwcarman/specular/actions/workflows/codeql.yml)
[![OpenSSF Scorecard](https://api.scorecard.dev/projects/github.com/jwcarman/specular/badge)](https://scorecard.dev/viewer/?uri=github.com/jwcarman/specular)

[![Maintainability Rating](https://sonarcloud.io/api/project_badges/measure?project=jwcarman_specular&metric=sqale_rating)](https://sonarcloud.io/summary/new_code?id=jwcarman_specular)
[![Reliability Rating](https://sonarcloud.io/api/project_badges/measure?project=jwcarman_specular&metric=reliability_rating)](https://sonarcloud.io/summary/new_code?id=jwcarman_specular)
[![Security Rating](https://sonarcloud.io/api/project_badges/measure?project=jwcarman_specular&metric=security_rating)](https://sonarcloud.io/summary/new_code?id=jwcarman_specular)
[![Quality Gate Status](https://sonarcloud.io/api/project_badges/measure?project=jwcarman_specular&metric=alert_status)](https://sonarcloud.io/summary/new_code?id=jwcarman_specular)
[![Coverage](https://sonarcloud.io/api/project_badges/measure?project=jwcarman_specular&metric=coverage)](https://sonarcloud.io/summary/new_code?id=jwcarman_specular)

Java generics, resolved. Capture a type with `TypeRef`, then ask what its fields, methods, and
supertypes really are.

Erasure means a `Class` can't tell `List<String>` from `List<Order>`. Specular's `TypeRef<T>` can:
it captures the full generic type, resolves type variables against a concrete subtype, and
answers whether one type is assignable to another exactly as javac does, held to javac's own
verdict on thousands of cases. One small API, Java 21, no runtime dependencies.

**📖 Documentation: [jwcarman.org/specular](https://jwcarman.org/specular/) · API reference:
[javadoc.io](https://javadoc.io/doc/org.jwcarman/specular)**

## Installation

```xml
<dependency>
    <groupId>org.jwcarman</groupId>
    <artifactId>specular</artifactId>
    <version>0.6.0</version>
</dependency>
```

## Quick Start

**Capture a parameterized type:**
```java
import java.util.Map;
import org.jwcarman.specular.TypeRef;

TypeRef<Map<String, Integer>> ref = new TypeRef<>() {};
ref.type();       // ParameterizedType: Map<String, Integer>
ref.rawClass();   // Map.class, typed as Class<Map<String, Integer>>
```

**Check generic-aware assignability:**
```java
TypeRef<Map<String, Object>> target = new TypeRef<>() {};
target.isAssignableFrom(new TypeRef<Map<String, String>>() {});  // false — Java invariance
target.isAssignableFrom(new TypeRef<Map<String, Object>>() {});  // true
```

**Resolve a method parameter's type against a concrete subtype:**
```java
import java.lang.reflect.Parameter;
import org.jwcarman.specular.TypeRef;

interface Handler<T> { void handle(T value); }
class StringHandler implements Handler<String> { public void handle(String value) {} }

Parameter p = Handler.class.getMethod("handle", Object.class).getParameters()[0];
TypeRef.parameterType(p, StringHandler.class).type();  // String.class, not the variable T
```

## Learn more

- [Getting Started](https://jwcarman.org/specular/guides/getting-started/): the problem it
  solves, capturing a type, and the questions you can ask of it
- [Naming a Type](https://jwcarman.org/specular/guides/naming-a-type/): capturing, building
  (`listOf`, `parameterized`), reading from reflection, and `where` for generic methods with no
  unchecked cast
- [Resolving Type Variables](https://jwcarman.org/specular/guides/resolving/): supertypes,
  members against a context, and what happens when a variable can't be resolved
- [Assignability](https://jwcarman.org/specular/guides/assignability/): `isAssignableFrom` and
  `isAssignableTo`, and how they match javac
- [Using References as Keys](https://jwcarman.org/specular/guides/cache-keys/): equal across
  JDK, Guava, Gson and Jackson types, so they work in a registry
- [Recipes](https://jwcarman.org/specular/guides/recipes/): handlers, container element types,
  primitives and generic methods
- [Choosing a Library](https://jwcarman.org/specular/guides/alternatives/): Specular next to
  Guava's `TypeToken`, Spring's `ResolvableType`, Jackson's `TypeReference` and CDI's
  `TypeLiteral`

## Requirements

- Java 21+
- No runtime dependencies

## Acknowledgements

Mutation testing runs on [PIT](https://pitest.org) with [Arcmutate](https://www.arcmutate.com),
which reports surviving mutants on every pull request. Arcmutate provides Specular's licence free
of charge. Thank you.

## License

Apache License 2.0
