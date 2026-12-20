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

import java.lang.reflect.Field;
import java.lang.reflect.GenericArrayType;
import java.lang.reflect.Method;
import java.lang.reflect.Parameter;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.lang.reflect.TypeVariable;
import java.lang.reflect.WildcardType;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.StringJoiner;

/**
 * A super-type token that captures a generic {@link Type} at compile time via an anonymous
 * subclass. Useful for passing a parameterized type as an argument when {@code Class<T>} would
 * erase the type parameters.
 *
 * <pre>{@code
 * TypeRef<Map<String, Integer>> ref = new TypeRef<>() {};
 * Type type = ref.type(); // ParameterizedType: Map<String, Integer>
 * }</pre>
 *
 * <p>References are value-based: two that name the same type are equal and hash alike whichever
 * {@link Type} implementation each holds, so they are safe as keys in a hash-based collection. One
 * exception: a type built by {@link #parameterized(Class, TypeRef...)} for an inner class of a
 * <em>generic</em> outer class cannot record the outer class's own type arguments, so {@code
 * Outer<String>.Inner<Integer>} built here is not equal to the same type captured by an anonymous
 * subclass.
 *
 * <p>Operations that walk a type — equality, hashing, {@code toString} and assignability — recurse
 * over its structure without a depth limit, so a pathologically nested type (thousands of levels)
 * can exhaust the stack. Types originate from compiled class files or from code already running in
 * the process, so this is not reachable from untrusted input.
 *
 * @param <T> the captured type
 */
public abstract class TypeRef<T> {

  private static final String OTHER_MUST_NOT_BE_NULL = "other must not be null";
  private static final String CONTEXT_MUST_NOT_BE_NULL = "context must not be null";
  private static final String PARAMETER_MUST_NOT_BE_NULL = "parameter must not be null";
  private static final String FIELD_MUST_NOT_BE_NULL = "field must not be null";
  private static final String METHOD_MUST_NOT_BE_NULL = "method must not be null";

  private final Type type;

  /**
   * Captures the type argument supplied by the anonymous subclass.
   *
   * <p>Beware the diamond with {@code var}: {@code var ref = new TypeRef<>() {}} has nothing to
   * infer from and captures {@link Object}, silently. Give the reference an explicit type — {@code
   * TypeRef<List<String>> ref = new TypeRef<>() {}} — or write the argument out.
   *
   * <p>A variable <em>inside</em> the captured type is allowed: {@code new TypeRef<Envelope<E>>()
   * {}} in a generic method is the template that {@link #where(TypeParameter, TypeRef)} fills in.
   * {@link #unresolvedVariables()} reports what is left, and {@link #resolved()} checks for it.
   *
   * @throws IllegalArgumentException if the subclass is not parameterized, or if the captured
   *     argument is a type variable — {@code new TypeRef<T>() {}} inside a generic method or class
   *     captures {@code T} itself rather than the type it stands for, producing a reference whose
   *     raw class and assignability answers are meaningless
   */
  protected TypeRef() {
    // A subclass may rebind on the way up — Mid2<X> extends Mid<X, List<X>> — and the walk
    // resolves each level in turn, so what reaches T is final.
    Type captured =
        TypeBindings.of(getClass(), TypeRef.class)
            .map(bindings -> bindings.get(TypeRef.class.getTypeParameters()[0]))
            .orElse(null);
    if (captured == null) {
      throw new IllegalArgumentException(
          "TypeRef must be created as a parameterized anonymous subclass");
    }
    if (captured instanceof TypeVariable<?>) {
      throw new IllegalArgumentException(
          "TypeRef cannot capture the type variable "
              + captured
              + ": the type argument must be concrete where the anonymous subclass is created");
    }
    this.type = captured;
  }

  private TypeRef(Type type) {
    this.type = type;
  }

  /**
   * Creates a {@link TypeRef} for a class.
   *
   * <p>A generic class is accepted and captured <em>raw</em>: {@code of(List.class)} holds {@code
   * List}, not {@code List<Something>}. A raw reference cannot answer questions about its type
   * arguments — {@link #typeArgument(Class, int)} returns {@link Optional#empty()} and {@link
   * #supertype(Class)} projects to the raw supertype. To name the arguments, capture the type with
   * an anonymous subclass, use a combinator such as {@link #listOf(TypeRef)}, or build one with
   * {@link #where(TypeParameter, TypeRef)}.
   *
   * @param type the class
   * @param <T> the type
   * @return a type reference wrapping the class
   */
  public static <T> TypeRef<T> of(Class<T> type) {
    Objects.requireNonNull(type, "type must not be null");
    return new TypeRef<>(type) {};
  }

  /**
   * Creates a {@link TypeRef} wrapping an arbitrary {@link Type}. The returned reference has an
   * unknown compile-time parameter since {@code Type} does not carry generic information at the JVM
   * level.
   *
   * @param type the type
   * @return a type reference wrapping the type
   */
  public static TypeRef<?> of(Type type) {
    Objects.requireNonNull(type, "type must not be null");
    return new TypeRef<>(type) {};
  }

  /**
   * A reference to {@code List<E>} built from the reference to {@code E}.
   *
   * @param element the element type
   * @param <E> the element type
   * @return a reference to {@code List<E>}, equal to the same type captured by an anonymous
   *     subclass
   * @throws NullPointerException if {@code element} is null
   * @throws IllegalArgumentException if {@code element} is a primitive type
   */
  public static <E> TypeRef<List<E>> listOf(TypeRef<E> element) {
    return new TypeRef<List<E>>(parameterizedType(List.class, element)) {};
  }

  /**
   * A reference to {@code E[]} built from the reference to {@code E}.
   *
   * <p>A {@link GenericArrayType} cannot otherwise be built without reaching into JDK internals, so
   * this is the only way to name an array of a parameterized type at run time. An array of a
   * non-generic type comes back as the corresponding array {@link Class}, which is how the JDK
   * itself models it.
   *
   * @param component the component type
   * @param <E> the component type
   * @return a reference to {@code E[]}
   * @throws NullPointerException if {@code component} is null
   * @throws IllegalArgumentException if {@code component} is {@code void} or a wildcard
   */
  public static <E> TypeRef<E[]> arrayOf(TypeRef<E> component) {
    Objects.requireNonNull(component, "component must not be null");
    if (void.class.equals(component.type)) {
      throw new IllegalArgumentException("there is no array of void");
    }
    if (component.type instanceof WildcardType) {
      throw new IllegalArgumentException(
          "there is no array of a wildcard: " + component.type.getTypeName());
    }
    // The JDK models an array of a non-generic type as a Class, not a GenericArrayType; matching
    // that keeps a built array type equal to the same type captured by an anonymous subclass.
    Type arrayType =
        component.type instanceof Class<?> clazz
            ? clazz.arrayType()
            : new SyntheticGenericArrayType(component.type);
    return new TypeRef<E[]>(arrayType) {};
  }

