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
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Works out what a type binds a class's type variables to, one level of the hierarchy at a time.
 *
 * <p>Commons Lang's {@code TypeUtils.getTypeArguments} returns one flat map for the whole walk, in
 * which a value may name a variable that is also a key. Telling apart a variable the walk has yet
 * to resolve from one the context itself supplied is then impossible: in {@code Pair<B, A>} the
 * context hands {@code Pair}'s own variables back as answers. Here each level's supertype is
 * substituted with the bindings of the level below, once, so every value in the result is final.
 *
 * <p>A raw type binds nothing, and its supertypes are raw too (JLS §4.8): from a raw type on, the
 * walk erases rather than let the raw class's own variables flow upward as if they were answers.
 * That covers a raw type held as such — {@code ArrayList} — and one a class declares as its
 * supertype — {@code extends ArrayList}. {@link #ofDeclaration} reads a class literal the other
 * way, as its own generic declaration.
 */
final class TypeBindings {

  /** Every array type is a subtype of these, whatever its component (JLS §4.10.3). */
  private static final Set<Class<?>> ARRAY_SUPERTYPES =
      Set.of(Object.class, Cloneable.class, Serializable.class);

  private TypeBindings() {}

  /**
   * The bindings {@code context} supplies for {@code target}'s variables, and for those of the
   * classes enclosing {@code target}.
   *
   * @return the bindings, with a variable missing when {@code context} leaves it unbound (a raw
   *     type), or empty when {@code context} is not a subtype of {@code target}
   */
  static Optional<Map<TypeVariable<?>, Type>> of(Type context, Class<?> target) {
    return switch (context) {
      case Class<?> array when array.isArray() -> ofArray(array.getComponentType(), target);
      case Class<?> raw -> walk(raw, Map.of(), isRaw(raw), target);
      case ParameterizedType parameterized ->
          walk((Class<?>) parameterized.getRawType(), direct(parameterized), false, target);
      case GenericArrayType array -> ofArray(array.getGenericComponentType(), target);
      case TypeVariable<?> variable -> firstOf(variable.getBounds(), target);
      case WildcardType wildcard -> firstOf(wildcard.getUpperBounds(), target);
      default -> Optional.empty();
    };
  }

  /**
   * The bindings {@code declared}'s own generic declaration supplies for {@code target}'s
   * variables: {@code Sub.class} for {@code Sub<X> extends Base<X>} binds {@code Base}'s variable
   * to {@code X}. This is how a class literal reads as the context a member is resolved against.
   *
   * @return the bindings, or empty when {@code declared} is not a subtype of {@code target}
   */
  static Optional<Map<TypeVariable<?>, Type>> ofDeclaration(Class<?> declared, Class<?> target) {
    return walk(declared, Map.of(), false, target);
  }

  /** An array binds no variables; the only question is whether it reaches {@code target}. */
  private static Optional<Map<TypeVariable<?>, Type>> ofArray(Type component, Class<?> target) {
    if (target.isArray()) {
      return of(component, target.getComponentType()).map(found -> Map.of());
    }
    return ARRAY_SUPERTYPES.contains(target) ? Optional.of(Map.of()) : Optional.empty();
  }

  /**
   * Whether a class, written without arguments, names a raw type: a generic class, or an inner
   * class of one. A non-generic class — an anonymous one created in generic code included — is not
   * raw.
   */
  private static boolean isRaw(Class<?> raw) {
    if (raw.getTypeParameters().length > 0) {
      return true;
    }
    return raw.isMemberClass()
        && !Modifier.isStatic(raw.getModifiers())
        && isRaw(raw.getDeclaringClass());
  }

  private static Optional<Map<TypeVariable<?>, Type>> firstOf(Type[] bounds, Class<?> target) {
    for (Type bound : bounds) {
      Optional<Map<TypeVariable<?>, Type>> found = of(bound, target);
      if (found.isPresent()) {
        return found;
      }
    }
    return Optional.empty();
  }

  /** What a parameterized type binds directly: its own arguments, and those of its owners. */
  private static Map<TypeVariable<?>, Type> direct(ParameterizedType parameterized) {
    Map<TypeVariable<?>, Type> bindings = new HashMap<>();
    if (parameterized.getOwnerType() instanceof ParameterizedType owner) {
      bindings.putAll(direct(owner));
    }
    TypeVariable<?>[] variables = ((Class<?>) parameterized.getRawType()).getTypeParameters();
    Type[] arguments = parameterized.getActualTypeArguments();
    for (int i = 0; i < variables.length && i < arguments.length; i++) {
      bindings.put(variables[i], arguments[i]);
    }
    return bindings;
  }

  private static Optional<Map<TypeVariable<?>, Type>> walk(
      Class<?> raw, Map<TypeVariable<?>, Type> bindings, boolean erase, Class<?> target) {
    if (raw.equals(target)) {
      return Optional.of(bindings);
    }
    for (Type supertype : supertypes(raw)) {
      if (target.isAssignableFrom(rawClassOf(supertype))) {
        if (erase || supertype instanceof Class<?> declaredRaw && isRaw(declaredRaw)) {
          return walk(rawClassOf(supertype), Map.of(), true, target);
        }
        return of(TypeSubstitution.substitute(supertype, bindings), target);
      }
    }
    // An interface has no superclass, yet every interface type is a subtype of Object.
    return Object.class.equals(target) && !raw.isPrimitive()
        ? Optional.of(Map.of())
        : Optional.empty();
  }

  private static List<Type> supertypes(Class<?> raw) {
    List<Type> supertypes = new ArrayList<>();
    if (raw.getGenericSuperclass() != null) {
      supertypes.add(raw.getGenericSuperclass());
    }
    supertypes.addAll(List.of(raw.getGenericInterfaces()));
    return supertypes;
  }

  /** A declared supertype is always a class or a parameterized class. */
  private static Class<?> rawClassOf(Type supertype) {
    return supertype instanceof ParameterizedType parameterized
        ? (Class<?>) parameterized.getRawType()
        : (Class<?>) supertype;
  }
}
