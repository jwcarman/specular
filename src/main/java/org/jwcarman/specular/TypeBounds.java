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

import java.io.Serializable;
import java.lang.reflect.GenericArrayType;
import java.lang.reflect.Modifier;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.lang.reflect.TypeVariable;
import java.lang.reflect.WildcardType;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Whether a parameterized type is well-formed (JLS §4.5): each argument within its parameter's
 * bound, judged the way the compiler judges it.
 *
 * <p>Subtyping here is the strict relation of JLS §4.10, not assignment: a raw type is not a
 * subtype of a parameterization of its class, since that needs an unchecked conversion. Each bound
 * is substituted with the arguments as written, as javac does: {@code SupB<?, String>} for {@code
 * SupB<A, B extends Comparable<A>>} is fine, since {@code String} is a {@code Comparable<?>}, while
 * {@code Pair<?, String>} for {@code Pair<A, B extends A>} is not — nothing is known to lie under
 * an unknown {@code A}. A wildcard argument {@code ? super L} needs {@code L} within the bound, and
 * {@code ? extends U} needs {@code U} castable to it.
 *
 * <p>Where a question depends on a type variable that is still free, the answer is "fits": the
 * variable may yet be bound to something that does, and only the caller knows.
 */
final class TypeBounds {

  private TypeBounds() {}

  /**
   * Checks {@code raw} applied to {@code arguments}.
   *
   * @throws IllegalArgumentException naming the first argument outside its bound
   */
  static void check(Class<?> raw, Type[] arguments) {
    TypeVariable<?>[] variables = raw.getTypeParameters();
    Map<TypeVariable<?>, Type> declared = new HashMap<>();
    for (int i = 0; i < variables.length; i++) {
      declared.put(variables[i], arguments[i]);
    }
    Map<TypeVariable<?>, Type> linked = link(variables, arguments, declared);
    for (int i = 0; i < variables.length; i++) {
      Type argument = arguments[i];
      for (Type bound : variables[i].getBounds()) {
        if (!fits(argument, bound, declared, linked)) {
          throw new IllegalArgumentException(
              argument.getTypeName()
                  + " is not within the bound of "
                  + variables[i].getName()
                  + ": "
                  + asWritten(bound, declared).getTypeName());
        }
      }
    }
  }

  /**
   * The arguments as javac sees them when a bound is a bare variable: a wildcard with no upper
   * bound of its own, a {@code ?} or a {@code ? super L}, is known to lie under the bound of the
   * parameter it fills. In {@code Chain<Number, ?, ? extends Number>}, that {@code ?} is at most
   * {@code Number}.
   */
  private static Map<TypeVariable<?>, Type> link(
      TypeVariable<?>[] variables, Type[] arguments, Map<TypeVariable<?>, Type> declared) {
    Map<TypeVariable<?>, Type> linked = new HashMap<>(declared);
    for (int i = 0; i < variables.length; i++) {
      if (arguments[i] instanceof WildcardType wildcard
          && Object.class.equals(wildcard.getUpperBounds()[0])) {
        linked.put(
            variables[i],
            new SyntheticWildcardType(
                asWritten(variables[i].getBounds(), declared), wildcard.getLowerBounds()));
      }
    }
    return linked;
  }

  /**
   * Checks that {@code argument} lies within {@code variable}'s bounds, with {@code bindings}
   * standing for the variables a bound may name.
   *
   * @throws IllegalArgumentException if it does not
   */
  static void checkVariable(
      TypeVariable<?> variable, Type argument, Map<TypeVariable<?>, Type> bindings) {
    for (Type bound : variable.getBounds()) {
      if (!fits(argument, bound, bindings, bindings)) {
        throw new IllegalArgumentException(
            argument.getTypeName()
                + " is not within the bound of "
                + variable.getName()
                + ": "
                + asWritten(bound, bindings).getTypeName());
      }
    }
  }

  /**
   * javac's {@code checkExtends}: the bound is substituted with the arguments as written, wildcards
   * included. An argument must be a subtype of it; {@code ? super L} needs {@code L} to be; {@code
   * ? extends U} needs {@code U} to be castable to it.
   */
  private static boolean fits(
      Type argument,
      Type bound,
      Map<TypeVariable<?>, Type> declared,
      Map<TypeVariable<?>, Type> linked) {
    // Only a bound that is the bare variable a wildcard fills reads that wildcard as linked to its
    // parameter; inside a type argument, javac's containment takes the wildcard as written.
    Type required =
        bound instanceof TypeVariable<?> variable && linked.get(variable) instanceof WildcardType
            ? linked.get(variable)
            : asWritten(bound, declared);
    if (hasFreeVariables(argument) || hasFreeVariables(required)) {
      return true;
    }
    return argument instanceof WildcardType wildcard
        ? wildcardFits(wildcard, required)
        : isSubtype(argument, required);
  }

