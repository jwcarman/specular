# Resolving Type Variables

Capturing a type is the easy half. The useful half is answering questions about
types you did not write down — the parameter of a method on an interface, the
argument a subclass bound, the field of a generic base class.

## What a subclass bound

Given:

```java
import org.jwcarman.specular.TypeRef;

interface Handler<T> {
    void handle(T value);
}

class StringHandler implements Handler<String> { ... }
```

ask for the argument at a position:

```java
TypeRef.of(StringHandler.class).typeArgument(Handler.class, 0);
// Optional[TypeRef<String>]
```

or name the variable instead of its position, which survives the declaring class
gaining another parameter later:

```java
TypeRef.of(StringHandler.class)
       .typeArgument(Handler.class.getTypeParameters()[0]);
// Optional[TypeRef<String>]
```

Both take any class, so they work on the `TypeRef<?>` that `fieldType`,
`parameterType` and `returnType` return. Asking about a class the reference
does not extend gives `Optional.empty()` from `typeArgument` and an
`IllegalArgumentException` from `supertype`.

## The whole supertype, not just one argument

`typeArgument` gives you one argument. `supertype` gives you the supertype in
its fully parameterized form, walking the hierarchy transitively:

```java
class StringHandler extends AbstractHandler<String> implements Handler<String> { }

TypeRef.of(StringHandler.class).supertype(Handler.class);
// TypeRef<Handler<String>>
```

If the reference is not a subtype of the class you name, this throws
`IllegalArgumentException` — unlike `typeArgument`, because a projection has no
sensible empty answer.

If the arguments cannot be resolved — a raw reference, say — the raw supertype
comes back rather than something half-built:

```java
TypeRef.of(List.class).supertype(List.class).type();   // List.class
```

## Members

Three factories, one shape. Each reads the member's generic type, and each has
an overload that resolves variables against a context class:

```java
TypeRef.parameterType(parameter);
TypeRef.parameterType(parameter, StringHandler.class);

TypeRef.returnType(method);
TypeRef.returnType(method, StringHandler.class);

TypeRef.fieldType(field);
TypeRef.fieldType(field, StringHandler.class);
```

Without a context, the member's own declaring class is used, so a variable it
declares comes back unresolved:

```java
Parameter parameter = Handler.class.getMethod("handle", Object.class).getParameters()[0];

TypeRef.parameterType(parameter).type();   // T — the type variable itself
```

With a context that binds it, you get the concrete answer:

```java
TypeRef.parameterType(parameter, StringHandler.class).type();   // String.class
```

Passing a context that is not a subtype of the declaring class is a mistake, and
throws `IllegalArgumentException` rather than silently handing back the
unresolved type.

## A parameterized context

A `Class` context can only carry what a class literal carries. When the context
class is *itself* generic, the literal has already discarded its arguments:

```java
class Base<T> { public T get() { ... } }
class Sub<X> extends Base<X> { }

TypeRef.returnType(get, Sub.class).type();   // X — Sub.class never held an argument for it
```

Pass a reference instead and the variable resolves all the way:

```java
TypeRef.returnType(get, new TypeRef<Sub<String>>() {}).type();   // String.class
```

All three factories take a `TypeRef` context, and it nests:

```java
TypeRef.fieldType(items, new TypeRef<Sub<Map<String, Integer>>>() {});
// TypeRef<List<Map<String, Integer>>>
```

It is the same resolution `typeArgument` and `supertype` do on a parameterized
reference.

!!! note "Passing null"
    Because the context is overloaded on `Class` and `TypeRef`, a bare `null`
    is ambiguous and will not compile. Cast it — `(Class<?>) null` — if you are
    writing a test that checks the rejection.

## What substitution reaches

Resolution rewrites the whole type, not just its outermost arguments. Arrays,
wildcard bounds, nested arguments and the owner of an inner class are all
substituted:

```java
class Holder<T> {
    List<T>[] arrayOfLists;
    List<? extends T> bounded;
    List<List<T>> nested;
}
class StringHolder extends Holder<String> { }

TypeRef.fieldType(arrayOfLists, StringHolder.class);  // TypeRef<List<String>[]>
TypeRef.fieldType(bounded,      StringHolder.class);  // TypeRef<List<? extends String>>
TypeRef.fieldType(nested,       StringHolder.class);  // TypeRef<List<List<String>>>
```

It also follows a binding that leads to another binding, so a hierarchy that
rebinds on its way up resolves all the way down:

