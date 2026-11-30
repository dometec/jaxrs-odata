package it.osys.jaxrsodata;

import java.util.ArrayList;
import java.util.List;

import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Order;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import it.osys.jaxrsodata.entity.TestEntity;

/**
 * Tests the public API that builds the OData predicates and sort orders
 * against a query created by the caller.
 */
public class CriteriaPredicatesTest extends HSQLDBInitialize {

	/** Runs a caller-built query: OData options plus {@code id <> excludedId}. */
	private List<TestEntity> getExcluding(QueryOptions queryOptions, long excludedId) {
		super.setEntityManager(em);

		CriteriaBuilder cb = em.getCriteriaBuilder();
		CriteriaQuery<TestEntity> query = cb.createQuery(TestEntity.class);
		Root<TestEntity> root = query.from(TestEntity.class);

		List<Predicate> where = new ArrayList<>();
		this.createFilterPredicate(cb, query, root, queryOptions).ifPresent(where::add);
		where.add(cb.notEqual(root.get("id"), excludedId));
		query.where(cb.and(where));
		query.orderBy(this.createOrderBy(cb, root, queryOptions));

		return em.createQuery(query).getResultList();
	}

	/** Counts with a caller-built query: OData options plus {@code id <> excludedId}. */
	private long countExcluding(QueryOptions queryOptions, long excludedId) {
		super.setEntityManager(em);

		CriteriaBuilder cb = em.getCriteriaBuilder();
		CriteriaQuery<Long> query = cb.createQuery(Long.class);
		Root<TestEntity> root = query.from(TestEntity.class);

		List<Predicate> where = new ArrayList<>();
		this.createFilterPredicate(cb, query, root, queryOptions).ifPresent(where::add);
		where.add(cb.notEqual(root.get("id"), excludedId));
		query.select(cb.count(root)).where(cb.and(where));

		return em.createQuery(query).getSingleResult();
	}

	private static List<Long> ids(List<TestEntity> entities) {
		return entities.stream().map(TestEntity::getId).toList();
	}

	@Test
	public void filterCombinedWithCustomPredicate() {
		QueryOptions queryOptions = new QueryOptions();
		queryOptions.filter = "stringType1 eq 'app2'";
		queryOptions.orderby = "id desc";

		// Entities 2 and 3 match the filter, the custom predicate drops 2
		Assertions.assertEquals(List.of(3L), ids(getExcluding(queryOptions, 2)));
		Assertions.assertEquals(1, countExcluding(queryOptions, 2));
	}

	@Test
	public void orderByAppliedToCustomQuery() {
		QueryOptions queryOptions = new QueryOptions();
		queryOptions.orderby = "id desc";

		Assertions.assertEquals(List.of(4L, 3L, 2L), ids(getExcluding(queryOptions, 1)));
	}

	@Test
	public void collectionFilterReturnsDistinctEntities() {
		QueryOptions queryOptions = new QueryOptions();
		queryOptions.filter = "contains(subentities/stringType1, 'app')";
		queryOptions.orderby = "id asc";

		// Entity 1 has three matching sub entities: without the exists subquery it would come back three times
		Assertions.assertEquals(List.of(1L, 2L), ids(getExcluding(queryOptions, 99)));
		Assertions.assertEquals(2, countExcluding(queryOptions, 99));
		Assertions.assertEquals(List.of(2L), ids(getExcluding(queryOptions, 1)));
		Assertions.assertEquals(1, countExcluding(queryOptions, 1));
	}

	@Test
	public void collectionFilterDoesNotJoinCallerRoot() {
		super.setEntityManager(em);
		QueryOptions queryOptions = new QueryOptions();
		queryOptions.filter = "subentities/stringType1 eq 'app1'";

		CriteriaBuilder cb = em.getCriteriaBuilder();
		CriteriaQuery<TestEntity> query = cb.createQuery(TestEntity.class);
		Root<TestEntity> root = query.from(TestEntity.class);

		Assertions.assertTrue(this.createFilterPredicate(cb, query, root, queryOptions).isPresent());
		Assertions.assertTrue(root.getJoins().isEmpty(), "the caller's root must not be joined");
	}

	@Test
	public void searchCombinedWithCustomPredicate() {
		this.setSearchFields(List.of("stringType1"));
		QueryOptions queryOptions = new QueryOptions();
		queryOptions.search = "APP2";
		queryOptions.orderby = "id asc";

		// $search matches app2 (2, 3) and app24 (4)
		Assertions.assertEquals(List.of(2L, 4L), ids(getExcluding(queryOptions, 3)));
		Assertions.assertEquals(2, countExcluding(queryOptions, 3));
	}

	@Test
	public void emptyOptionsGiveNoPredicateAndNoOrder() {
		super.setEntityManager(em);
		QueryOptions queryOptions = new QueryOptions();

		CriteriaBuilder cb = em.getCriteriaBuilder();
		CriteriaQuery<TestEntity> query = cb.createQuery(TestEntity.class);
		Root<TestEntity> root = query.from(TestEntity.class);

		Assertions.assertTrue(this.createFilterPredicate(cb, query, root, queryOptions).isEmpty());
		List<Order> orders = this.createOrderBy(cb, root, queryOptions);
		Assertions.assertTrue(orders.isEmpty());
	}

	@Test
	public void nullArgumentsAreRejected() {
		super.setEntityManager(em);
		CriteriaBuilder cb = em.getCriteriaBuilder();
		CriteriaQuery<TestEntity> query = cb.createQuery(TestEntity.class);
		Root<TestEntity> root = query.from(TestEntity.class);

		Assertions.assertThrows(IllegalArgumentException.class,
				() -> this.createFilterPredicate(cb, query, root, null));
		Assertions.assertThrows(IllegalArgumentException.class,
				() -> this.createOrderBy(cb, null, new QueryOptions()));
	}

}