  /**
   * A wildcard argument against its substituted bound: {@code ? super L} needs {@code L} within it,
   * {@code ? extends U} needs {@code U} castable to it.
   */
  private static boolean wildcardFits(WildcardType wildcard, Type required) {
    if (wildcard.getLowerBounds().length > 0) {
      return isSubtype(wildcard.getLowerBounds()[0], required);
    }
    Type upper = wildcard.getUpperBounds()[0];
    if (Object.class.equals(upper)) {
      return true;
    }
    if (conflicting(upper, required)) {
      return false;
    }
    if (required instanceof WildcardType bounded) {
      // A bound that is itself a wildcard: javac asks that its upper bound lie under U, or, for
      // `? super L`, that U be castable to L.
      return bounded.getLowerBounds().length > 0
          ? castable(upper, bounded.getLowerBounds()[0])
          : isSubtype(wildUpperBounds(bounded).get(0), upper);
    }
    return castable(upper, required);
  }

  /**
   * Whether capturing {@code ? extends upper} against {@code bound} would ask for two different
   * parameterizations of one class at once, {@code Comparable<String> & Comparable<? super T>}: a
   * type no class can have (JLS §8.1.5).
   */
  private static boolean conflicting(Type upper, Type bound) {
    if (!(upper instanceof ParameterizedType mine
        && bound instanceof ParameterizedType theirs
        && mine.getRawType().equals(theirs.getRawType()))) {
      return false;
    }
    Type[] x = mine.getActualTypeArguments();
    Type[] y = theirs.getActualTypeArguments();
    for (int i = 0; i < x.length; i++) {
      // Here `? super (? extends X)` admits only what lies above X.
      Type other =
          y[i] instanceof WildcardType wildcard
                  && wildcard.getLowerBounds().length > 0
                  && wildcard.getLowerBounds()[0] instanceof WildcardType nested
              ? new SyntheticWildcardType(
                  new Type[] {Object.class}, new Type[] {wildUpperBounds(nested).get(0)})
              : y[i];
      if (distinctArguments(x[i], other)) {
        return true;
      }
    }
    return false;
  }

  /**
   * Substitutes {@code bindings} into a bound the way javac does for this check: a wildcard bound
   * replaced by a wildcard argument keeps it whole, {@code ? super (? extends X)}, rather than
   * flattening it as resolution does.
   */
  private static Type asWritten(Type type, Map<TypeVariable<?>, Type> bindings) {
    if (type instanceof WildcardType wildcard) {
      return new SyntheticWildcardType(
          asWritten(wildcard.getUpperBounds(), bindings),
          asWritten(wildcard.getLowerBounds(), bindings));
    }
    if (type instanceof ParameterizedType parameterized) {
      Type owner = parameterized.getOwnerType();
      return new SyntheticParameterizedType(
          owner == null ? null : asWritten(owner, bindings),
          (Class<?>) parameterized.getRawType(),
          asWritten(parameterized.getActualTypeArguments(), bindings));
    }
    return TypeSubstitution.substitute(type, bindings);
  }

  private static Type[] asWritten(Type[] types, Map<TypeVariable<?>, Type> bindings) {
    Type[] result = new Type[types.length];
    for (int i = 0; i < types.length; i++) {
      result[i] = asWritten(types[i], bindings);
    }
    return result;
  }

  /**
   * Subtyping where the supertype may itself be a wildcard, as a bound substituted with a wildcard
   * argument is: only a type under its lower bound is known to be under it.
   */
  private static boolean isSubtype(Type s, Type t) {
    if (t instanceof WildcardType wildcard) {
      return wildcard.getLowerBounds().length > 0
          && new Subtyping().isSubtype(s, wildcard.getLowerBounds()[0]);
    }
    return new Subtyping().isSubtype(s, t);
  }