```java
class Outer<T> { }
class Middle<U> extends Outer<List<U>> { }
class Bottom extends Middle<String> { }

TypeRef.of(Bottom.class).supertype(Outer.class);   // TypeRef<Outer<List<String>>>
```

## When a variable cannot be resolved

Resolution goes as far as the context allows and is honest about the rest. Two
things can happen.

**The variable survives.** If the context binds a variable to *another*
variable, there is no concrete answer, and the answer is expressed in terms of
the variable that is left:

```java
class Base<T> { public T get() { ... } }
class Sub<X> extends Base<X> { }

TypeRef.returnType(Base.class.getMethod("get"), Sub.class).type();
// X — Sub binds T to its own X, which nothing binds further
```

An unresolvable variable is kept, never dropped. A wildcard bounded by one
stays bounded by it — `List<? extends T>` does not quietly widen to `List<?>` —
so what comes back always describes the same set of types the declaration did.

The same is true of a method's own type variables, which no class context can
bind. For those, `erasure()` gives the class the compiler itself would use — the
erasure of the variable's first bound — and `upperBounds()` the bounds
themselves; [Recipes](recipes.md#bind-a-generic-methods-own-type-variables)
walks through it.

**The answer is empty, or a variable.** A raw type binds nothing, so
`typeArgument` reports `Optional.empty()` rather than inventing an answer. A
reference that binds the argument to a variable — a `where` template — answers
with that variable, which is exactly what it binds:

```java
TypeRef.of(ArrayList.class).typeArgument(List.class, 0);   // Optional.empty()

static <E> TypeRef<ArrayList<E>> template() { return new TypeRef<ArrayList<E>>() {}; }
template().typeArgument(List.class, 0);                     // Optional[TypeRef<E>]
template().supertype(List.class);                           // TypeRef<List<E>>
```

Either way you can check what a reference still carries:

```java
TypeRef<?> ref = TypeRef.returnType(method, Sub.class);

ref.unresolvedVariables();   // [X]
```

A reference holding an unresolved variable cannot report a raw class —
`rawClass()` throws. Use `erasure()`, which always answers: the erasure of a
variable is the erasure of its first bound. Assignability treats the variable as
one fixed, unknown type, [as the compiler does](assignability.md#type-variables),
so resolve it first if you mean a particular type.

## Claiming a type reflection cannot know

The member factories return `TypeRef<?>`, because a `Field` or `Method` does not
tell the compiler what it holds. When you know, say so:

```java
TypeRef<String> firstName = TypeRef.fieldType(field).coerced();
```

`coerced()` is the counterpart of `resolved()`: one returns the reference having
*checked* something, the other having *claimed* something. Nothing verifies the
claim — a wrong one surfaces as a `ClassCastException` where the value is used,
exactly like the cast you would otherwise write. The difference is that it is
written once, visibly, rather than at every call site.

## A worked example

Dispatching to the right handler for a payload, resolving what each handler
handles:

```java
Map<TypeRef<?>, Handler<?>> byType = new HashMap<>();

for (Handler<?> handler : handlers) {
    TypeRef.of(handler.getClass())
           .typeArgument(Handler.class, 0)
           .ifPresent(handled -> byType.put(handled, handler));
}
```

`TypeRef.of(handler.getClass())` reads the *runtime* class, so a named or
anonymous class that binds the parameter resolves cleanly. A
[lambda](#lambdas-and-method-references) does not, and is skipped. An
implementation that is itself generic has nothing to bind, `typeArgument`
returns empty, and `ifPresent` skips it — which is the behaviour you want, since
such a handler cannot claim a concrete type.

## Lambdas and method references

The type argument of a lambda or a method reference cannot be recovered. The
class the JVM generates for it implements the raw interface, so there is nothing
to read:

```java
Handler<String> lambda = value -> System.out.println(value);

TypeRef.of(lambda.getClass()).typeArgument(Handler.class, 0);   // Optional.empty()
```

An anonymous class records it:

```java
Handler<String> anonymous = new Handler<>() {
    @Override
    public void handle(String value) {
        System.out.println(value);
    }
};

TypeRef.of(anonymous.getClass()).typeArgument(Handler.class, 0);   // Optional[TypeRef<String>]
```

To accept lambdas, have the caller name the type when registering one:

```java
<T> void register(TypeRef<T> type, Handler<T> handler) { ... }

register(TypeRef.of(String.class), value -> System.out.println(value));
```
