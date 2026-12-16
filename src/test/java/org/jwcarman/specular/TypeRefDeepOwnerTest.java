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

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/** An inner class reached through a non-generic inner class of a generic outer class. */
@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
class TypeRefDeepOwnerTest {

  static class Outer<T> {
    class Mid {
      class Inner<U> {}
    }
  }

  static class Sub extends Outer<String>.Mid.Inner<Integer> {
    Sub(Outer<String>.Mid mid) {
      mid.super();
    }
  }

  @Nested
  class Projecting_onto_the_inner_class {

    @Test
    void keeps_the_outer_class_arguments() {
      TypeRef<?> projected = TypeRef.of(Sub.class).supertype(Outer.Mid.Inner.class);

      assertThat(projected).isEqualTo(TypeRef.of(Sub.class.getGenericSuperclass()));
    }

    @Test
    void names_the_type_as_the_jdk_does() {
      TypeRef<?> projected = TypeRef.of(Sub.class).supertype(Outer.Mid.Inner.class);

      assertThat(projected.type().getTypeName())
          .isEqualTo(Sub.class.getGenericSuperclass().getTypeName());
    }
  }
}
