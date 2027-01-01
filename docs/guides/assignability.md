# Assignability

`Class.isAssignableFrom` answers the question after erasure, which means it
cannot tell `List<String>` from `List<Order>`. Specular answers it with the type
arguments intact.

## Both directions

```java
import org.jwcarman.specular.TypeRef;

TypeRef<CharSequence> target = TypeRef.of(CharSequence.class);
TypeRef<String> source = TypeRef.of(String.class);

target.isAssignableFrom(source);   // true — a String fits a CharSequence slot
source.isAssignableTo(target);     // true — the same question, asked the other way
```

Use whichever reads better where you are: `isAssignableFrom` when you hold the
target and are vetting candidates, `isAssignableTo` when you hold a value's type
and are looking for somewhere to put it.

Each has three overloads, taking a `Type`, a `Class` or another `TypeRef`.

## Generics are invariant

This is the whole reason to reach for it:

```java
TypeRef<List<Object>> objects = new TypeRef<>() {};
TypeRef<List<String>> strings = new TypeRef<>() {};

objects.isAssignableFrom(strings);   // false
```

A `List<String>` is **not** a `List<Object>`, because you could put an `Integer`
into the latter. Erasure-based checks get this wrong; this one does not.

Wildcards behave as Java says they should:

```java
TypeRef<List<? extends Number>> numbers = new TypeRef<>() {};

numbers.isAssignableFrom(new TypeRef<List<Integer>>() {});   // true
numbers.isAssignableFrom(new TypeRef<List<String>>() {});    // false
```

## Raw types and primitives

A raw type is assignable to a parameterized one — an unchecked conversion, which
is what Java itself permits:

```java
new TypeRef<List<String>>() {}.isAssignableFrom(List.class);   // true
```

Primitive widening and boxing follow the language rules:

```java
TypeRef.of(long.class).isAssignableFrom(int.class);   // true
```

## Null is rejected

All six methods throw `NullPointerException` for a null argument.

This is worth spelling out because a null `Type` could be read as *the null
type*, which is assignable to every reference type — so the tempting answer is
`true`. For a caller who simply had nothing to pass, a
confident "yes" is the worst possible response, so Specular refuses instead.

## The compiler's answer

`target.isAssignableFrom(source)` is `true` exactly when javac compiles
`Target x = source;` — with or without an unchecked warning. That is assignment
conversion as the Java Language Specification defines it (§5.2): identity,
primitive widening, boxing and unboxing, subtyping with wildcards and capture,
and the unchecked conversion from a raw type.

That is checked, not claimed. A test compiles every pair from a pool of 78
types — primitives, wildcards, arrays, nested generics, owner types, type
variables — with javac and requires Specular to give the same verdict on all
6,084 of them.

## Type variables

A type variable is read the way the compiler reads it inside its declaration:
as one fixed but unknown type. It is assignable to its bounds, and only itself
is assignable to it.

```java
class Box<N extends Number> {
  N value;
}

TypeRef<?> n = TypeRef.fieldType(Box.class.getDeclaredField("value"));

TypeRef.of(Number.class).isAssignableFrom(n);   // true  — every N is a Number
n.isAssignableFrom(Integer.class);              // false — N may not be Integer
```

So `List<Integer>` is not assignable to `List<N>`. To ask about a particular
`Box`, resolve the member against it first — `TypeRef.fieldType(field, new
TypeRef<Box<Integer>>() {})` — and `unresolvedVariables()` says whether any
variable is left.