  /**
   * Capture conversion (JLS §5.1.10): each wildcard argument becomes a fresh {@link Capture} whose
   * bounds combine the wildcard's with the parameter's declared bound.
   */
  private static Map<TypeVariable<?>, Type> capture(TypeVariable<?>[] variables, Type[] arguments) {
    Map<TypeVariable<?>, Type> bindings = new HashMap<>();
    List<Capture> fresh = new ArrayList<>();
    List<TypeVariable<?>> freshFor = new ArrayList<>();
    for (int i = 0; i < variables.length; i++) {
      if (arguments[i] instanceof WildcardType wildcard) {
        Capture capture = new Capture(wildcard);
        bindings.put(variables[i], capture);
        fresh.add(capture);
        freshFor.add(variables[i]);
      } else {
        bindings.put(variables[i], arguments[i]);
      }
    }
    for (int i = 0; i < fresh.size(); i++) {
      for (Type bound : freshFor.get(i).getBounds()) {
        if (!Object.class.equals(bound)) {
          fresh.get(i).upper.add(TypeSubstitution.substitute(bound, bindings));
        }
      }
    }
    return bindings;
  }

  /** Whether {@code type} names a type variable anywhere — one nothing has bound yet. */
  static boolean hasFreeVariables(Type type) {
    if (type instanceof TypeVariable<?>) {
      return true;
    }
    return switch (type) {
      case ParameterizedType parameterized ->
          Arrays.stream(parameterized.getActualTypeArguments())
                  .anyMatch(TypeBounds::hasFreeVariables)
              || (parameterized.getOwnerType() != null
                  && hasFreeVariables(parameterized.getOwnerType()));
      case GenericArrayType array -> hasFreeVariables(array.getGenericComponentType());
      case WildcardType wildcard ->
          Arrays.stream(wildcard.getUpperBounds()).anyMatch(TypeBounds::hasFreeVariables)
              || Arrays.stream(wildcard.getLowerBounds()).anyMatch(TypeBounds::hasFreeVariables);
      case null, default -> false;
    };
  }

  // --------------------------------------------------------------------------------------------
  // Castability (JLS §5.5), as far as it decides a wildcard bound
  // --------------------------------------------------------------------------------------------

  /**
   * Whether a value of type {@code from} could be cast to {@code to}: their classes are related, or
   * an interface meets a class that is not final, and no type argument they share provably differs.
   */
  static boolean castable(Type from, Type to) {
    if (hasFreeVariables(from) || hasFreeVariables(to)) {
      return true;
    }
    Class<?> a = erasure(from);
    Class<?> b = erasure(to);
    if (a.isArray() || b.isArray()) {
      return castableArrays(a, b);
    }
    if (b.isAssignableFrom(a)) {
      return !provablyDistinct(from, to);
    }
    if (a.isAssignableFrom(b)) {
      return !provablyDistinct(to, from);
    }
    if (a.isInterface() && b.isInterface()) {
      return true;
    }
    if (a.isInterface()) {
      return !Modifier.isFinal(b.getModifiers());
    }
    if (b.isInterface()) {
      return !Modifier.isFinal(a.getModifiers());
    }
    return false;
  }

  private static boolean castableArrays(Class<?> a, Class<?> b) {
    if (a.isArray() && b.isArray()) {
      Class<?> ac = a.getComponentType();
      Class<?> bc = b.getComponentType();
      return ac.isPrimitive() || bc.isPrimitive() ? ac.equals(bc) : castable(ac, bc);
    }
    Class<?> other = a.isArray() ? b : a;
    return Object.class.equals(other)
        || Cloneable.class.equals(other)
        || Serializable.class.equals(other);
  }

  /**
   * Whether {@code sub}, projected onto {@code sup}'s class, has a concrete type argument that
   * differs from {@code sup}'s at the same position.
   */
  private static boolean provablyDistinct(Type sub, Type sup) {
    if (!(sup instanceof ParameterizedType target)) {
      return false;
    }
    Optional<Map<TypeVariable<?>, Type>> projected =
        TypeBindings.of(sub, (Class<?>) target.getRawType());
    if (projected.isEmpty()) {
      return false;
    }
    TypeVariable<?>[] variables = ((Class<?>) target.getRawType()).getTypeParameters();
    Type[] arguments = target.getActualTypeArguments();
    for (int i = 0; i < variables.length; i++) {
      Type mine = projected.get().get(variables[i]);
      if (mine != null && distinctArguments(mine, arguments[i])) {
        return true;
      }
    }
    return false;
  }

