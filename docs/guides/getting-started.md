# Getting Started

## Install

```xml
<dependency>
    <groupId>org.jwcarman</groupId>
    <artifactId>specular</artifactId>
    <version>0.6.0</version>
</dependency>
```

Or with Gradle:

```kotlin
dependencies {
    implementation("org.jwcarman:specular:0.6.0")
}
```

Java 21 or newer, and nothing else: Specular has no runtime dependencies.
Both public types are in one package:

```java
import org.jwcarman.specular.TypeParameter; // only for where(...) in a generic method
import org.jwcarman.specular.TypeRef;
```

On the module path, Specular is `org.jwcarman.specular`:

```java
module my.app {
    requires org.jwcarman.specular;
}
```

## The problem it solves

Erasure means `Class` cannot describe a generic type. These two are the same
class at runtime:

```java
List<String> names = ...;
List<Order> orders = ...;

names.getClass() == orders.getClass();   // true — both java.util.ArrayList
```

So a method that takes `Class<T>` cannot be told the difference. A method that
takes a `TypeRef<T>` can:

```java
TypeRef<List<String>> names = new TypeRef<>() {};
TypeRef<List<Order>> orders = new TypeRef<>() {};

names.equals(orders);   // false
```

## Capture a type

Create an anonymous subclass. The type argument you write is recorded in the
class file, which is what survives erasure:

```java
import java.util.Map;
import org.jwcarman.specular.TypeRef;

TypeRef<Map<String, Integer>> ref = new TypeRef<>() {};

ref.type();          // ParameterizedType: Map<String, Integer>
ref.rawClass();      // Map.class
ref.typeArguments(); // [TypeRef<String>, TypeRef<Integer>]
```

The trailing `{}` matters — it is what creates the subclass. Without it the code
will not compile, because `TypeRef` is abstract.

!!! warning "`var` and the diamond"
    `var ref = new TypeRef<>() {}` has nothing to infer from and silently
    captures `Object`. Give the variable an explicit type, or write the argument
    out: `new TypeRef<List<String>>() {}`.

For a type you already hold as a `Class`, skip the subclass:

```java
TypeRef<String> ref = TypeRef.of(String.class);
```

## Ask what it is

```java
TypeRef<List<String>> ref = new TypeRef<>() {};

ref.type();            // the java.lang.reflect.Type
ref.rawClass();        // List.class, typed as Class<List<String>>
ref.typeArguments();   // [TypeRef<String>]
ref.componentType();   // Optional.empty() — not an array
ref.isParameterized(); // true
```

Each kind of type has a check — `isParameterized`, `isArray`, `isPrimitive`,
`isWildcard`, `isTypeVariable`, `isRaw` — and the questions that go with it:
`componentType()` for an array, `upperBounds()` and `lowerBounds()` for a
wildcard or variable, `ownerType()` for an inner class, `wrap()` and `unwrap()`
for primitives. [Recipes](recipes.md#look-before-you-leap) has the full table.

`rawClass()` returns `Class<T>` rather than `Class<?>`, so `Class.cast` gives you
a `List<String>` without a cast of your own. It checks the raw class only. The
elements are not checked, because erasure leaves nothing on the list to check:

```java
// Throws ClassCastException if something is not a List.
// Does NOT fail for a List<Integer>: the elements are never checked.
List<String> value = ref.rawClass().cast(something);
```

## Ask what fits

```java
TypeRef<List<Object>> target = new TypeRef<>() {};

target.isAssignableFrom(new TypeRef<List<String>>() {});   // false — invariance
target.isAssignableFrom(new TypeRef<List<Object>>() {});   // true
```

Both directions are available: `isAssignableFrom` when you hold the target, and
`isAssignableTo` when you hold the value's type. See
[Assignability](assignability.md).

## Resolve a type variable

This is the part a plain super-type token cannot do. Given a handler interface
and an implementation that binds its parameter:

```java
interface Handler<T> {
    void handle(T value);
}

class StringHandler implements Handler<String> {
    public void handle(String value) { ... }
}
```

ask what it handles:

```java
TypeRef.of(StringHandler.class).typeArgument(Handler.class, 0);
// Optional[TypeRef<String>]
```

or resolve a method's parameter in the context of a concrete subtype:

```java
Parameter parameter = Handler.class.getMethod("handle", Object.class).getParameters()[0];

TypeRef.parameterType(parameter, StringHandler.class).type();
// String.class — not the raw type variable T
```

See [Resolving Type Variables](resolving.md) for the whole story, including what
happens when a variable cannot be resolved.

## What it does not do

Specular reads the types written in class files. It does not look inside objects
or calls, so these need something else.

### Check what a collection contains

A `List` object does not know its element type, so no check against
`TypeRef<List<String>>` can tell a list of strings from a list of integers. Check
the elements yourself:

```java
static <E> boolean containsOnly(Collection<?> values, TypeRef<E> element) {
    Class<?> type = element.wrap().erasure();
    return values.stream().allMatch(type::isInstance);
}
```

### Find the type argument of a lambda

A lambda's class does not record its type arguments, so `typeArgument` returns
`Optional.empty()` for one. See
[Lambdas and method references](resolving.md#lambdas-and-method-references).

### Infer a generic method's type arguments from a call

Given `<T> void send(T value)`, Specular cannot say what `T` was in a particular
call. Take a `TypeRef<T>` as a parameter, and let the caller name the type:

```java
<T> void send(T value, TypeRef<T> type) { ... }

send(List.of("a"), new TypeRef<List<String>>() {});
```

### Read annotations on type arguments

A `TypeRef` holds a `Type`, which has no annotations. The `@NotNull` in
`List<@NotNull String>` is not available from it, and the reference equals
`TypeRef<List<String>>`. Read such annotations with the JDK:

```java
AnnotatedType type = field.getAnnotatedType();   // List<@NotNull String>
AnnotatedType element =
    ((AnnotatedParameterizedType) type).getAnnotatedActualTypeArguments()[0];
element.isAnnotationPresent(NotNull.class);      // true
```

### Create instances

There is no `newInstance`. Use the raw class when it is a concrete class with a
no-argument constructor. An interface such as `List` has none, so choose the
implementation yourself:

```java
TypeRef<ArrayList<String>> ref = new TypeRef<>() {};
ArrayList<String> list = ref.rawClass().getDeclaredConstructor().newInstance();
```

## Where to go next

- [Naming a Type](naming-a-type.md) — every way to get a reference, including
  building one when the type is only known at run time.
- [Resolving Type Variables](resolving.md) — parameters, return types, fields
  and hierarchies.
- [Recipes](recipes.md) — resolving a handler's types, unwrapping element
  types, primitives, and a generic method's own variables.
- [Using References as Keys](cache-keys.md) — the registry pattern, and the
  equality contract that makes it work.
- [Choosing a Library](alternatives.md) — honest comparison with Guava, Spring,
  Jackson and CDI.