  /**
   * A reference to {@code Set<E>} built from the reference to {@code E}.
   *
   * @param element the element type
   * @param <E> the element type
   * @return a reference to {@code Set<E>}
   * @throws NullPointerException if {@code element} is null
   * @throws IllegalArgumentException if {@code element} is a primitive type
   */
  public static <E> TypeRef<Set<E>> setOf(TypeRef<E> element) {
    return new TypeRef<Set<E>>(parameterizedType(Set.class, element)) {};
  }

  /**
   * A reference to {@code Optional<E>} built from the reference to {@code E}.
   *
   * @param element the element type
   * @param <E> the element type
   * @return a reference to {@code Optional<E>}
   * @throws NullPointerException if {@code element} is null
   * @throws IllegalArgumentException if {@code element} is a primitive type
   */
  public static <E> TypeRef<Optional<E>> optionalOf(TypeRef<E> element) {
    return new TypeRef<Optional<E>>(parameterizedType(Optional.class, element)) {};
  }

  /**
   * A reference to {@code Map<K, V>} built from the references to {@code K} and {@code V}.
   *
   * @param key the key type
   * @param value the value type
   * @param <K> the key type
   * @param <V> the value type
   * @return a reference to {@code Map<K, V>}
   * @throws NullPointerException if {@code key} or {@code value} is null
   * @throws IllegalArgumentException if {@code key} or {@code value} is a primitive type
   */
  public static <K, V> TypeRef<Map<K, V>> mapOf(TypeRef<K> key, TypeRef<V> value) {
    return new TypeRef<Map<K, V>>(parameterizedType(Map.class, key, value)) {};
  }

  /**
   * A reference to any generic class applied to the given type arguments — your own {@code
   * Envelope<T>} built from a {@code TypeRef<T>}, for example. The typed combinators ({@link
   * #listOf}, {@link #mapOf} and friends) cover the common JDK types; this covers every other
   * generic class. {@code T} is taken from the assignment context, so declare the reference you
   * mean:
   *
   * <pre>{@code
   * TypeRef<Envelope<String>> ref = TypeRef.parameterized(Envelope.class, TypeRef.of(String.class));
   * }</pre>
   *
   * <p>The class literal is a witness for {@code T}: because a raw type is a supertype of each of
   * its parameterizations, {@code Class<? super T>} lets the compiler reject {@code
   * TypeRef<List<String>> ref = parameterized(Set.class, element)}. The arity of {@code arguments}
   * is checked at construction, and a class with no type parameters is rejected.
   *
   * <p>What remains unchecked is the identity and order of {@code arguments} against {@code T}'s
   * own type arguments, and {@code T} naming a <em>subtype</em> of {@code raw} ({@code
   * TypeRef<ArrayList<String>>} built from {@code List.class}). Neither fails here: the reference
   * is created, {@link #rawClass()} reports the erasure of {@code raw} rather than of {@code T},
   * and the mismatch surfaces as a {@link ClassCastException} wherever a value is finally used.
   * {@link #where(TypeParameter, TypeRef)} has no such gap and should be preferred when the
   * result's compile-time type matters; reach for this when it does not, and round-trip the test.
   *
   * <p>An inner class of a <em>generic</em> outer class is built with a raw owner, since the outer
   * class's arguments have nowhere to come from: {@code Outer<String>.Inner<Integer>} built here is
   * not equal to the same type captured by an anonymous subclass. Capture such a type instead.
   *
   * @param raw the generic class, such as {@code Envelope.class}
   * @param arguments one type reference per type parameter of {@code raw}, in declaration order;
   *     each must be a reference type, not a primitive
   * @param <T> {@code raw} applied to {@code arguments}
   * @return a reference to {@code raw} applied to {@code arguments}
   * @throws NullPointerException if {@code raw}, {@code arguments} or any argument is null
   * @throws IllegalArgumentException if {@code raw} declares no type parameters, if the number of
   *     arguments does not match the number it declares, if an argument is a primitive type, or if
   *     an argument is outside its parameter's bound — judged as javac judges it, so {@code
   *     EnumSet<String>} and the raw {@code EnumSet<Enum>} are both rejected. An argument that
   *     names a type variable is accepted, since it may yet be bound to something that fits
   */
  public static <T> TypeRef<T> parameterized(Class<? super T> raw, TypeRef<?>... arguments) {
    return new TypeRef<T>(parameterizedType(raw, arguments)) {};
  }

  private static ParameterizedType parameterizedType(Class<?> raw, TypeRef<?>... arguments) {
    Objects.requireNonNull(raw, "raw must not be null");
    Objects.requireNonNull(arguments, "arguments must not be null");
    int expected = raw.getTypeParameters().length;
    if (expected == 0) {
      throw new IllegalArgumentException(raw.getName() + " is not a generic class");
    }
    if (arguments.length != expected) {
      throw new IllegalArgumentException(
          raw.getSimpleName()
              + " declares "
              + expected
              + " type parameter(s) but "
              + arguments.length
              + " argument(s) were given");
    }
    Type[] types = new Type[arguments.length];
    for (int i = 0; i < arguments.length; i++) {
      Type argument = Objects.requireNonNull(arguments[i], "arguments must not contain null").type;
      if (argument instanceof Class<?> clazz && clazz.isPrimitive()) {
        throw new IllegalArgumentException(
            "a type argument cannot be primitive: " + clazz.getName() + " (use its wrapper)");
      }
      types[i] = argument;
    }
    TypeBounds.check(raw, types);
    return new SyntheticParameterizedType(raw, types);
  }

  /**
   * Creates a {@link TypeRef} for a method parameter, with type variables resolved against the
   * parameter's declaring class. If the parameter's type involves type variables inherited from a
   * generic supertype, use {@link #parameterType(Parameter, Class)} to supply a concrete subtype
   * context.
   *
   * @param parameter the parameter
   * @return a type reference for the (possibly unresolved) parameter type
   */
  public static TypeRef<?> parameterType(Parameter parameter) {
    Objects.requireNonNull(parameter, PARAMETER_MUST_NOT_BE_NULL);
    return parameterType(parameter, parameter.getDeclaringExecutable().getDeclaringClass());
  }

