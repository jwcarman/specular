# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

### Changed

- Releases are built on `org.jwcarman:oss-parent` and the shared release workflow: each one carries a CycloneDX SBOM (`specular-<version>-cyclonedx.json`, on Maven Central and the GitHub release) and SLSA build provenance. The jar itself is unchanged.
- Built on oss-parent 1.3.0 and the shared workflows 1.5.1. Each green build of `main` is published as a `-SNAPSHOT` to Maven Central's snapshot repository, `https://central.sonatype.com/repository/maven-snapshots/`.

### Documentation

- `llms.txt` and `context7.json` for coding agents, and the docs site serves `/llms.txt`, `/llms-full.txt` and a Markdown copy of each page.
- The guides show imports and a Gradle dependency, and Getting Started says what Specular does not do: lambdas' type arguments, annotations on type arguments, creating instances, inferring type arguments from a call, and checking a collection's elements.
- API docs for each release are published at `https://jwcarman.org/specular/api/`.
- A link to the docs site shared on LinkedIn, Slack or X shows a title, a description and a share image, and the site counts page views with Cloudflare Web Analytics, which sets no cookies.
- Mutation testing runs PIT with [Arcmutate](https://www.arcmutate.com), which provides Specular's licence free of charge.

## [0.6.0] - 2026-12-16

### Changed

- **No more runtime dependencies.** Apache Commons Lang is gone; Specular needs only `java.base`. Nothing in the public API changes. If your code uses Commons Lang and was getting it through Specular, declare it yourself.
- **`isAssignableFrom` and `isAssignableTo` give javac's answer.** They are `true` exactly when javac compiles `Target x = source;`, with or without an unchecked warning, and a test holds them to javac's verdict on 6,084 type pairs. Two kinds of answer change:
  - A type variable used as a type argument is one fixed, unknown type, as it already was on its own. `List<Integer>` is no longer assignable to `List<N>`, nor `List<N>` to `List<Integer>`; before, a variable inside a type argument matched anything. A bare variable is unchanged: `Integer` to `N` was already rejected, and `N` to `Number` accepted.
  - A generic array such as `List<String>[]` is assignable to `Cloneable` and `Serializable`, as every array is.

### Documentation

- A logo: the glint mark and wordmark, on the docs site, as its favicon, and in the README.
- A tagline that says what Specular does: "Java generics, resolved."

## [0.5.0] - 2026-12-16

### Fixed

- **Resolving a member against a context that names the declaring class's own variables gave the wrong type or threw.** With `class Pair<A, B> { A first; Pair<B, A> swapped; }`, resolving `first` against `swapped`'s type threw `IllegalStateException` ("bound through a cycle") instead of answering `B`; with `Node<T, U>` and a field `Node<U, String> next`, `T` resolved to `String` instead of `U`. Bindings are now worked out one level of the hierarchy at a time and applied once, all together, so a context's arguments are never re-substituted. This affects `parameterType`, `returnType`, `fieldType`, `typeArgument` and `supertype`.
- **`supertype` dropped a generic outer class reached through a non-generic inner class.** For `Outer<String>.Mid.Inner<Integer>`, the result's owner was the raw `Outer.Mid`; it now matches what the JDK reports. The same holds when the target itself is not generic: `Outer<String>.Inner2` projected onto `Outer.Inner` gives `Outer<String>.Inner`, not a raw `Outer.Inner`.
- **`supertype` skipped the subtype check for a non-generic target.** A `String` reference projected onto `Integer` returned `Integer`; it now throws `IllegalArgumentException`, as it already did for a generic target. Arrays reach `Object`, `Cloneable`, `Serializable` and, covariantly, arrays of their component's supertypes.
- **A raw supertype leaked its own variables.** For `class RawSub extends ArrayList`, resolving `List.get`'s return type against `RawSub` gave `ArrayList`'s `E`. A raw supertype now binds nothing and its supertypes are raw too (JLS §4.8), so the answer is `List`'s own unbound `E`. Capturing through a raw subclass — `new Mid() {}` for `Mid<X> extends TypeRef<List<X>>` — is rejected instead of capturing `List<X>`.
- **`where` could build an array of a wildcard.** Filling `E[]` with `? extends Number` now gives `Number[]`, an array of the wildcard's upper bound.

### Changed

- **Java 21 is the baseline** (was 25). Nothing in the library needed more; CI now builds and tests on 21 and 25.
- `TypeRef.supertype` and `TypeRef.typeArgument(Class, int)` take `Class<?>` instead of `Class<? super T>`, so they work on the `TypeRef<?>` that `fieldType`, `parameterType` and `returnType` return — previously that did not compile. A class the reference does not extend still gives `IllegalArgumentException` and `Optional.empty()` respectively. Source and binary compatible.
- `TypeRef.parameterized` and `TypeRef.where` reject a type argument outside its parameter's bound with `IllegalArgumentException`, accepting exactly the parameterized types javac accepts: `EnumSet<String>` and the raw `EnumSet<Enum>` fail, `EnumSet<TimeUnit>` passes, and wildcard arguments are checked as javac checks them. A test holds the check to javac's own verdict on 8,207 declarations, and an opt-in generator regenerates those verdicts from javac. Mutation testing (PIT, in the opt-in `pitest` profile) kills every mutant of the library. An argument naming a type variable is accepted, as it may yet be bound to something that fits.
- The module descriptor no longer names `org.junit.platform.commons`. Surefire runs the tests on the class path, where the qualified `opens` had no effect; it only leaked a test concern into the published descriptor and raised a compiler warning.
- `TypeRef.arrayOf` rejects a wildcard component with `IllegalArgumentException`; an array of `?` is not a Java type.
- `TypeRef.where` no longer throws `IllegalStateException` when the argument names the variable being substituted: the substitution is applied once, so `T` replaced by `List<T>` gives `List<T>`.
- `TypeRef.supertype` and `TypeRef.typeArgument` answer with a type variable when that is what the reference binds. A template `ArrayList<E>` projected onto `List` gives `List<E>` (previously a raw `List`), and `typeArgument(List.class, 0)` gives `E` (previously empty). A raw reference still projects raw and answers empty.
- `TypeRef.coerced()` returns a new reference to the same type rather than this one cast; it is equal to this one.

### Added

- `TypeRef.isArray()`, `isPrimitive()`, `isParameterized()`, `isWildcard()`, `isTypeVariable()` and `isRaw()` — what kind of type a reference holds, without `type() instanceof`. `isRaw()` follows JLS §4.8, so `List[]` is raw.
- `TypeRef.wrap()` and `unwrap()` — primitive ↔ wrapper (`int` ↔ `Integer`, `void` ↔ `Void`); any other reference comes back unchanged.
- `TypeRef.ownerType()` — `Outer<String>` for `Outer<String>.Inner`, or the declaring class of a nested class.
- `TypeRef.upperBounds()` and `lowerBounds()` — the bounds of a wildcard or type variable, with an absent upper bound reported as `Object`.
- `TypeRef.erasure()` — the JLS §4.6 erasure of the captured type, as `Class<?>`. Unlike `rawClass()` it never throws: a type variable erases to its first bound (`<T>` gives `Object`, `<N extends Number>` gives `Number`), a wildcard to its first upper bound, and a generic array to an array of its component's erasure (`T[]` gives `Object[]`, `List<String>[]` gives `List[]`). Use it for types holding variables no context can resolve, such as a generic method's parameter.

## [0.4.0] - 2026-09-20

### Breaking changes

- `TypeRef.parameterType(Parameter, Class<?>)` and `TypeRef.returnType(Method, Class<?>)` now throw `IllegalArgumentException` when the context class is not a subtype of the declaring class. Previously this silently returned the unresolved type, masking caller bugs.
- `TypeRef.getType()` renamed to `TypeRef.type()` for consistency with the other accessors.
- `TypeRef.getRawType()` replaced by `TypeRef.rawClass()`, which returns `Class<T>` rather than `Class<?>`. Callers who know the captured type no longer need an unchecked cast of their own; the single unchecked cast now lives in one documented, isolated method in the library. `rawClass()` also throws `IllegalArgumentException` where `getRawType()` returned `null` — for a type with no single erased class, such as an unresolved type variable.
- `TypeRef.rawClass()`'s javadoc no longer claims the unchecked cast is "sound by construction" unconditionally. It is sound for every reference whose `T` the compiler established, and explicitly not for one from `parameterized`, whose `T` is asserted by the caller. `parameterized` also regains the warning, carried over from the original in jwcarman/codec, about `T` naming a subtype of `raw`.
- The `protected TypeRef()` constructor now throws `IllegalArgumentException` when the captured type argument is a type variable. `new TypeRef<T>() {}` inside a generic method or class captured `T` itself, producing a reference whose raw class was `null` and whose assignability answers were meaningless. Resolution factories such as `parameterType(Parameter)` still return unresolved type variables by design; only capture through the constructor is rejected.

### Added

- Interoperability tests and a guide covering Gson, Jackson and Guava. No adapter modules: the hand-off between Specular and every one of those libraries is `java.lang.reflect.Type`, so a conversion is already a single call. What needed proving is that the types Specular *fabricates* — parameterized types, generic arrays and wildcards it builds rather than reflects — are interpreted correctly by each of them, since a library that quietly misses a type argument deserializes into the wrong shape instead of failing. Verified against Gson 2.14.0, Jackson 3.2.2 and Guava 33.6.0-jre, which are test-scope dependencies; the only runtime dependency is still Commons Lang.
- Documented one asymmetry the tests found: Jackson's `JavaType` implements `Type`, so `TypeRef.of` accepts one and returns a reference that cannot answer anything about it. Converting *to* Jackson is fine; coming back is not. Gson and Guava round-trip to an equal reference.

- `TypeRef.parameterType(Parameter, TypeRef)`, `returnType(Method, TypeRef)` and `fieldType(Field, TypeRef)` — resolve against a *parameterized* context. A `Class` context carries only what a class literal carries, so for `class Sub<X> extends Base<X>` the literal `Sub.class` has already discarded `X` and the member's variable stays unresolved. A reference keeps the argument: `returnType(get, new TypeRef<Sub<String>>() {})` resolves to `String`. This is the resolution `typeArgument` and `supertype` have always done for a parameterized receiver, now available to the member factories. Note that a bare `null` context is now ambiguous between the two overloads and needs a cast.
- `TypeRef.coerced()` — asserts a type reflection cannot know. `TypeRef<String> name = TypeRef.fieldType(field).coerced();` The library cannot prove what a field holds, but the caller often can; this makes that claim explicit and greppable instead of an unchecked cast at the call site. Where the compiler *can* establish the type, `where` proves it instead.
- `TypeRef.isAssignableTo(Type|Class|TypeRef)` — the mirror of `isAssignableFrom`, for when the value's type is what you hold and the target is what you are checking against.
- `TypeRef.fieldType(Field)` and `fieldType(Field, Class<?> context)` — the third reflection source alongside parameters and return types, with the same context-resolution behaviour.
- `TypeRef.arrayOf(TypeRef<E>)` — builds `E[]`. A `GenericArrayType` could not otherwise be constructed without JDK internals. An array of a non-generic type comes back as the array `Class`, matching how the JDK models it, so a built array type equals a captured one.
- `TypeRef.componentType()` — the component of an array, covering both the `Class` form (`String[]`) and the `GenericArrayType` form (`List<String>[]`).
- `TypeRef.typeArguments()` — this type's own arguments in order, empty when it is not parameterized.
- `TypeRef.typeArgument(TypeVariable<?>)` — resolve a variable by name rather than by position; the index-based overload now delegates to it.

- `TypeRef.where(TypeParameter, TypeRef)` and the new `TypeParameter<T>` class — substitute a type variable in a template capture to build a fully parameterized reference whose static type the compiler *proves* rather than the caller asserting. This is the only construction path with no unchecked cast and no unprovable claim:

  ```java
  static <E> TypeRef<Envelope<E>> envelopeOf(TypeRef<E> element) {
      return new TypeRef<Envelope<E>>() {}.where(new TypeParameter<>() {}, element).resolved();
  }
  ```
- `TypeRef.resolved()` — the terminal call of a `where` chain, throwing `IllegalStateException` if any type variable is still unresolved. Substituting some of a template's variables and forgetting the rest produced a reference whose declared type claimed to be concrete while its captured type was not; that is now an error where it is made rather than a puzzle where it is used.
- `TypeRef.unresolvedVariables()` — the type variables a reference still carries, so callers can check before relying on `rawClass()`.
- `module-info.java` declaring the `org.jwcarman.specular` module. It carries a qualified `opens ... to org.junit.platform.commons` so the tests, which are patched into the module, can be instantiated reflectively on the module path. Nothing else can reflect into the package, and no runtime dependency on JUnit is created. Specular set no `Automatic-Module-Name`, so on the module path it was named after the jar file. `requires org.apache.commons.lang3` is non-transitive: commons-lang3 types never appear in the public API.

### Fixed

- **A type nested more than 32 levels deep was silently returned half-substituted.** The substitution walker's recursion guard counted structural descent — every type argument, array component and wildcard bound — when the only thing that can actually loop is a chain of variable bindings. A legal, deeply-nested type hit the limit and came back with its variables still in it, and `where` would "succeed" with only a later `resolved()` noticing. The guard is now a set of the variables currently being expanded, so no legitimate depth can trip it, and a genuine cycle throws `IllegalStateException` rather than producing a wrong type.
- Substituting a wildcard's bound with another wildcard kept only the first bound of an intersection, and left illegal types such as `? extends ? super Integer` behind. A nested wildcard now contributes all of its bounds from the matching side, which widens those cases to plain `?` rather than inventing a bound that was never there.
- `supertype(Class)` dropped a generic outer class's arguments when projecting onto an inner class: `Outer<String>.Inner<Integer>` came back as `Outer.Inner<Integer>`, unequal to the captured form and useless as a cache key. Enclosing classes resolve at every level, so `Outer<String>.Mid<Integer>.Deep<Long>` keeps all three. Only `parameterized` has that limitation now.
- `where`'s rejection message named a type variable without saying what declared it, so two variables that share a name produced "`List<? extends T>` has no type variable T to substitute (it has T)". Variables are now described with their declaration.

- **Substitution is now done by the library rather than by `TypeUtils.unrollVariables`,** which is not a substitution function. It does not descend into a `GenericArrayType`, it discards the bounds of a wildcard whose variable it cannot resolve, it does not rewrite an owner type, and it does not follow a binding that leads to another binding. Each of those left a type variable sitting in a type that claimed to be resolved. A second audit found all of them; one walker fixes them together:
    - Capturing through two levels of subclass with rebinding (`class Mid2<X> extends Mid<X, List<X>>`) captured `List<X>` with `X` dangling. The first fix for indirect capture only handled one level.
    - `fieldType`/`parameterType`/`returnType` never substituted into an array: `List<T>[]` came back with `T` intact.
    - A wildcard bounded by an unresolvable variable silently lost its bound — `List<? extends T>` became `List<?>`, and the variable vanished from `unresolvedVariables()` so `resolved()` passed on a type that was not resolved. The context and no-context overloads disagreed about the same field.
    - `typeArgument` and `supertype` did not follow a rebinding (`class B<U> extends A<List<U>>`, `class C extends B<String>` gave `List<U>`), so they disagreed with the member factories on the same hierarchy.
    - `where` silently did nothing when the template was an array or the substitution was nested in one.
- Two references naming the same wildcard could hash differently when one had an absent upper-bound array rather than an explicit `Object`. Equality read it as `? extends Object`; hashing did not. Hashing now normalises the same way.
- `where` rejects a primitive argument, as the combinators already did, instead of fabricating `List<int>`.
- An array context (`Sub<String>[]`) was accepted as if it were its component type, because `getTypeArguments` strips the array. It is now rejected.
- `arrayOf(TypeRef.of(void.class))` threw `UnsupportedOperationException` from deep inside the JDK; it now reports what is wrong.

- `isAssignableFrom` now rejects null consistently across all three overloads. The `Type` and `Class` overloads answered `true` for null (Commons Lang reads a null type as the null type, assignable to any reference type) while the `TypeRef` overload threw `NullPointerException`. All three now throw.

- **Capture through an indirect subclass read the wrong type argument.** The constructor took the immediate superclass's first type argument, which is only `TypeRef`'s `T` when the anonymous subclass extends `TypeRef` directly. `class Mid<A, B> extends TypeRef<B>` captured `A`. Resolution now walks the hierarchy, which also makes `new Concrete() {}` work where `Concrete extends TypeRef<String>` previously threw.
- **`typeArgument` and `supertype` threw `NullPointerException`** when the captured type was not a subtype of the class asked about — reachable with no warning through `parameterized`, and through any raw reference. `typeArgument` now returns `Optional.empty()` and `supertype` throws `IllegalArgumentException` naming the mismatch.
- **`supertype` could build a parameterized type holding a `null` argument** for a raw self-reference such as `of(List.class).supertype(List.class)`, which then threw from `toString()` while `hashCode()` and `rawClass()` silently succeeded. It now returns the raw supertype when an argument cannot be resolved. `typeArgument` likewise returns `Optional.empty()` rather than a reference to a dangling type variable.
- **`parameterType`/`returnType` threw `NullPointerException` with the message "type must not be null"** when a top-level type variable could not be resolved against the context. The declared type now comes back unchanged.
- **Equal references could hash differently, defeating the advertised cache-key contract.** A reference from `parameterType`/`returnType` holds a Commons Lang `ParameterizedType`, which is `equals` to the JDK's but hashes differently — so it could not find a captured key in a `HashMap`. Hashing is now structural and independent of the `Type` implementation, and equality is delegated to an implementation-agnostic comparison. (The earlier fix covered only `supertype`.)


- `TypeRef.listOf`, `setOf`, `optionalOf` and `mapOf` — build a reference to a parameterized JDK collection type from the references to its arguments, keeping the compiler in the loop when the argument type is only known at run time.
- `TypeRef.parameterized(Class<? super T>, TypeRef<?>...)` — the same for any other generic class. Arity and primitive arguments are checked at construction; the raw class literal acts as a compile-time witness for `T`.


- `TypeRef.supertype(Class)` results are now usable as hash-based cache keys. The projected reference was `equals` to the same type captured by an anonymous subclass but hashed differently, so the two could not find each other in a `HashMap`. Parameterized types built by this library now follow the JDK's own equality, hashing and type-name conventions.

### Documentation

- `of(Class)` no longer describes itself as being for "a non-generic class" — it accepts a generic class and captures it raw, with the consequences that follow for `typeArgument` and `supertype`.
- `type()` documents the full set of shapes it can return, including `GenericArrayType`, `WildcardType` and an unresolved `TypeVariable`.
- The capturing constructor warns about `var ref = new TypeRef<>() {}`, which has nothing to infer from and silently captures `Object`.
- The class documentation records two limits: a type built by `parameterized` for an inner class of a *generic* outer class cannot carry the outer's type arguments, so it is not equal to the same type captured by an anonymous subclass; and type-walking operations recurse without a depth limit, which a pathologically nested type could exhaust. Types come from class files or in-process code, so the latter is not reachable from untrusted input.

## [0.3.0] - 2026-04-14

### Breaking changes

- `Types` class removed. All functionality consolidated onto `TypeRef`:
  - `Types.resolveParameterType(Parameter, Class<?>)` → `TypeRef.parameterType(Parameter, Class<?>)` (returns `TypeRef<?>`, carrying full generic form rather than erasing to raw class).
  - `Types.typeParamFromClass(Class, Class, int)` → instance method `TypeRef.of(cls).typeArgument(definingClass, index)` returning `Optional<TypeRef<?>>`.
  - `Types.typeParamFromType(Type, Class, int)` → instance method `TypeRef.of(type).typeArgument(definingClass, index)`.

### Added

- `TypeRef.parameterType(Parameter)` and `parameterType(Parameter, Class<?> context)` — resolves a parameter's type, substituting type variables against the context's class hierarchy.
- `TypeRef.returnType(Method)` and `returnType(Method, Class<?> context)` — same for method return types.
- `TypeRef.supertype(Class<? super T>)` — returns the fully-parameterized form of a supertype in this reference's hierarchy (transitively walks the chain).
- `TypeRef.typeArgument(Class<? super T>, int)` instance method with compile-time bound ensuring the defining class is actually a supertype of the captured type.

## [0.2.0] - 2026-04-14

### Added

- `TypeRef.of(Type)` factory for wrapping arbitrary reflected types.
- `TypeRef.getRawType()` returning the erased raw `Class` of the captured type.
- `TypeRef.isAssignableFrom(Type)` / `isAssignableFrom(Class<?>)` / `isAssignableFrom(TypeRef<?>)` — generic-aware assignability checks honoring Java's invariance and wildcard bounds.

### Changed

- Test suite reorganized with `@Nested` groupings and `@DisplayNameGeneration(ReplaceUnderscores.class)` for readable output.

## [0.1.0] - 2026-04-14

### Added

- Initial scaffold.
- `TypeRef<T>`: super-type token for capturing generic types at compile time via an anonymous subclass. Includes a static `of(Class<T>)` factory for non-generic types.
- `Types`: reflection helpers for resolving generic type parameters (`typeParamFromClass`, `typeParamFromType`) and method parameter types in a class hierarchy (`resolveParameterType`).

### Requirements

- Java 25+
- Apache Commons Lang 3 (runtime)

[Unreleased]: https://github.com/jwcarman/specular/compare/0.6.0...HEAD
[0.6.0]: https://github.com/jwcarman/specular/releases/tag/0.6.0
[0.5.0]: https://github.com/jwcarman/specular/releases/tag/0.5.0
[0.4.0]: https://github.com/jwcarman/specular/releases/tag/0.4.0
[0.3.0]: https://github.com/jwcarman/specular/releases/tag/0.3.0
[0.2.0]: https://github.com/jwcarman/specular/releases/tag/0.2.0
[0.1.0]: https://github.com/jwcarman/specular/releases/tag/0.1.0
