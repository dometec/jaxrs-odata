# Changelog

All notable changes to this project are documented in this file.

## [Unreleased]

### Added

- `OData.createFilterPredicate(cb, query, root, queryOptions)` and `OData.createOrderBy(cb, root, queryOptions)` build the `$filter`/`$search` predicate and the `$orderby` sort orders against a query you create, so you can combine them with your own criteria. See [Combining OData options with your own criteria](README.md#combining-odata-options-with-your-own-criteria).

## [3.0.0] - 2026-11-29

First release of the 3.x line, for Quarkus 4 / Hibernate ORM 8. Use 2.x on Jakarta Persistence 3.x (Quarkus 3, Hibernate ORM 6/7).

Built against the same API versions as Quarkus 4.0.1: Jakarta Persistence 4.0.0-M8 and Jakarta REST 4.0.0 (both `provided`), tested with Hibernate ORM 8.0.0.CR2.

### Breaking changes

- **Java 21 and Jakarta Persistence 4.0 / Jakarta REST 4.0 are required.** The jar is not binary compatible with Jakarta Persistence 3.x, because Jakarta Persistence 4.0 removed `CriteriaBuilder.and/or(Predicate...)` and `EntityManager.createQuery(CriteriaQuery)`. The 2.x jar does not run on Jakarta Persistence 4.0 either.
- **Invalid filters throw `FormatException`.** `FormatExceptionException` has been removed. If your application catches it or maps it with an `ExceptionMapper<FormatExceptionException>`, switch to `FormatException` (usually mapped to `400 Bad Request`).

### Added

- `$filter` with `eq`, `ne` and `in` on fields whose type is a value object, such as an `@Embeddable` used as `@EmbeddedId` or `@Embedded` (e.g. `duid eq 'SimulA001'`). The literal is converted with a public static `of(String)`, then `valueOf(String)`, then a public `(String)` constructor. See [Filtering on value objects](README.md#filtering-on-value-objects).
- Map filters accept `{index}` and `{element}` as aliases of `key` and `value` (e.g. `name/{index} eq 'ES'`). Earlier releases supported this syntax only because Hibernate 6 resolved it.

### Fixed

- Filtering on a value object field no longer fails with `IllegalArgumentException: Unknown entity type` (HTTP 500). When the value cannot be converted, the filter throws `FormatException`, and the message names the field and the type.
- `$filter` and `$search` that navigate a collection (e.g. `contains(subentities/name, 'x')`) return each entity once. The join used to return an entity once per matching element, so `$count` counted joined rows and `$top`/`$skip` paginated over them. These predicates now run inside an `exists` subquery.

### Build

- Built and tested with Hibernate ORM 8 and JUnit 6 (Hibernate ORM 8 no longer scans for entity classes, so the test `persistence.xml` lists them). CI runs on Java 21 and 25.

## [2.4.2] and earlier

See the [GitHub releases and tags](https://github.com/dometec/jaxrs-odata/tags).

[Unreleased]: https://github.com/dometec/jaxrs-odata/compare/jaxrs-odata-3.0.0...HEAD
[3.0.0]: https://github.com/dometec/jaxrs-odata/compare/jaxrs-odata-2.4.2...jaxrs-odata-3.0.0
[2.4.2]: https://github.com/dometec/jaxrs-odata/tree/jaxrs-odata-2.4.2
