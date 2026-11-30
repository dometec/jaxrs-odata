
[![CI](https://github.com/dometec/jaxrs-odata/actions/workflows/ci.yml/badge.svg?branch=master)](https://github.com/dometec/jaxrs-odata/actions?query=branch%3Amaster)

[![codecov](https://codecov.io/github/dometec/jaxrs-odata/graph/badge.svg?token=5qIyhmDDXj)](https://codecov.io/github/dometec/jaxrs-odata)

[![Maven Central](https://img.shields.io/maven-central/v/it.osys/jaxrs-odata.svg?label=Maven%20Central)](https://central.sonatype.com/artifact/it.osys/jaxrs-odata)

# Introduction

This library implements a subset (very very little) of [OData speficication](https://www.odata.org/documentation/), the [Quering Collection](http://docs.oasis-open.org/odata/odata/v4.01/odata-v4.01-part1-protocol.html#_Toc31358947).

The primary scope of this library is to implement the filter, order and pagination of JPA Entity using the OData sintax. The library use the language specified in OData Query Collection to create dinamically JPA Criteria Query.

The parameters can be taken directly from an JAX-RS Endpoint using the utility class QueryOptionsParser:

1. $skip - How many record skip before the first record returned
2. $top - How many record return
3. $count - Boolean value used to ask to count how many records are impacted by the filter
4. $orderby - Sort the records
5. $filter - Filter the records
6. $search - Free-text substring search over a configured set of fields


  For more information on OData you can see https://www.odata.org/getting-started/.

# Installations

Add the library as dependency, choosing the release line that matches your runtime:

| Release | Java | Persistence / REST API | Typical runtimes |
|---------|------|------------------------|------------------|
| **3.x** | 21+  | Jakarta Persistence 4.0, Jakarta REST 4.0 (`jakarta.*`) | Quarkus 4, Hibernate ORM 8, Jakarta EE 12 |
| **2.x** | 11+  | Jakarta Persistence 3.x, Jakarta REST 3.x (`jakarta.*`) | Quarkus 3, Hibernate ORM 6/7, Jakarta EE 9/10/11 |
| **1.x** | 8+   | JPA 2.x, JAX-RS 2.x (`javax.*`) | Java EE 8 |

```
<dependency>
  <groupId>it.osys</groupId>
  <artifactId>jaxrs-odata</artifactId>
  <version>3.0.0</version>
</dependency>
```

The 3.x line is not binary compatible with Jakarta Persistence 3.x (and the 2.x line does not run on Jakarta Persistence 4.0), because the Criteria API changed some method signatures.

See the [CHANGELOG](CHANGELOG.md) for what changed in each release, including the breaking changes of 3.0.0.

# Usage

In the code, create an instance of OData class passing the Entity Bean Class. Set the Entity Manager and call <getAll> method or the <count> method passing the QueryOptions.

```java
OData<Author> odata = new OData<Author>(Author.class);
odata.setEntityManager(em);
...
odata.get(queryOptions);
odata.count(queryOptions);
```

# Usage Examples

  With this rest Endpoint:

```java
@GET
@Path("authors")
@Produces(MediaType.APPLICATION_JSON)
public Collection<Author> getAllAuthors(UriInfo info) {
  QueryOptions queryOptions = QueryOptionsParser.from(info);
  OData<Author> odata = new OData<Author>(Author.class);
  odata.setEntityManager(em);
  return odata.get(queryOptions);
}
```

_This is only an example, I advice to use a DTO (Data Transfer Object), don't output JPA Entity Bean directly._

You can get authors, filtered, ordered and paginated using a request like this:

```http://<SERVER>/authors?$top=10&$skip=0&$filter=contains(name, 'Adriano')```
  
Or

```http://<SERVER>/authors?$top=10&$skip=10&$filter=bod ge '1980-01-01' and not (contains(name, 'Valerio'))&$order=address/city asc```
  
You can see many examples in the [test classes](https://github.com/dometec/jaxrs-odata/blob/master/src/test/java/it/osys/jaxrsodata/FilterTest.java).

## Free-text search ($search)

The `$search` query option performs a case-insensitive substring match (`LIKE '%term%'`) against a set of fields you configure on the `OData` instance with `setSearchFields(...)`. The matches against the configured fields are combined with `OR`, and the result is combined with any `$filter` using `AND`.

Nested paths are supported using the same `field/subfield` syntax accepted by `$filter` (e.g. `author/firstname`). LIKE wildcards (`%`, `_`) and the escape character in the search term are escaped, so the term is matched literally. If no search fields are configured, `$search` is ignored.

```java
OData<Author> odata = new OData<Author>(Author.class);
odata.setEntityManager(em);
odata.setSearchFields(Arrays.asList("name", "address/city"));
return odata.get(queryOptions);
```

With the configuration above, a request like:

```http://<SERVER>/authors?$search=Adriano```

returns the authors whose `name` or `address/city` contains "Adriano".

## Filtering on value objects

`eq`, `ne` and `in` also work on fields whose type is a value object, such as an `@Embeddable` used as `@EmbeddedId` or `@Embedded`, e.g. `$filter=duid eq 'SimulA001'` or `$filter=duid in ('SimulA001', 'SimulA002')`. The literal is turned into an instance of the field type using, in this order:

1. a public static `of(String)` method;
2. a public static `valueOf(String)` method returning the field type;
3. a public constructor taking a `String`.

A field whose type is an entity (a relation) is still compared through `EntityManager.getReference(type, id)`. If the type has none of the above, or the factory rejects the value, the filter throws `FormatException`, which the application can map to `400 Bad Request`.

## Combining OData options with your own criteria

`get()` and `count()` build the whole query. To add criteria that OData cannot express, such as a geographic distance, build the query yourself and ask `OData` for the `$filter`/`$search` predicate and the `$orderby` sort orders:

```java
CriteriaBuilder cb = em.getCriteriaBuilder();
CriteriaQuery<Shop> query = cb.createQuery(Shop.class);
Root<Shop> root = query.from(Shop.class);

List<Predicate> where = new ArrayList<>();
odata.createFilterPredicate(cb, query, root, queryOptions).ifPresent(where::add);
where.add(cb.le(distance(cb, root, lat, lon), maxKm));
query.where(cb.and(where));
query.orderBy(odata.createOrderBy(cb, root, queryOptions));

List<Shop> shops = em.createQuery(query)
		.setFirstResult(queryOptions.skip)
		.setMaxResults(queryOptions.top)
		.getResultList();
```

The predicate refers to the `root` you pass, so use it only in that query. When the filter navigates a collection, the predicate is an `exists` subquery and your root gets no join, so each entity is returned once. The entity manager must be set on `OData` first.

# Other suggestions

## Output compliant to OData Specification

Use a bean like this to marshialing the output data:

```java
import java.util.Collection;

import jakarta.json.bind.annotation.JsonbProperty;

public class ResultSet<T> {

	@JsonbProperty(value = "@odata.count")
	public long count;

	public Collection<T> value;

	@Override
	public String toString() {
		return "ResultSet [count=" + count + ", value=" + value + "]";
	}

}
```

The rest method, with the logic to output also the total record count:

```java
@GET
@Path("authors")
@Produces(MediaType.APPLICATION_JSON)
public ResultSet<Author> authors(UriInfo info) {

	QueryOptions queryOptions = QueryOptionsParser.from(info);

	OData<Author> odata = new OData<Author>(Author.class);
	odata.setEntityManager(em);
	ResultSet<Author> resultSet = new ResultSet<>();
	resultSet.value = odata.get(queryOptions);
	if (queryOptions.count)
		resultSet.count = odata.count(queryOptions);
	return resultSet;
}
```

## Enrich Open API using Eclipse Microprofile

  You can use the filter method to enrich the swagger json with OData parameter when the Operation's summary contains "odata" string.
  Add the following content in file **src/main/resources/META-INF/microprofile-config.properties** with:

```
mp.openapi.filter=it.osys.jaxrsodata.ODataParamsFilter
```

And add this class:
  
```java
import java.util.ArrayList;
import java.util.List;

import org.eclipse.microprofile.openapi.OASFactory;
import org.eclipse.microprofile.openapi.OASFilter;
import org.eclipse.microprofile.openapi.models.Operation;
import org.eclipse.microprofile.openapi.models.media.Schema;
import org.eclipse.microprofile.openapi.models.parameters.Parameter;
import org.eclipse.microprofile.openapi.models.parameters.Parameter.In;
import org.eclipse.microprofile.openapi.models.parameters.Parameter.Style;

public class ODataParamsFilter implements OASFilter {

  @Override
  public Operation filterOperation(Operation operation) {

    if (operation.getSummary() != null && operation.getSummary().contains("odata")) {

      System.out.println("Enrich " + operation.getSummary() + " with OData Parameter");

      Schema sInt = OASFactory.createSchema();
      sInt.setType(List.of(Schema.SchemaType.INTEGER));

      Schema sBool = OASFactory.createSchema();
      sBool.setType(List.of(Schema.SchemaType.BOOLEAN));

      Schema sString = OASFactory.createSchema();
      sString.setType(List.of(Schema.SchemaType.STRING));

      Parameter top = OASFactory.createParameter();
      top.setName("$top");
      top.setIn(In.QUERY);
      top.setStyle(Style.SIMPLE);
      top.setSchema(sInt);
      top.setDescription("Max num. record returned");

      Parameter skip = OASFactory.createParameter();
      skip.setName("$skip");
      skip.setIn(In.QUERY);
      skip.setStyle(Style.SIMPLE);
      skip.setSchema(sInt);
      skip.setDescription("Skip to record");

      Parameter count = OASFactory.createParameter();
      count.setName("$count");
      count.setIn(In.QUERY);
      count.setStyle(Style.SIMPLE);
      count.setSchema(sBool);
      count.setDescription("Calculate the total record affected by $filter");

      Parameter orderby = OASFactory.createParameter();
      orderby.setName("$orderby");
      orderby.setIn(In.QUERY);
      orderby.setStyle(Style.SIMPLE);
      orderby.setSchema(sString);
      orderby.setDescription("Specify the order of records before $skip and $top");

      Parameter filter = OASFactory.createParameter();
      filter.setName("$filter");
      filter.setIn(In.QUERY);
      filter.setStyle(Style.SIMPLE);
      filter.setSchema(sString);
      filter.setDescription("Specify the filter to apply to record");

      Parameter search = OASFactory.createParameter();
      search.setName("$search");
      search.setIn(In.QUERY);
      search.setStyle(Style.SIMPLE);
      search.setSchema(sString);
      search.setDescription("Specify a custom search string");

      List<Parameter> p = new ArrayList<>();
      List<Parameter> existingParameters = operation.getParameters();
      if (existingParameters != null) p.addAll(existingParameters);
      p.add(top);
      p.add(skip);
      p.add(count);
      p.add(orderby);
      p.add(filter);
      p.add(search);
      operation.setParameters(p);

    }

    return OASFilter.super.filterOperation(operation);

  }

}
```
  
And annotate the method with **@Operation**. Remember to add "odata" in his summary.

```java
...
import org.eclipse.microprofile.openapi.annotations.Operation;
...

	@Operation(summary = "Get Authors - odata")
	@GET
	@Path("authors")
	@Produces(MediaType.APPLICATION_JSON)
	public ResultSet<Author> authors(UriInfo info) {
```

  
## Enrich Open API using Swagger

Add this annotation:

```java
package it.osys.jaxrsodata;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import io.swagger.annotations.ApiImplicitParam;
import io.swagger.annotations.ApiImplicitParams;

@ApiImplicitParams(value = {
  @ApiImplicitParam(paramType = "query", name = "$top", dataType = "int", value = "Max number item to get"),
  @ApiImplicitParam(paramType = "query", name = "$skip", dataType = "int", value = "How many record skip before the first item"),
  @ApiImplicitParam(paramType = "query", name = "$count", dataType = "boolean", value = "True to get also the total number of item the server has"),
  @ApiImplicitParam(paramType = "query", name = "$orderby", dataType = "string", value = "Order by the result", example = "id asc"),
  @ApiImplicitParam(paramType = "query", name = "$filter", dataType = "string", value = "Filter the result", example = "id eq 1"),
  @ApiImplicitParam(paramType = "query", name = "$search", dataType = "string", value = "String to search in items")
})
@Target({ElementType.METHOD, ElementType.TYPE})
@Retention(RetentionPolicy.RUNTIME)
public @interface ODataImplicitParams {

}
```

And add it to Endpoint:

```java
@GET
@Path("authors")
@ODataImplicitParams
@Produces(MediaType.APPLICATION_JSON)
public ResultSet<Author> authors(UriInfo info) \{
```

# TODO

  * The input parameter reference fields in the Entity Bean, and the fields maybe do not has the same name of the field present in the return recordset.

# Demo

See https://github.com/dometec/jaxrs-odata-examples