  /**
   * Creates a {@link TypeRef} for a method parameter, with type variables resolved against {@code
   * context}'s class hierarchy. Use this when the parameter's declaring class has type variables
   * bound by a concrete subtype.
   *
   * @param parameter the parameter
   * @param context the concrete class whose bindings should be applied
   * @return a type reference with variables substituted as far as {@code context} allows
   */
  public static TypeRef<?> parameterType(Parameter parameter, Class<?> context) {
    Objects.requireNonNull(parameter, PARAMETER_MUST_NOT_BE_NULL);
    Objects.requireNonNull(context, CONTEXT_MUST_NOT_BE_NULL);
    return resolveAgainst(
        parameter.getParameterizedType(),
        parameter.getDeclaringExecutable().getDeclaringClass(),
        context);
  }

  /**
   * Creates a {@link TypeRef} for a method parameter, with type variables resolved against a
   * <em>parameterized</em> context.
   *
   * <p>A {@link Class} context can only carry what a class literal carries, so {@code Sub.class}
   * for {@code class Sub<X> extends Base<X>} knows no argument for {@code X}: the parameter's type
   * resolves only as far as {@code Sub}'s own variable. A reference keeps the argument, and the
   * variable resolves all the way:
   *
   * <pre>{@code
   * TypeRef.parameterType(parameter, Sub.class);                      // TypeRef<X>
   * TypeRef.parameterType(parameter, new TypeRef<Sub<String>>() {});  // TypeRef<String>
   * }</pre>
   *
   * @param parameter the parameter
   * @param context the type whose bindings should be applied
   * @return a type reference with variables substituted as far as {@code context} allows
   * @throws NullPointerException if {@code parameter} or {@code context} is null
   * @throws IllegalArgumentException if {@code context} is not a subtype of the declaring class
   */
  public static TypeRef<?> parameterType(Parameter parameter, TypeRef<?> context) {
    Objects.requireNonNull(parameter, PARAMETER_MUST_NOT_BE_NULL);
    Objects.requireNonNull(context, CONTEXT_MUST_NOT_BE_NULL);
    return resolveAgainst(
        parameter.getParameterizedType(),
        parameter.getDeclaringExecutable().getDeclaringClass(),
        context.type);
  }

  /**
   * Creates a {@link TypeRef} for a method's return type, with type variables resolved against the
   * method's declaring class.
   *
   * @param method the method
   * @return a type reference for the (possibly unresolved) return type
   */
  public static TypeRef<?> returnType(Method method) {
    Objects.requireNonNull(method, METHOD_MUST_NOT_BE_NULL);
    return returnType(method, method.getDeclaringClass());
  }

  /**
   * Creates a {@link TypeRef} for a method's return type, with type variables resolved against
   * {@code context}'s class hierarchy.
   *
   * @param method the method
   * @param context the concrete class whose bindings should be applied
   * @return a type reference with variables substituted as far as {@code context} allows
   */
  public static TypeRef<?> returnType(Method method, Class<?> context) {
    Objects.requireNonNull(method, METHOD_MUST_NOT_BE_NULL);
    Objects.requireNonNull(context, CONTEXT_MUST_NOT_BE_NULL);
    return resolveAgainst(method.getGenericReturnType(), method.getDeclaringClass(), context);
  }

  /**
   * Creates a {@link TypeRef} for a field, with type variables resolved against the field's
   * declaring class.
   *
   * @param field the field
   * @return a type reference for the (possibly unresolved) field type
   * @throws NullPointerException if {@code field} is null
   */
  public static TypeRef<?> fieldType(Field field) {
    Objects.requireNonNull(field, FIELD_MUST_NOT_BE_NULL);
    return fieldType(field, field.getDeclaringClass());
  }

  /**
   * Creates a {@link TypeRef} for a field, with type variables resolved against {@code context}'s
   * class hierarchy. Use this when the declaring class has type variables bound by a concrete
   * subtype.
   *
   * @param field the field
   * @param context the concrete class whose bindings should be applied
   * @return a type reference with variables substituted as far as {@code context} allows
   * @throws NullPointerException if {@code field} or {@code context} is null
   * @throws IllegalArgumentException if {@code context} is not a subtype of the declaring class
   */
  public static TypeRef<?> fieldType(Field field, Class<?> context) {
    Objects.requireNonNull(field, FIELD_MUST_NOT_BE_NULL);
    Objects.requireNonNull(context, CONTEXT_MUST_NOT_BE_NULL);
    return resolveAgainst(field.getGenericType(), field.getDeclaringClass(), context);
  }

  /**
   * Creates a {@link TypeRef} for a method's return type, with type variables resolved against a
   * <em>parameterized</em> context. See {@link #parameterType(Parameter, TypeRef)} for what a
   * reference context can resolve that a {@link Class} context cannot.
   *
   * @param method the method
   * @param context the type whose bindings should be applied
   * @return a type reference with variables substituted as far as {@code context} allows
   * @throws NullPointerException if {@code method} or {@code context} is null
   * @throws IllegalArgumentException if {@code context} is not a subtype of the declaring class
   */
  public static TypeRef<?> returnType(Method method, TypeRef<?> context) {
    Objects.requireNonNull(method, METHOD_MUST_NOT_BE_NULL);
    Objects.requireNonNull(context, CONTEXT_MUST_NOT_BE_NULL);
    return resolveAgainst(method.getGenericReturnType(), method.getDeclaringClass(), context.type);
  }

  /**
   * Creates a {@link TypeRef} for a field, with type variables resolved against a
   * <em>parameterized</em> context. See {@link #parameterType(Parameter, TypeRef)} for what a
   * reference context can resolve that a {@link Class} context cannot.
   *
   * @param field the field
   * @param context the type whose bindings should be applied
   * @return a type reference with variables substituted as far as {@code context} allows
   * @throws NullPointerException if {@code field} or {@code context} is null
   * @throws IllegalArgumentException if {@code context} is not a subtype of the declaring class
   */
  public static TypeRef<?> fieldType(Field field, TypeRef<?> context) {
    Objects.requireNonNull(field, FIELD_MUST_NOT_BE_NULL);
    Objects.requireNonNull(context, CONTEXT_MUST_NOT_BE_NULL);
    return resolveAgainst(field.getGenericType(), field.getDeclaringClass(), context.type);
  }