  /**
   * Whether two type arguments provably differ (JLS §4.5): two types that are not the same, or a
   * type outside what a wildcard admits. Two wildcards may always overlap.
   */
  private static boolean distinctArguments(Type a, Type b) {
    if (hasFreeVariables(a) || hasFreeVariables(b)) {
      return false;
    }
    if (a instanceof WildcardType && b instanceof WildcardType) {
      return false;
    }
    if (a instanceof WildcardType wildcard) {
      return outside(b, wildcard);
    }
    if (b instanceof WildcardType wildcard) {
      return outside(a, wildcard);
    }
    return !TypeRef.of(a).equals(TypeRef.of(b));
  }

  private static boolean outside(Type type, WildcardType wildcard) {
    if (wildcard.getLowerBounds().length > 0) {
      // javac's wildLowerBound: `? super (? extends X)` has no lower bound, and admits anything.
      Type lower = lowerBound(wildcard);
      return lower != null && !isSubtype(lower, type);
    }
    return !castable(type, wildcard.getUpperBounds()[0]);
  }

  private static Class<?> erasure(Type type) {
    return TypeRef.of(type).erasure();
  }

  // --------------------------------------------------------------------------------------------
  // Subtyping (JLS §4.10), strict: no unchecked conversion
  // --------------------------------------------------------------------------------------------

  /** One subtyping question, with the pairs already under consideration to cut cycles. */
  private static final class Subtyping {

    private final Set<List<Object>> assumed = new HashSet<>();

    boolean isSubtype(Type s, Type t) {
      if (same(s, t)) {
        return true;
      }
      // A question that comes round again is assumed to hold; any real failure shows elsewhere.
      if (!assumed.add(List.of(s, t))) {
        return true;
      }
      if (t instanceof Capture capture) {
        return capture.lower != null && isSubtype(s, capture.lower) || viaBounds(s, t);
      }
      if (s instanceof WildcardType) {
        return false;
      }
      // Free variables never get this far: fits() answers for them before asking.
      return s instanceof Capture capture
          ? anyUpper(capture.upperBounds(), t)
          : isSubtypeOfTarget(s, t);
    }

    private boolean viaBounds(Type s, Type t) {
      return s instanceof Capture capture && anyUpper(capture.upperBounds(), t);
    }

    private boolean anyUpper(List<Type> bounds, Type t) {
      for (Type bound : bounds) {
        if (isSubtype(bound, t)) {
          return true;
        }
      }
      return bounds.isEmpty() && Object.class.equals(t);
    }

    /** {@code s} is a class, a parameterized type or an array. */
    private boolean isSubtypeOfTarget(Type s, Type t) {
      return switch (t) {
        case Class<?> target when target.isArray() ->
            isSubtypeOfArray(s, target.getComponentType());
        case Class<?> target -> target.isAssignableFrom(erasure(s)) && !target.isPrimitive();
        case GenericArrayType target -> isSubtypeOfArray(s, target.getGenericComponentType());
        case ParameterizedType target -> isSubtypeOfParameterized(s, target);
        default -> false;
      };
    }

    private boolean isSubtypeOfArray(Type s, Type targetComponent) {
      Type component =
          switch (s) {
            case Class<?> array when array.isArray() -> array.getComponentType();
            case GenericArrayType array -> array.getGenericComponentType();
            default -> null;
          };
      if (component == null) {
        return false;
      }
      if (component instanceof Class<?> c && c.isPrimitive()
          || targetComponent instanceof Class<?> tc && tc.isPrimitive()) {
        return component.equals(targetComponent);
      }
      return isSubtype(component, targetComponent);
    }

    private boolean isSubtypeOfParameterized(Type s, ParameterizedType t) {
      Class<?> raw = (Class<?>) t.getRawType();
      Type source = s instanceof ParameterizedType parameterized ? capture(parameterized) : s;
      Optional<Map<TypeVariable<?>, Type>> projected = TypeBindings.of(source, raw);
      if (projected.isEmpty()) {
        return false;
      }
      for (ParameterizedType level = t;
          level != null;
          level = level.getOwnerType() instanceof ParameterizedType owner ? owner : null) {
        TypeVariable<?>[] variables = ((Class<?>) level.getRawType()).getTypeParameters();
        Type[] arguments = level.getActualTypeArguments();
        for (int i = 0; i < variables.length; i++) {
          Type mine = projected.get().get(variables[i]);
          // Missing means s reaches t only through a raw type: an unchecked conversion.
          if (mine == null || !contains(arguments[i], mine)) {
            return false;
          }
        }
      }
      return true;
    }

