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

import java.lang.reflect.GenericArrayType;
import java.lang.reflect.Modifier;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.lang.reflect.TypeVariable;
import java.lang.reflect.WildcardType;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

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
      return new SyntheticParameterizedType(
          asWritten(parameterized.getOwnerType(), bindings),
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
          && Subtyping.STRICT.isSubtype(s, wildcard.getLowerBounds()[0]);
    }
    return Subtyping.STRICT.isSubtype(s, t);
  }

  /**
   * Whether a value of reference type {@code s} can be assigned to {@code t}: subtyping, or an
   * unchecked conversion from a raw type. A wildcard {@code s} stands for whatever it captures; a
   * wildcard {@code t} accepts whatever lies within its bounds.
   */
  static boolean isAssignableReference(Type s, Type t) {
    Type source = s instanceof WildcardType wildcard ? new Capture(wildcard) : s;
    if (t instanceof WildcardType wildcard) {
      return Subtyping.STRICT.contains(wildcard, source);
    }
    return Subtyping.UNCHECKED.isSubtype(source, t);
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
        fresh.get(i).upper.add(TypeSubstitution.substitute(bound, bindings));
      }
    }
    return bindings;
  }

  /** Whether {@code type} names a type variable anywhere — one nothing has bound yet. */
  static boolean hasFreeVariables(Type type) {
    return !TypeRef.of(type).unresolvedVariables().isEmpty();
  }

  // --------------------------------------------------------------------------------------------
  // Castability (JLS §5.5), as far as it decides a wildcard bound
  // --------------------------------------------------------------------------------------------

  /**
   * Whether a value of type {@code from} could be cast to {@code to}: their classes are related, or
   * an interface meets a class that is not final, and no type argument they share provably differs.
   */
  static boolean castable(Type from, Type to) {
    Class<?> a = erasure(from);
    Class<?> b = erasure(to);
    // An array meets a lone class through the rules below: arrays are final, and every array is an
    // Object, a Cloneable and a Serializable. Two arrays meet through their components.
    if (a.isArray() && b.isArray()) {
      // A primitive component is final and assignable only to itself, which castable() sees.
      return castable(a.getComponentType(), b.getComponentType());
    }
    if (b.isAssignableFrom(a)) {
      return !provablyDistinct(from, to);
    }
    if (a.isAssignableFrom(b)) {
      return !provablyDistinct(to, from);
    }
    if (a.isInterface()) {
      return !Modifier.isFinal(b.getModifiers());
    }
    if (b.isInterface()) {
      return !Modifier.isFinal(a.getModifiers());
    }
    return false;
  }

  /**
   * Whether {@code sub}, projected onto {@code sup}'s class, has a concrete type argument that
   * differs from {@code sup}'s at the same position.
   */
  private static boolean provablyDistinct(Type sub, Type sup) {
    if (!(sup instanceof ParameterizedType target)) {
      return false;
    }
    // castable() asks only once the erasures are related, so the projection always exists.
    Map<TypeVariable<?>, Type> projected =
        TypeBindings.of(sub, (Class<?>) target.getRawType()).orElse(Map.of());
    for (ParameterizedType level : levels(target)) {
      TypeVariable<?>[] variables = ((Class<?>) level.getRawType()).getTypeParameters();
      Type[] arguments = level.getActualTypeArguments();
      for (int i = 0; i < variables.length; i++) {
        Type mine = projected.get(variables[i]);
        if (mine != null && distinctArguments(mine, arguments[i])) {
          return true;
        }
      }
    }
    return false;
  }

  /** A parameterized type and each parameterized owner around it, innermost first. */
  private static List<ParameterizedType> levels(ParameterizedType type) {
    List<ParameterizedType> levels = new ArrayList<>();
    Type level = type;
    while (level instanceof ParameterizedType parameterized) {
      levels.add(parameterized);
      level = parameterized.getOwnerType();
    }
    return levels;
  }

  /**
   * Whether two type arguments provably differ (JLS §4.5), as javac's {@code disjointType} decides:
   * two types that are not the same, a type outside what a wildcard admits, or two wildcards that
   * admit nothing in common.
   */
  private static boolean distinctArguments(Type a, Type b) {
    if (a instanceof WildcardType x && b instanceof WildcardType y) {
      return distinctWildcards(x, y);
    }
    if (a instanceof WildcardType wildcard) {
      return outside(b, wildcard);
    }
    if (b instanceof WildcardType wildcard) {
      return outside(a, wildcard);
    }
    return !TypeRef.sameType(a, b);
  }

  /**
   * Two wildcards share nothing when their upper bounds cannot be cast to each other, or when one's
   * lower bound lies outside the other's upper bound. Two lower bounds always meet at Object.
   */
  private static boolean distinctWildcards(WildcardType x, WildcardType y) {
    Type xLower = lowerBound(x);
    Type yLower = lowerBound(y);
    if (xLower == null && yLower == null) {
      return !castable(wildUpperBounds(x).get(0), wildUpperBounds(y).get(0));
    }
    if (xLower == null) {
      return !isSubtype(yLower, wildUpperBounds(x).get(0));
    }
    // When y has a lower bound too, its upper bound is Object, which xLower always lies under.
    return !isSubtype(xLower, wildUpperBounds(y).get(0));
  }

  private static boolean outside(Type type, WildcardType wildcard) {
    if (wildcard.getLowerBounds().length > 0) {
      // javac's wildLowerBound: `? super (? extends X)` has no lower bound, and admits anything.
      Type lower = lowerBound(wildcard);
      return lower != null && !isSubtype(lower, type);
    }
    return !isSubtype(type, wildUpperBounds(wildcard).get(0));
  }

  private static Class<?> erasure(Type type) {
    return TypeRef.of(type).erasure();
  }

  // --------------------------------------------------------------------------------------------
  // Subtyping (JLS §4.10)
  // --------------------------------------------------------------------------------------------

  /**
   * One subtyping question. Bound checks ask it strictly; assignment also allows an unchecked
   * conversion from a raw type, at the top level and through array components only: inside a type
   * argument, a raw type is just another type.
   */
  private static final class Subtyping {

    /** Holding no state, each mode is shared. */
    static final Subtyping STRICT = new Subtyping(false);

    static final Subtyping UNCHECKED = new Subtyping(true);

    private final boolean allowsUnchecked;

    private Subtyping(boolean allowsUnchecked) {
      this.allowsUnchecked = allowsUnchecked;
    }

    /*
     * Every step either moves into a smaller part of t, or trades a capture in s for its bound;
     * a capture's bounds name other captures only in the order the class declares its
     * variables, so the recursion always ends.
     */
    boolean isSubtype(Type s, Type t) {
      if (t instanceof Capture capture) {
        // A capture as the supertype: s lies under it when s lies under its lower bound.
        return capture.lower != null && isSubtype(s, capture.lower);
      }
      if (s instanceof Capture capture) {
        return anyUpper(capture.upperBounds(), t);
      }
      // A bound check meets no variable here: fits() answers for them before asking.
      if (s instanceof TypeVariable<?> variable) {
        return same(s, t) || anyUpper(List.of(variable.getBounds()), t);
      }
      // Only the variable itself, or something bounded by it, lies under a type variable.
      return !(t instanceof TypeVariable<?>) && isSubtypeOfTarget(s, t);
    }

    private boolean anyUpper(List<Type> bounds, Type t) {
      for (Type bound : bounds) {
        if (isSubtype(bound, t)) {
          return true;
        }
      }
      return false;
    }

    /** {@code s} is a class, a parameterized type or an array. */
    private boolean isSubtypeOfTarget(Type s, Type t) {
      // t is a class, a parameterized type or an array: captures are answered before this, a
      // wildcard bound is unwrapped by the caller, and free variables never get this far.
      if (t instanceof GenericArrayType target) {
        return isSubtypeOfArray(s, target.getGenericComponentType());
      }
      if (t instanceof ParameterizedType target) {
        return isSubtypeOfParameterized(s, target);
      }
      return ((Class<?>) t).isAssignableFrom(erasure(s));
    }

    private boolean isSubtypeOfArray(Type s, Type targetComponent) {
      Type component =
          s instanceof GenericArrayType array
              ? array.getGenericComponentType()
              : erasure(s).getComponentType();
      if (component == null) {
        return false;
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
          if (mine == null) {
            return allowsUnchecked;
          }
          if (!contains(arguments[i], mine)) {
            return false;
          }
        }
      }
      return true;
    }

    private ParameterizedType capture(ParameterizedType parameterized) {
      Type[] arguments = parameterized.getActualTypeArguments();
      Class<?> raw = (Class<?>) parameterized.getRawType();
      Map<TypeVariable<?>, Type> bindings = TypeBounds.capture(raw.getTypeParameters(), arguments);
      Type[] captured = new Type[arguments.length];
      for (int i = 0; i < arguments.length; i++) {
        captured[i] = bindings.get(raw.getTypeParameters()[i]);
      }
      return new SyntheticParameterizedType(parameterized.getOwnerType(), raw, captured);
    }

    /** Type argument containment (JLS §4.5.1), always strict. */
    private boolean contains(Type outer, Type inner) {
      // inner is never a wildcard: s was captured before it was projected, and a supertype as
      // declared has no wildcard arguments of its own.
      if (outer instanceof WildcardType wildcard) {
        for (Type upper : wildUpperBounds(wildcard)) {
          if (!STRICT.isSubtype(inner, upper)) {
            return false;
          }
        }
        Type lower = lowerBound(wildcard);
        return lower == null || STRICT.isSubtype(lower, inner);
      }
      return same(outer, inner);
    }

    /** Structural equality; a capture equals only itself. */
    private static boolean same(Type a, Type b) {
      return TypeRef.sameType(a, b);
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
      upper.addAll(wildUpperBounds(wildcard));
      this.lower = lowerBound(wildcard);
    }

    List<Type> upperBounds() {
      return upper;
    }
  }
}