  /**
   * The enclosing type of {@code raw}, with the outer class's own variables resolved where it has
   * any. An inner class of a generic outer — {@code Outer<String>.Inner<Integer>} — is only fully
   * named when the owner carries its arguments too.
   */
  private static Type owner(Class<?> raw, Map<TypeVariable<?>, Type> typeArgs) {
    Class<?> declaring = raw.getDeclaringClass();
    if (declaring == null) {
      return null;
    }
    // Recurse: an enclosing class may itself be enclosed, and each level carries its own
    // arguments. Outer<String>.Mid<Integer>.Deep<Long> is only fully named when Mid's owner
    // is Outer<String> rather than a raw Outer.
    Type enclosing = owner(declaring, typeArgs);
    TypeVariable<?>[] outerVariables = declaring.getTypeParameters();
    if (outerVariables.length == 0) {
      // A non-generic inner class of a generic outer still carries the outer's arguments: the JDK
      // names Outer<String>.Mid as a parameterized type with no arguments of its own.
      return enclosing instanceof ParameterizedType
          ? new SyntheticParameterizedType(enclosing, declaring, new Type[0])
          : declaring;
    }
    return resolveAll(outerVariables, typeArgs)
        .<Type>map(resolved -> new SyntheticParameterizedType(enclosing, declaring, resolved))
        .orElse(declaring);
  }

  private static boolean isArrayType(Type type) {
    return type instanceof GenericArrayType || (type instanceof Class<?> clazz && clazz.isArray());
  }

  /**
   * The bindings {@code context} supplies for {@code declaringClass}'s variables, empty when {@code
   * context} is not a subtype of it.
   */
  private static Optional<Map<TypeVariable<?>, Type>> bindings(
      Type context, Class<?> declaringClass) {
    return TypeBindings.of(context, declaringClass);
  }

  /**
   * Resolves every variable or none: empty if any is unbound. A variable bound to another variable
   * is resolved — that variable is the answer, as in a template.
   */
  private static Optional<Type[]> resolveAll(
      TypeVariable<?>[] variables, Map<TypeVariable<?>, Type> typeArgs) {
    Type[] resolved =
        Arrays.stream(variables).map(typeArgs::get).filter(Objects::nonNull).toArray(Type[]::new);
    return resolved.length == variables.length ? Optional.of(resolved) : Optional.empty();
  }

  private static TypeRef<?> resolveAgainst(Type type, Class<?> declaringClass, Type context) {
    // An array is a subtype of Object, Cloneable and Serializable, but it has no members of its own
    // to resolve: reject it plainly rather than resolve an Object member against it.
    if (isArrayType(context)) {
      throw new IllegalArgumentException(
          context.getTypeName() + " is not a subtype of " + declaringClass.getName());
    }
    // A class literal context stands for its own declaration: Sub.class answers in Sub's variables.
    Optional<Map<TypeVariable<?>, Type>> found =
        context instanceof Class<?> declared
            ? TypeBindings.ofDeclaration(declared, declaringClass)
            : bindings(context, declaringClass);
    Map<TypeVariable<?>, Type> typeArgs =
        found.orElseThrow(() ->
            new IllegalArgumentException(
                context.getTypeName() + " is not a subtype of " + declaringClass.getName()));
    // Unbound variables stay as they are, so the answer is as resolved as the context allows.
    return of(TypeSubstitution.substitute(type, typeArgs));
  }

  /**
   * Substitutes {@code argument} for {@code parameter} throughout this reference's type, returning
   * the reference the compiler expects.
   *
   * <p>This is the one way to build a fully parameterized reference with no unchecked cast and no
   * unproven claim. The static type comes from the template capture, so the compiler — not the
   * caller — establishes it:
   *
   * <pre>{@code
   * static <E> TypeRef<Envelope<E>> envelopeOf(TypeRef<E> element) {
   *   return new TypeRef<Envelope<E>>() {}.where(new TypeParameter<>() {}, element);
   * }
   *
   * envelopeOf(TypeRef.of(String.class));  // TypeRef<Envelope<String>>
   * }</pre>
   *
   * <p>Chain calls to fill more than one slot. Substituting a variable this reference does not
   * mention is rejected: it is always a mistake, and the message names the variables that are
   * available.
   *
   * @param parameter the variable to replace
   * @param argument the type to put in its place
   * @param <X> the type being substituted
   * @return a reference of the same compile-time type, with {@code parameter} replaced by {@code
   *     argument}
   * @throws NullPointerException if {@code parameter} or {@code argument} is null
   * @throws IllegalArgumentException if this reference does not mention {@code parameter}'s
   *     variable, if {@code argument} names a primitive type, or if {@code argument} is outside the
   *     variable's bound or leaves the result with an argument outside its parameter's bound
   *     ({@code EnumSet<E>} with {@code E} replaced by {@code String})
   */
  public <X> TypeRef<T> where(TypeParameter<X> parameter, TypeRef<X> argument) {
    Objects.requireNonNull(parameter, PARAMETER_MUST_NOT_BE_NULL);
    Objects.requireNonNull(argument, "argument must not be null");
    if (argument.type instanceof Class<?> clazz && clazz.isPrimitive()) {
      throw new IllegalArgumentException(
          "a type argument cannot be primitive: " + clazz.getName() + " (use its wrapper)");
    }
    Set<TypeVariable<?>> unresolved = unresolvedVariables();
    if (!unresolved.contains(parameter.variable)) {
      throw new IllegalArgumentException(
          type.getTypeName()
              + " has no type variable "
              + describe(parameter.variable)
              + " to substitute"
              + (unresolved.isEmpty() ? "" : " (it has " + names(unresolved) + ")"));
    }
    TypeBounds.checkVariable(parameter.variable, argument.type, Map.of());
    Type substituted = TypeSubstitution.substitute(type, Map.of(parameter.variable, argument.type));
    checkWellFormed(substituted);
    return new TypeRef<T>(substituted) {};
  }

  /** Checks every parameterized type within {@code type} against its class's bounds. */
  private static void checkWellFormed(Type type) {
    switch (type) {
      case ParameterizedType parameterized -> {
        checkWellFormed(parameterized.getOwnerType());
        for (Type argument : parameterized.getActualTypeArguments()) {
          checkWellFormed(argument);
        }
        TypeBounds.check(
            (Class<?>) parameterized.getRawType(), parameterized.getActualTypeArguments());
      }
      case GenericArrayType array -> checkWellFormed(array.getGenericComponentType());
      case WildcardType wildcard -> {
        for (Type bound : wildcard.getUpperBounds()) {
          checkWellFormed(bound);
        }
        for (Type bound : wildcard.getLowerBounds()) {
          checkWellFormed(bound);
        }
      }
      case null, default -> {
        // A class or a variable carries no arguments of its own.
      }
    }
  }

