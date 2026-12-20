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

Java generics, resolved. Capture a type with TypeRef, then ask what its fields, methods, and supertypes really are.

One class — `TypeRef<T>`, with `TypeParameter<T>` as its helper for `where` — wraps `java.lang.reflect.Type` with a super-type-token constructor, generic-aware assignability, full type-variable resolution against a subtype hierarchy, and ergonomic type-argument extraction.

**📖 Documentation: [jwcarman.org/specular](https://jwcarman.org/specular/) · API reference: [javadoc.io](https://javadoc.io/doc/org.jwcarman/specular)**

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
abstract class Handler<T> { void handle(T value); }
class StringHandler extends Handler<String> {}

Parameter p = Handler.class.getMethod("handle", Object.class).getParameters()[0];
TypeRef<?> resolved = TypeRef.parameterType(p, StringHandler.class);
resolved.type();  // String.class (not the raw TypeVariable T)
```

## API

### Construction

```java
new TypeRef<List<String>>() {}          // super-type token (captures generic)
TypeRef.of(String.class)                // from a Class
TypeRef.of(someType)                    // from any java.lang.reflect.Type (returns TypeRef<?>)
```

Capturing a type variable — `new TypeRef<T>() {}` inside a generic method or class — throws
`IllegalArgumentException`. It captures `T` itself rather than the type it stands for, which
yields a reference nothing can use.

### Building parameterized types

When the argument type is only known at run time, build the parameterized type instead of
capturing it. Built types are interchangeable with captured ones, including as hash-based
cache keys:

```java
TypeRef<List<String>> list = TypeRef.listOf(TypeRef.of(String.class));
TypeRef.setOf(element)                  // Set<E>
TypeRef.optionalOf(element)             // Optional<E>
TypeRef.mapOf(keyRef, valueRef)         // Map<K, V>

TypeRef<Envelope<String>> env =         // any other generic class
    TypeRef.parameterized(Envelope.class, TypeRef.of(String.class));

list.equals(new TypeRef<List<String>>() {});  // true — and same hashCode
```

The raw class literal is a compile-time witness for `T`, so `parameterized(Set.class, e)`
won't compile into a `TypeRef<List<String>>`. Arity is checked at construction, and primitive
type arguments are rejected. What it cannot check is the identity and order of the arguments,
or `T` naming a *subtype* of `raw` — for those, use `where` below.

### Building typed references with no unchecked cast

`where` substitutes a type variable in a template capture. The static type comes from the
capture, so the compiler proves it rather than you asserting it — this is the path to reach
for when the declared type matters:

```java
static <E> TypeRef<Envelope<E>> envelopeOf(TypeRef<E> element) {
    return new TypeRef<Envelope<E>>() {}
        .where(new TypeParameter<>() {}, element)
        .resolved();
}

envelopeOf(TypeRef.of(String.class));  // TypeRef<Envelope<String>>, no cast anywhere
```

Chain `where` to fill several slots. `resolved()` is the terminal call: it throws if any
variable is still unresolved, so substituting some of a template's variables and forgetting
the rest fails where you wrote it instead of much later. Substituting a variable the type
doesn't mention is rejected outright. `unresolvedVariables()` reports what's left if you
want to check without throwing.

### Type introspection

```java
Type     type()      // the captured Type (may be Class or ParameterizedType)
Class<T> rawClass()  // erased raw class — e.g. Map.class for Map<String,Integer>
Class<?> erasure()   // JLS erasure, never throws — Object for <T>, Number for <N extends Number>

boolean isArray()  isPrimitive()  isParameterized()  isWildcard()  isTypeVariable()  isRaw()

TypeRef<T>           wrap()      // int -> Integer, void -> Void; anything else unchanged
TypeRef<T>           unwrap()    // Integer -> int, Void -> void; anything else unchanged
Optional<TypeRef<?>> ownerType() // Outer<String> for Outer<String>.Inner
List<TypeRef<?>>     upperBounds(), lowerBounds()  // of a wildcard or type variable
```

`rawClass()` returns `Class<T>`, not `Class<?>`, so you can narrow a value with the checked
`Class.cast` instead of writing an unchecked cast at the call site. The library's single
unchecked cast is isolated and documented in one method. It throws `IllegalArgumentException`
for a type with no single erased class, such as an unresolved type variable or `E[]`; use
`erasure()` when the type may hold one.

### Reflection-driven factories

```java
TypeRef<?> parameterType(Parameter p)                    // wraps p.getParameterizedType()
TypeRef<?> parameterType(Parameter p, Class<?> context)  // resolves T against context's hierarchy
TypeRef<?> returnType(Method m)
TypeRef<?> returnType(Method m, Class<?> context)
```

The `context`-aware overloads substitute type variables inherited from generic supertypes. Passing an unrelated context throws `IllegalArgumentException`.

### Type-variable resolution

```java
Optional<TypeRef<?>> typeArgument(Class<?> definingClass, int index)
TypeRef<?>           supertype(Class<?> supertype)
```

`typeArgument` pulls out a single bound type argument. `supertype` returns the fully-parameterized form of a supertype in this type's hierarchy, transitively. Both take any class, so they work on the `TypeRef<?>` the reflection-driven factories return: asking about a class the type does not extend gives `Optional.empty()` from `typeArgument` and `IllegalArgumentException` from `supertype`.

```java
TypeRef.of(StringHandler.class).typeArgument(Handler.class, 0);
// Optional[TypeRef<String>]

TypeRef.of(StringHandler.class).supertype(Handler.class);
// TypeRef<Handler<String>>
```

### Assignability

```java
boolean isAssignableFrom(Type other)
boolean isAssignableFrom(Class<?> other)
boolean isAssignableFrom(TypeRef<?> other)
```

True exactly when javac compiles `Target x = source;` (with or without an unchecked warning): widening, boxing, invariance, wildcards and capture, and raw types, checked against javac on 6,084 type pairs. A type variable is one fixed, unknown type: assignable to its bounds, and only itself assignable to it.

## When to use

| Need | Use |
|------|-----|
| Pass a generic type at runtime | `TypeRef<T>` |
| Check if value of type X fits parameter of type Y (generic-aware) | `ref.isAssignableFrom(other)` |
| Pull `String` out of `StringHandler implements Handler<String>` | `TypeRef.of(StringHandler.class).typeArgument(Handler.class, 0)` |
| Get the full `Handler<String>` view, not just `String` | `TypeRef.of(StringHandler.class).supertype(Handler.class)` |
| Resolve a method parameter's type in a concrete subtype context | `TypeRef.parameterType(parameter, subtype)` |

### Comparison to alternatives

- **Jackson `TypeReference<T>`** — captures generic types but framework-specific, no assignability / type-argument helpers.
- **Guava `TypeToken<T>`** — closest peer. Bigger API surface. Requires all of Guava as a dep.
- **Spring `ResolvableType`** — Spring-only, tightly coupled to the framework.
- **CDI `TypeLiteral<T>`** — CDI-only.

Specular aims to be the minimal, framework-neutral option: one small API, no runtime dependencies.

## Requirements

- Java 21+
- No runtime dependencies

## Acknowledgements

Mutation testing runs on [PIT](https://pitest.org) with [Arcmutate](https://www.arcmutate.com),
which reports surviving mutants on every pull request. Arcmutate provides Specular's licence free
of charge. Thank you.

## License

Apache License 2.0
