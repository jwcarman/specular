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
 * Works out what a type binds a class's type variables to, one level of the hierarchy at a time.
 *
 * <p>Commons Lang's {@code TypeUtils.getTypeArguments} returns one flat map for the whole walk, in
 * which a value may name a variable that is also a key. Telling apart a variable the walk has yet
 * to resolve from one the context itself supplied is then impossible: in {@code Pair<B, A>} the
 * context hands {@code Pair}'s own variables back as answers. Here each level's supertype is
 * substituted with the bindings of the level below, once, so every value in the result is final.
 */
final class TypeBindings {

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
      case Class<?> raw -> walk(raw, Map.of(), target);
      case ParameterizedType parameterized ->
          walk((Class<?>) parameterized.getRawType(), direct(parameterized), target);
      case TypeVariable<?> variable -> firstOf(variable.getBounds(), target);
      case WildcardType wildcard -> firstOf(wildcard.getUpperBounds(), target);
      default -> Optional.empty();
    };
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
      Class<?> raw, Map<TypeVariable<?>, Type> bindings, Class<?> target) {
    if (raw.equals(target)) {
      return Optional.of(bindings);
    }
    for (Type supertype : supertypes(raw)) {
      if (target.isAssignableFrom(rawClassOf(supertype))) {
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
