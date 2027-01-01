# Recipes

The jobs Specular is most often hired for, end to end. Each one is the kind of
code a framework writes once, near the bottom of a dispatch or binding layer.

## Resolve a handler's types against its implementation

A method declared in a generic base class names its type variable. Resolve it
against the class you actually hold, and you get the type it was bound to:

```java
import java.lang.reflect.Method;
import java.util.List;
import org.jwcarman.specular.TypeRef;

abstract class BaseHandler<T> implements Handler<T> {
    public void handle(T payload) { ... }
    public List<T> recent() { ... }
}
class OrderHandler extends BaseHandler<Order> { }

Method handle = BaseHandler.class.getMethod("handle", Object.class);

TypeRef.parameterType(handle.getParameters()[0], OrderHandler.class);
// TypeRef<Order>

TypeRef.returnType(BaseHandler.class.getMethod("recent"), OrderHandler.class);
// TypeRef<List<Order>>
```

Use the runtime class — `handler.getClass()` — as the context, and every
parameter of every inherited method resolves the same way. When the context is
itself generic, pass a `TypeRef` instead of a class; see
[a parameterized context](resolving.md#a-parameterized-context).

## Unwrap a container's element type

Binding code usually wants the type *inside* a container. Ask the container's
interface for its argument, rather than inspecting the parameter's own class:

```java
public void sort(List<Order> orders, Optional<String> filter,
                 Map<String, Integer> counts, Order[] batch) { ... }

orders.typeArgument(Iterable.class, 0);   // Optional[TypeRef<Order>]
filter.typeArgument(Optional.class, 0);   // Optional[TypeRef<String>]
counts.typeArgument(Map.class, 1);        // Optional[TypeRef<Integer>] — the value
batch.componentType();                    // Optional[TypeRef<Order>]
```

`typeArgument(Iterable.class, 0)` works for `List`, `Set`, `Queue` and any
collection of your own, because it walks the hierarchy to `Iterable` rather
than reading the declared class's arguments. Arrays are not `Iterable`; check
`isArray()` first and use `componentType()` for them.

All of these take any class, so they work directly on the `TypeRef<?>` that
`parameterType`, `returnType` and `fieldType` return. A parameter that is not a
`Map` simply answers `Optional.empty()` to `typeArgument(Map.class, 1)`.

## Cast a value to a primitive parameter

`int.class.cast(25)` throws: `Class.cast` cannot cast to a primitive. Wrap
first:

```java
public void page(int limit) { ... }

TypeRef<?> limit = TypeRef.parameterType(parameter);   // int

limit.isPrimitive();                    // true
limit.wrap();                           // TypeRef<Integer>
Object value = limit.wrap().rawClass().cast(raw);   // fine
```

`wrap()` leaves every non-primitive reference as it is, so it is safe to call
unconditionally. `unwrap()` goes the other way, and both map `void` and `Void`.

## Bind a generic method's own type variables

No class context can bind a method's own `<T>` — it is chosen fresh at every
call. Its parameter types keep the variable, and `rawClass()` refuses to guess:

```java
public <T extends Comparable<T>> void max(List<T> items, T fallback) { ... }

TypeRef<?> items    = TypeRef.parameterType(itemsParameter);      // List<T>
TypeRef<?> fallback = TypeRef.parameterType(fallbackParameter);   // T

fallback.rawClass();   // throws IllegalArgumentException
```

`erasure()` gives the answer the compiler itself uses — the erasure of the
first bound — and never throws:

```java
fallback.erasure();                // Comparable.class
items.erasure();                   // List.class

TypeRef<?> element = items.typeArgument(List.class, 0).orElseThrow();   // T
element.isTypeVariable();          // true
element.upperBounds();             // [TypeRef<Comparable<T>>]
element.erasure();                 // Comparable.class
```

Reach for `erasure()` whenever a type might hold a variable and you need a
`Class` regardless: choosing a converter, reporting a signature, or checking
`Class.isInstance`. Keep `rawClass()` for references whose `T` the compiler
established, where its `Class<T>` result saves you a cast.

## Look before you leap

When a type could be any shape — a parameter type, a type argument, the result
of resolving against a context — check which shape it is before asking
shape-specific questions:

| Check | True for | Then |
|---|---|---|
| `isPrimitive()` | `int`, `void` | `wrap()` before casting |
| `isArray()` | `String[]`, `List<String>[]` | `componentType()` |
| `isParameterized()` | `List<String>`, `Outer<String>.Inner` | `typeArguments()`, `typeArgument(...)` |
| `isRaw()` | `List` captured by `of(List.class)` | nothing to resolve; arguments are unknown |
| `isWildcard()` | `?`, `? extends Number` | `upperBounds()`, `lowerBounds()` |
| `isTypeVariable()` | an unresolved `T` | `upperBounds()`, `erasure()` |

`unresolvedVariables()` answers the broader question — is there a variable
anywhere inside, not just at the top — and `ownerType()` reaches the enclosing
type of an inner class, `Outer<String>` for `Outer<String>.Inner`.

## Dispatch on the type a handler handles

Put it together: resolve what each handler handles once, key a map by it, and
look up by the type you are holding. See
[the worked example](resolving.md#a-worked-example) for building the map and
[Using References as Keys](cache-keys.md) for the exact-match and
assignability lookups.