    private ParameterizedType capture(ParameterizedType parameterized) {
      Type[] arguments = parameterized.getActualTypeArguments();
      if (Arrays.stream(arguments).noneMatch(WildcardType.class::isInstance)) {
        return parameterized;
      }
      Class<?> raw = (Class<?>) parameterized.getRawType();
      Map<TypeVariable<?>, Type> bindings = TypeBounds.capture(raw.getTypeParameters(), arguments);
      Type[] captured = new Type[arguments.length];
      for (int i = 0; i < arguments.length; i++) {
        captured[i] = bindings.get(raw.getTypeParameters()[i]);
      }
      return new SyntheticParameterizedType(parameterized.getOwnerType(), raw, captured);
    }

    /** Type argument containment (JLS §4.5.1). */
    private boolean contains(Type outer, Type inner) {
      Type candidate = inner instanceof WildcardType wildcard ? new Capture(wildcard) : inner;
      if (outer instanceof WildcardType wildcard) {
        for (Type upper : wildUpperBounds(wildcard)) {
          if (!isSubtype(candidate, upper)) {
            return false;
          }
        }
        Type lower = lowerBound(wildcard);
        return lower == null || isSubtype(lower, candidate);
      }
      return same(outer, inner);
    }

    private static boolean same(Type a, Type b) {
      if (a instanceof Capture || b instanceof Capture) {
        return a == b;
      }
      if (a.equals(b)) {
        return true;
      }
      if (containsCapture(a) || containsCapture(b)) {
        return sameStructure(a, b);
      }
      return TypeRef.of(a).equals(TypeRef.of(b));
    }

    private static boolean sameStructure(Type a, Type b) {
      if (a instanceof ParameterizedType pa && b instanceof ParameterizedType pb) {
        Type[] x = pa.getActualTypeArguments();
        Type[] y = pb.getActualTypeArguments();
        if (!pa.getRawType().equals(pb.getRawType()) || x.length != y.length) {
          return false;
        }
        for (int i = 0; i < x.length; i++) {
          if (!same(x[i], y[i])) {
            return false;
          }
        }
        return true;
      }
      if (a instanceof GenericArrayType ga && b instanceof GenericArrayType gb) {
        return same(ga.getGenericComponentType(), gb.getGenericComponentType());
      }
      return false;
    }

    private static boolean containsCapture(Type type) {
      if (type instanceof Capture) {
        return true;
      }
      return switch (type) {
        case ParameterizedType parameterized ->
            Arrays.stream(parameterized.getActualTypeArguments())
                .anyMatch(Subtyping::containsCapture);
        case GenericArrayType array -> containsCapture(array.getGenericComponentType());
        case null, default -> false;
      };
    }
  }

  /**
   * A wildcard's upper bounds, seeing through a bound that is itself a wildcard, as javac's {@code
   * wildUpperBound} does: {@code ? extends (? super Integer)} admits anything.
   */
  private static List<Type> wildUpperBounds(WildcardType wildcard) {
    List<Type> bounds = new ArrayList<>();
    for (Type bound : wildcard.getUpperBounds()) {
      if (bound instanceof WildcardType nested) {
        bounds.addAll(wildUpperBounds(nested));
      } else {
        bounds.add(bound);
      }
    }
    return bounds;
  }

  /** A wildcard's lower bound, seeing through a nested wildcard; {@code null} for none. */
  private static Type lowerBound(WildcardType wildcard) {
    if (wildcard.getLowerBounds().length == 0) {
      return null;
    }
    Type bound = wildcard.getLowerBounds()[0];
    return bound instanceof WildcardType nested ? lowerBound(nested) : bound;
  }

  /**
   * A fresh type variable standing for one wildcard argument (JLS §5.1.10): every type it could be
   * lies under its upper bounds and above its lower bound, and it is the same type only as itself.
   */
  static final class Capture implements Type {

    private final List<Type> upper = new ArrayList<>();
    private final Type lower;

    Capture(WildcardType wildcard) {
      for (Type bound : wildUpperBounds(wildcard)) {
        if (!Object.class.equals(bound)) {
          upper.add(bound);
        }
      }
      this.lower = lowerBound(wildcard);
    }

    List<Type> upperBounds() {
      return upper;
    }
  }
}