  /**
   * Returns the type variables this reference still carries, in the order they appear.
   *
   * <p>A reference built by substitution, or resolved against a context that could not bind every
   * variable, may still name one. Such a reference cannot describe a concrete type, so {@link
   * #rawClass()} on a bare variable throws and assignability answers are meaningless.
   *
   * @return the unresolved variables, empty if the captured type is fully concrete
   */
  public Set<TypeVariable<?>> unresolvedVariables() {
    Set<TypeVariable<?>> found = new LinkedHashSet<>();
    collectVariables(type, found);
    return found;
  }

  /**
   * Returns this reference, having checked that it names no type variable.
   *
   * <p>The terminal call of a {@link #where(TypeParameter, TypeRef)} chain: substituting some of a
   * template's variables and forgetting the rest yields a reference whose compile-time type claims
   * to be concrete while its captured type is not. This turns that into an error at the point it is
   * made rather than a puzzle at the point it is used.
   *
   * <pre>{@code
   * return new TypeRef<Map<K, V>>() {}
   *     .where(new TypeParameter<K>() {}, key)
   *     .where(new TypeParameter<V>() {}, value)
   *     .resolved();
   * }</pre>
   *
   * @return this reference
   * @throws IllegalStateException if any type variable remains unresolved
   */
  public TypeRef<T> resolved() {
    Set<TypeVariable<?>> unresolved = unresolvedVariables();
    if (!unresolved.isEmpty()) {
      throw new IllegalStateException(
          type.getTypeName() + " still has unresolved type variable(s): " + names(unresolved));
    }
    return this;
  }

  private static String names(Set<TypeVariable<?>> variables) {
    StringJoiner joined = new StringJoiner(", ");
    for (TypeVariable<?> variable : variables) {
      joined.add(describe(variable));
    }
    return joined.toString();
  }

  /**
   * Names a variable along with what declared it. Two variables can share a name — every other
   * generic method calls its parameter {@code E} — so the name alone makes for a message that reads
   * as a contradiction.
   */
  private static String describe(TypeVariable<?> variable) {
    return variable.getName() + " declared by " + variable.getGenericDeclaration();
  }

  private static void collectVariables(Type type, Set<TypeVariable<?>> into) {
    switch (type) {
      case TypeVariable<?> variable -> into.add(variable);
      case ParameterizedType parameterized -> {
        if (parameterized.getOwnerType() != null) {
          collectVariables(parameterized.getOwnerType(), into);
        }
        for (Type argument : parameterized.getActualTypeArguments()) {
          collectVariables(argument, into);
        }
      }
      case GenericArrayType array -> collectVariables(array.getGenericComponentType(), into);
      case WildcardType wildcard -> {
        for (Type bound : wildcard.getUpperBounds()) {
          collectVariables(bound, into);
        }
        for (Type bound : wildcard.getLowerBounds()) {
          collectVariables(bound, into);
        }
      }
      default -> {
        // a Class, or a Type implementation with no nested structure
      }
    }
  }

  /**
   * Returns {@code true} if a value of {@code other} is assignable to this reference's captured
   * type, honoring Java's generic assignability rules (invariant type arguments, wildcard bounds,
   * raw-class hierarchy).
   *
   * @param other the candidate source type
   * @return {@code true} if assignment-compatible
   * @throws NullPointerException if {@code other} is null. A null {@link Type} could be read as the
   *     null type, which is assignable to every reference type; answering {@code true} for a caller
   *     who simply had nothing to pass is worse than saying so.
   */
  public boolean isAssignableFrom(Type other) {
    Objects.requireNonNull(other, OTHER_MUST_NOT_BE_NULL);
    return Assignability.isAssignable(other, type);
  }

  /**
   * {@link #isAssignableFrom(Type)} overload for a raw {@link Class}.
   *
   * @param other the candidate source type
   * @return {@code true} if assignment-compatible
   * @throws NullPointerException if {@code other} is null
   */
  public boolean isAssignableFrom(Class<?> other) {
    Objects.requireNonNull(other, OTHER_MUST_NOT_BE_NULL);
    return isAssignableFrom((Type) other);
  }

  /**
   * {@link #isAssignableFrom(Type)} overload for another {@link TypeRef}.
   *
   * @param other the candidate source type
   * @return {@code true} if assignment-compatible
   * @throws NullPointerException if {@code other} is null
   */
  public boolean isAssignableFrom(TypeRef<?> other) {
    Objects.requireNonNull(other, OTHER_MUST_NOT_BE_NULL);
    return isAssignableFrom(other.type);
  }

  /**
   * Returns {@code true} if a value of this reference's captured type is assignable to {@code
   * other} — the mirror of {@link #isAssignableFrom(Type)}, for when the value's type is what you
   * hold and the target is what you are checking against.
   *
   * @param other the candidate target type
   * @return {@code true} if assignment-compatible
   * @throws NullPointerException if {@code other} is null
   */
  public boolean isAssignableTo(Type other) {
    Objects.requireNonNull(other, OTHER_MUST_NOT_BE_NULL);
    return Assignability.isAssignable(type, other);
  }

  /**
   * {@link #isAssignableTo(Type)} overload for a raw {@link Class}.
   *
   * @param other the candidate target type
   * @return {@code true} if assignment-compatible
   * @throws NullPointerException if {@code other} is null
   */
  public boolean isAssignableTo(Class<?> other) {
    Objects.requireNonNull(other, OTHER_MUST_NOT_BE_NULL);
    return isAssignableTo((Type) other);
  }

  /**
   * {@link #isAssignableTo(Type)} overload for another {@link TypeRef}.
   *
   * @param other the candidate target type
   * @return {@code true} if assignment-compatible
   * @throws NullPointerException if {@code other} is null
   */
  public boolean isAssignableTo(TypeRef<?> other) {
    Objects.requireNonNull(other, OTHER_MUST_NOT_BE_NULL);
    return isAssignableTo(other.type);
  }

  /**
   * Returns the component type if this reference names an array.
   *
   * <p>Covers both shapes an array takes in reflection: a {@link Class} such as {@code
   * String[].class}, and a {@link GenericArrayType} such as {@code List<String>[]}.
   *
   * @return the component type, or {@link Optional#empty()} if this is not an array
   */
  public Optional<TypeRef<?>> componentType() {
    return switch (type) {
      case Class<?> clazz when clazz.isArray() -> Optional.of(of(clazz.getComponentType()));
      case GenericArrayType array -> Optional.of(of(array.getGenericComponentType()));
      default -> Optional.empty();
    };
  }

