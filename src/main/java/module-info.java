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

/**
 * Specular: general-purpose reflection utilities for Java.
 *
 * <p>The module exports a single package containing two public types: {@link
 * org.jwcarman.specular.TypeRef}, and {@link org.jwcarman.specular.TypeParameter}, which names a
 * variable for {@code TypeRef.where} to substitute. Apache Commons Lang is required but not
 * re-exported: its types never appear in Specular's public API, so consumers do not inherit a
 * dependency on it.
 */
module org.jwcarman.specular {
  requires org.apache.commons.lang3;

  exports org.jwcarman.specular;
}
