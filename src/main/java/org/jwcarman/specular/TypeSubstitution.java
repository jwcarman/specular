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
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.lang.reflect.TypeVariable;
import java.lang.reflect.WildcardType;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.apache.commons.lang3.reflect.TypeUtils;

/**
 * Replaces type variables with the types bound to them, throughout a type.
 *
 * <p>This exists because Commons Lang's {@code TypeUtils.unrollVariables} is not a substitution
 * function: it does not descend into a {@link GenericArrayType}, it discards the bounds of a
 * wildcard whose variable it cannot resolve, and it does not rewrite an owner type. Every one of
 * those left a variable sitting in a type that claimed to be resolved.
 *
 * <p>The rules here are the ones the language specifies: every variable is replaced by what it is
 * bound to, all at once, and a variable with no binding stays exactly as it was rather than
 * vanishing. A bound value is never substituted again: {@code {A -> B, B -> A}} swaps the two, and
 * {@code A -> List<A>} gives {@code List<A>}. Every other shape is rebuilt from its substituted
 * parts.
 */
final class TypeSubstitution {

  private TypeSubstitution() {}

  /**
   * Substitutes {@code bindings} throughout {@code type}.
   *
   * @param type the type to rewrite
   * @param bindings the variables to replace and what to replace them with
   * @return the rewritten type, or {@code type} itself when nothing in it is bound
   */
  static Type substitute(Type type, Map<TypeVariable<?>, Type> bindings) {
    return switch (type) {
      // An unbound variable stays as it is: it is still an honest part of the type.
      case TypeVariable<?> variable -> bindings.getOrDefault(variable, variable);
      case ParameterizedType parameterized -> substituteParameterized(parameterized, bindings);
      case GenericArrayType array -> substituteArray(array, bindings);
      case WildcardType wildcard -> substituteWildcard(wildcard, bindings);
      case null, default -> type;
    };
  }

  private static Type substituteParameterized(
      ParameterizedType parameterized, Map<TypeVariable<?>, Type> bindings) {
    Type[] arguments = parameterized.getActualTypeArguments();
    Type[] substituted = new Type[arguments.length];
    for (int i = 0; i < arguments.length; i++) {
      substituted[i] = substitute(arguments[i], bindings);
    }
    Type owner = substitute(parameterized.getOwnerType(), bindings);
    return new SyntheticParameterizedType(
        owner, (Class<?>) parameterized.getRawType(), substituted);
  }

  private static Type substituteArray(GenericArrayType array, Map<TypeVariable<?>, Type> bindings) {
    Type component = substitute(array.getGenericComponentType(), bindings);
    // There is no array of a wildcard. Widen to an array of its upper bound, the most a reader of
    // the array's elements can rely on: E[] with E := ? extends Number becomes Number[].
    if (component instanceof WildcardType wildcard) {
      component = TypeUtils.getImplicitUpperBounds(wildcard)[0];
    }
    // An array of a non-generic type is a Class in the JDK's model; match that so a substituted
    // array equals the same array captured from source.
    return component instanceof Class<?> clazz
        ? clazz.arrayType()
        : new SyntheticGenericArrayType(component);
  }

  private static Type substituteWildcard(
      WildcardType wildcard, Map<TypeVariable<?>, Type> bindings) {
    return new SyntheticWildcardType(
        substituteBounds(wildcard.getUpperBounds(), bindings, true),
        substituteBounds(wildcard.getLowerBounds(), bindings, false));
  }

  /**
   * Substitutes a wildcard's bounds, flattening any bound that becomes a wildcard itself.
   *
   * <p>{@code ? extends (? super Integer)} is not a legal type. A nested wildcard contributes its
   * own bounds in the same position — which, because {@link SyntheticWildcardType} normalises an
   * absent upper bound to {@code Object}, widens such a case to plain {@code ?} rather than
   * inventing a bound that was never there.
   *
   * @param upper whether these are the upper bounds, which decides which side of a nested wildcard
   *     is the honest contribution
   */
  private static Type[] substituteBounds(
      Type[] types, Map<TypeVariable<?>, Type> bindings, boolean upper) {
    List<Type> substituted = new ArrayList<>(types.length);
    for (Type type : types) {
      Type result = substitute(type, bindings);
      if (result instanceof WildcardType nested) {
        // Keep every bound, not just the first: `? extends Number & Comparable` has two.
        substituted.addAll(List.of(upper ? nested.getUpperBounds() : nested.getLowerBounds()));
      } else {
        substituted.add(result);
      }
    }
    return substituted.toArray(Type[]::new);
  }
}