  /**
   * Returns this type's own type arguments, in declaration order.
   *
   * <p>These are the arguments of the captured type itself, not of a supertype: use {@link
   * #typeArgument(Class, int)} or {@link #supertype(Class)} to ask about a supertype's arguments.
   *
   * @return the type arguments, empty if the captured type is not parameterized
   */
  public List<TypeRef<?>> typeArguments() {
    if (!(type instanceof ParameterizedType parameterized)) {
      return List.of();
    }
    List<TypeRef<?>> arguments = new ArrayList<>();
    for (Type argument : parameterized.getActualTypeArguments()) {
      arguments.add(of(argument));
    }
    return List.copyOf(arguments);
  }

  /**
   * Returns the concrete type bound to {@code variable} within this reference's hierarchy, if
   * resolvable.
   *
   * <p>Naming the variable is sturdier than naming a position: {@code
   * typeArgument(Map.class.getTypeParameters()[1])} says which parameter is meant even if the
   * declaring class later gains one.
   *
   * @param variable the type variable to resolve
   * @return the resolved argument, or {@link Optional#empty()} if it is not resolvable here
   * @throws NullPointerException if {@code variable} is null
   */
  public Optional<TypeRef<?>> typeArgument(TypeVariable<?> variable) {
    Objects.requireNonNull(variable, "variable must not be null");
    if (!(variable.getGenericDeclaration() instanceof Class<?> definingClass)) {
      return Optional.empty();
    }
    // A missing binding — a raw type, or a variable the context leaves open — is "not
    // resolvable here". A binding to a variable is an answer: in a template it is the point.
    return bindings(type, definingClass).map(typeArgs -> typeArgs.get(variable)).map(TypeRef::of);
  }

  /**
   * Returns a reference to the same type, typed as {@code TypeRef<U>}.
   *
   * <p>Reflection cannot know what a {@link Field} or {@link Method} holds, so the factories that
   * read one return {@code TypeRef<?>}. When <em>you</em> know — the field named {@code firstName}
   * holds a {@code String} — this lets you say so:
   *
   * <pre>{@code
   * TypeRef<String> firstName = TypeRef.fieldType(field).coerced();
   * }</pre>
   *
   * <p>It is the counterpart of {@link #resolved()}: that one returns this reference having
   * <em>checked</em> something, this one returns it having <em>claimed</em> something.
   *
   * <p>The answer is a new reference to the same captured type, so no unchecked cast is involved:
   * it is equal to this one, and to any other reference naming that type.
   *
   * <p>This is an assertion, not a proof. Nothing checks that {@code U} matches the captured type,
   * and a wrong one surfaces as a {@link ClassCastException} wherever a value is finally used —
   * exactly like a cast you would otherwise write yourself. The difference is that it is written
   * here, visibly, instead of as an unchecked cast at every call site. Where the compiler *can*
   * establish the type, prefer {@link #where(TypeParameter, TypeRef)}, which proves it.
   *
   * @param <U> the type you are claiming this reference names
   * @return a reference to the same captured type, typed as claimed
   */
  public <U> TypeRef<U> coerced() {
    return new TypeRef<U>(type) {};
  }

  /**
   * Returns the captured type.
   *
   * <p>Most often a {@link Class} or a {@link ParameterizedType}, but a reference obtained from
   * {@link #of(Type)}, {@link #parameterType(Parameter)} or {@link #typeArgument(Class, int)} may
   * hold any {@link Type}: a {@link java.lang.reflect.GenericArrayType}, a {@link
   * java.lang.reflect.WildcardType}, or an unresolved {@link TypeVariable}. {@link
   * #unresolvedVariables()} reports whether variables remain.
   *
   * @return the captured type
   */
  public Type type() {
    return type;
  }

  /**
   * Whether this reference names an array: a {@link Class} such as {@code String[].class}, or a
   * {@link GenericArrayType} such as {@code List<String>[]}.
   *
   * @return {@code true} for an array type
   */
  public boolean isArray() {
    return isArrayType(type);
  }

  /**
   * Whether this reference names a primitive type, {@code void} included.
   *
   * @return {@code true} for {@code int.class}, {@code void.class} and the like
   */
  public boolean isPrimitive() {
    return type instanceof Class<?> clazz && clazz.isPrimitive();
  }

  /**
   * Whether this reference names a parameterized type, such as {@code List<String>}. A type with no
   * arguments of its own but a parameterized owner — {@code Outer<String>.Inner} — counts too.
   *
   * @return {@code true} for a {@link ParameterizedType}
   */
  public boolean isParameterized() {
    return type instanceof ParameterizedType;
  }

  /**
   * Whether this reference names a wildcard, as {@link #typeArguments()} can return for {@code
   * List<?>}.
   *
   * @return {@code true} for a {@link WildcardType}
   */
  public boolean isWildcard() {
    return type instanceof WildcardType;
  }

  /**
   * Whether this reference names a bare type variable, such as the type of a generic field that no
   * context resolved.
   *
   * @return {@code true} for a {@link TypeVariable}
   */
  public boolean isTypeVariable() {
    return type instanceof TypeVariable<?>;
  }

  /**
   * Whether this reference names a raw type: a generic class without its arguments, as {@link
   * #of(Class)} captures {@code List.class}, or an inner class of a generic outer named the same
   * way. An array of a raw type, {@code List[]}, is raw too (JLS §4.8). A raw reference cannot
   * answer questions about type arguments.
   *
   * @return {@code true} for a raw type
   */
  public boolean isRaw() {
    if (!(type instanceof Class<?> clazz)) {
      return false;
    }
    Class<?> element = clazz;
    while (element.isArray()) {
      element = element.getComponentType();
    }
    return TypeBindings.isRaw(element);
  }

  /**
   * The wrapper of a primitive type: {@code Integer} for {@code int}, {@code Void} for {@code
   * void}. Any other reference comes back as it is. Handy before {@link Class#cast}, which cannot
   * cast to a primitive.
   *
   * @return the wrapper reference, or this reference if it is not primitive
   */
  public TypeRef<T> wrap() {
    if (type instanceof Class<?> clazz && clazz.isPrimitive()) {
      return new TypeRef<T>(Primitives.wrapper(clazz)) {};
    }
    return this;
  }

  /**
   * The primitive type of a wrapper: {@code int} for {@code Integer}, {@code void} for {@code
   * Void}. Any other reference comes back as it is.
   *
   * @return the primitive reference, or this reference if it is not a wrapper
   */
  public TypeRef<T> unwrap() {
    if (type instanceof Class<?> clazz && Primitives.primitive(clazz) != null) {
      return new TypeRef<T>(Primitives.primitive(clazz)) {};
    }
    return this;
  }

  /**
   * The type this one is a member of: {@code Outer<String>} for {@code Outer<String>.Inner}, or the
   * declaring class of a nested class.
   *
   * @return the owner, or {@link Optional#empty()} for a top-level, local or anonymous class, a
   *     primitive, an array, a wildcard or a type variable
   */
  public Optional<TypeRef<?>> ownerType() {
    return switch (type) {
      case ParameterizedType parameterized ->
          Optional.ofNullable(parameterized.getOwnerType()).map(TypeRef::of);
      case Class<?> clazz -> Optional.ofNullable(clazz.getDeclaringClass()).map(TypeRef::of);
      default -> Optional.empty();
    };
  }

  /**
   * The upper bounds of a wildcard or a type variable: {@code Number} for {@code ? extends Number}
   * or {@code N extends Number}, {@code Object} for {@code ?} and {@code ? super Integer}.
   *
   * @return the upper bounds, in declaration order; empty for any other kind of type
   */
  public List<TypeRef<?>> upperBounds() {
    return switch (type) {
      case WildcardType wildcard -> refs(implicitUpperBounds(wildcard));
      case TypeVariable<?> variable -> refs(variable.getBounds());
      default -> List.of();
    };
  }

  /**
   * The lower bounds of a wildcard: {@code Integer} for {@code ? super Integer}.
   *
   * @return the lower bounds; empty for any other wildcard or kind of type
   */
  public List<TypeRef<?>> lowerBounds() {
    return type instanceof WildcardType wildcard ? refs(wildcard.getLowerBounds()) : List.of();
  }

  private static List<TypeRef<?>> refs(Type[] types) {
    List<TypeRef<?>> refs = new ArrayList<>(types.length);
    for (Type each : types) {
      refs.add(of(each));
    }
    return List.copyOf(refs);
  }

  /**
   * Returns the erased class of the captured type: {@code Map.class} for {@code Map<String,
   * Integer>}, the class itself for a non-generic type.
   *
   * <p>This method contains the only unchecked cast in the codebase. It is sound for every
   * reference whose {@code T} the compiler established — one captured by an anonymous subclass,
   * returned by {@link #of(Class)} or a combinator, or built by {@link #where(TypeParameter,
   * TypeRef)} — because such a {@code TypeRef<T>} captures {@code T} and nothing else, so the
   * erasure of the captured type is the erasure of {@code T}. Returning {@code Class<T>} rather
   * than {@code Class<?>} means those callers can narrow a value with {@link Class#cast} — a
   * checked cast — instead of writing an unchecked cast of their own at every call site.
   *
   * <p>It is <em>not</em> sound for a reference from {@link #parameterized(Class, TypeRef...)},
   * whose {@code T} is asserted by the caller rather than proved; see that method for what it does
   * and does not check.
   *
   * @return the erased class of {@code T}
   * @throws IllegalArgumentException if the captured type has no single erased class, as for an
   *     unresolved type variable, a wildcard, or an array of either ({@code E[]}); {@link
   *     #erasure()} answers for those
   */
  public Class<T> rawClass() {
    return Optional.ofNullable(rawClassOf(type))
        .map(TypeRef::<T>uncheckedTypeToken)
        .orElseThrow(() ->
            new IllegalArgumentException("Type has no single erased class: " + type.getTypeName()));
  }

  /**
   * Returns the erasure of the captured type as defined by JLS §4.6. Unlike {@link #rawClass()},
   * this always yields a class and never throws:
   *
   * <ul>
   *   <li>a class erases to itself;
   *   <li>a parameterized type erases to its raw type, so {@code Map<String, Integer>} gives {@code
   *       Map};
   *   <li>a generic array erases to an array of its component's erasure, so {@code T[]} gives
   *       {@code Object[]} and {@code List<String>[]} gives {@code List[]};
   *   <li>a type variable erases to the erasure of its first bound, so {@code <T>} gives {@code
   *       Object} and {@code <N extends Number>} gives {@code Number};
   *   <li>a wildcard erases to the erasure of its first upper bound, or {@code Object} when it has
   *       none.
   * </ul>
   *
   * <p>This is the right method for a type that may hold variables no context can resolve, such as
   * the parameter of a generic method {@code <T> void handle(T value)}. It returns {@code Class<?>}
   * rather than {@code Class<T>} because a variable's bound is not {@code T}.
   *
   * @return the erased class of the captured type
   */
  public Class<?> erasure() {
    return erasure(type);
  }

  private static Class<?> erasure(Type type) {
    return switch (type) {
      case Class<?> cls -> cls;
      case ParameterizedType parameterized -> erasure(parameterized.getRawType());
      case GenericArrayType array -> erasure(array.getGenericComponentType()).arrayType();
      case TypeVariable<?> variable -> firstBoundErasure(variable.getBounds());
      case WildcardType wildcard -> firstBoundErasure(wildcard.getUpperBounds());
      default -> Object.class;
    };
  }

  private static Class<?> firstBoundErasure(Type[] bounds) {
    return bounds.length == 0 ? Object.class : erasure(bounds[0]);
  }

  /**
   * The type-token bridge: the one place the erased class is asserted to be {@code Class<T>}.
   * Isolated so the unchecked cast has exactly one line to live on.
   */
  // Java offers no checked conversion from Class<?> to Class<T>; rawClass() documents when the
  // claim is sound, and this is the only unchecked cast in the library.
  @SuppressWarnings("unchecked")
  private static <T> Class<T> uncheckedTypeToken(Class<?> raw) {
    return (Class<T>) raw;
  }

  /**
   * Returns the concrete type argument bound at position {@code index} on {@code definingClass}
   * within this reference's type hierarchy, if resolvable.
   *
   * <p>For example, {@code TypeRef.of(StringHandler.class).typeArgument(Handler.class, 0)} returns
   * {@code Optional[TypeRef<String>]} when {@code StringHandler extends Handler<String>}.
   *
   * <p>{@code definingClass} is any class, not only a compile-time supertype of {@code T}, so this
   * works on the {@code TypeRef<?>} that {@link #fieldType(Field)} and its siblings return. A class
   * this reference does not extend answers {@link Optional#empty()}.
   *
   * @param definingClass the generic class or interface declaring the type parameter
   * @param index the zero-based index of the type parameter on {@code definingClass}
   * @return the resolved type argument, or {@link Optional#empty()} if not resolvable
   */
  public Optional<TypeRef<?>> typeArgument(Class<?> definingClass, int index) {
    Objects.requireNonNull(definingClass, "definingClass must not be null");
    TypeVariable<?>[] typeParameters = definingClass.getTypeParameters();
    if (index < 0 || index >= typeParameters.length) {
      return Optional.empty();
    }
    return typeArgument(typeParameters[index]);
  }

  /**
   * Returns the fully parameterized form of a supertype within this reference's hierarchy.
   *
   * <p>For example, if this reference is {@code TypeRef<StringHandler>} where {@code StringHandler
   * extends AbstractHandler<String> implements Handler<String>}, then {@code
   * supertype(Handler.class)} returns {@code TypeRef<Handler<String>>}.
   *
   * <p>Works transitively across the class and interface hierarchy. {@code supertype} is any class,
   * not only a compile-time supertype of {@code T}, so this works on the {@code TypeRef<?>} that
   * {@link #fieldType(Field)} and its siblings return; the subtype check happens here instead.
   *
   * @param supertype the supertype to project onto
   * @return a type reference for the parameterized form of {@code supertype}
   * @throws IllegalArgumentException if this reference is not a subtype of {@code supertype}
   */
  public TypeRef<?> supertype(Class<?> supertype) {
    Objects.requireNonNull(supertype, "supertype must not be null");
    Map<TypeVariable<?>, Type> typeArgs =
        bindings(type, supertype)
            .orElseThrow(() ->
                new IllegalArgumentException(
                    type.getTypeName() + " is not a subtype of " + supertype.getName()));
    Type owner = owner(supertype, typeArgs);
    if (supertype.getTypeParameters().length == 0) {
      // Not generic itself, but an inner class of a generic outer still carries the outer's
      // arguments: Outer<String>.Inner, a parameterized type with none of its own.
      return of(
          owner instanceof ParameterizedType
              ? new SyntheticParameterizedType(owner, supertype, new Type[0])
              : supertype);
    }
    // All or nothing: a supertype whose arguments cannot all be resolved is reported raw
    // rather than half-built.
    return resolveAll(supertype.getTypeParameters(), typeArgs)
        .<TypeRef<?>>map(resolved -> of(new SyntheticParameterizedType(owner, supertype, resolved)))
        .orElseGet(() -> of(supertype));
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) return true;
    if (!(o instanceof TypeRef<?> other)) return false;
    return sameType(type, other.type);
  }

  /**
   * Structural equality across {@link Type} implementations: the JDK's, this library's, any other.
   * A wildcard with no upper bound equals {@code ? extends Object}.
   */
  static boolean sameType(Type a, Type b) {
    return switch (a) {
      case null -> b == null;
      case ParameterizedType x ->
          b instanceof ParameterizedType y
              && sameType(x.getRawType(), y.getRawType())
              && sameType(x.getOwnerType(), y.getOwnerType())
              && sameTypes(x.getActualTypeArguments(), y.getActualTypeArguments());
      case GenericArrayType x ->
          b instanceof GenericArrayType y
              && sameType(x.getGenericComponentType(), y.getGenericComponentType());
      case WildcardType x ->
          b instanceof WildcardType y
              && sameTypes(implicitUpperBounds(x), implicitUpperBounds(y))
              && sameTypes(x.getLowerBounds(), y.getLowerBounds());
      default -> a.equals(b);
    };
  }

  private static boolean sameTypes(Type[] a, Type[] b) {
    if (a.length != b.length) {
      return false;
    }
    for (int i = 0; i < a.length; i++) {
      if (!sameType(a[i], b[i])) {
        return false;
      }
    }
    return true;
  }

  /** A wildcard's upper bounds, with an absent bound read as {@code Object}. */
  static Type[] implicitUpperBounds(WildcardType wildcard) {
    Type[] bounds = wildcard.getUpperBounds();
    return bounds.length == 0 ? new Type[] {Object.class} : bounds;
  }

  /**
   * The class a type erases to when it names exactly one: itself for a class, the raw class of a
   * parameterized type, an array of its component's for a generic array; {@code null} for a type
   * variable, a wildcard or an array of either.
   */
  private static Class<?> rawClassOf(Type type) {
    return switch (type) {
      case Class<?> clazz -> clazz;
      case ParameterizedType parameterized -> rawClassOf(parameterized.getRawType());
      case GenericArrayType array -> {
        Class<?> component = rawClassOf(array.getGenericComponentType());
        yield component == null ? null : component.arrayType();
      }
      default -> null;
    };
  }

  /**
   * Hashes the captured type structurally rather than delegating to the {@link Type}
   * implementation's own {@code hashCode}.
   *
   * <p>A reference can hold a type from any number of implementations: one reflected by the JDK,
   * one built by this library, one built by another library. Those implementations agree on
   * equality but not on hashing, so delegating would leave two equal references hashing differently
   * — and unable to find each other in a hash-based collection.
   *
   * @return a hash derived from the structure of the captured type
   */
  @Override
  public int hashCode() {
    return hash(type);
  }

  private static int hash(Type type) {
    return switch (type) {
      case null -> 0;
      case Class<?> clazz -> clazz.hashCode();
      case ParameterizedType parameterized ->
          Objects.hash(
              hash(parameterized.getRawType()),
              hash(parameterized.getOwnerType()),
              hashAll(parameterized.getActualTypeArguments()));
      case GenericArrayType array -> Objects.hash(hash(array.getGenericComponentType()), 1);
      // An empty upper-bound array means `? extends Object`, and equality reads it that way.
      // Hashing has to agree, or two equal references hash apart.
      case WildcardType wildcard ->
          Objects.hash(hashAll(implicitUpperBounds(wildcard)), hashAll(wildcard.getLowerBounds()));
      case TypeVariable<?> variable ->
          Objects.hash(variable.getName(), variable.getGenericDeclaration());
      default -> type.getTypeName().hashCode();
    };
  }

  private static int hashAll(Type[] types) {
    return Arrays.hashCode(Arrays.stream(types).mapToInt(TypeRef::hash).toArray());
  }

  @Override
  public String toString() {
    return "TypeRef<" + type.getTypeName() + ">";
  }
}
