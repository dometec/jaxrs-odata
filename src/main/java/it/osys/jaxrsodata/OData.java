package it.osys.jaxrsodata;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import jakarta.persistence.criteria.AbstractQuery;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.MapJoin;
import jakarta.persistence.criteria.Order;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;

import org.antlr.v4.runtime.CharStreams;
import org.antlr.v4.runtime.CommonTokenStream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import it.osys.jaxrsodata.antlr4.ODataFilterLexer;
import it.osys.jaxrsodata.antlr4.ODataFilterParser;
import it.osys.jaxrsodata.antlr4.ODataFilterParser.ExprContext;
import it.osys.jaxrsodata.antlr4.ODataOrderByLexer;
import it.osys.jaxrsodata.antlr4.ODataOrderByParser;
import it.osys.jaxrsodata.exceptions.FormatException;
import it.osys.jaxrsodata.filter.DefaultJPAFilterVisitor;
import it.osys.jaxrsodata.filter.JPAFilterVisitor;
import it.osys.jaxrsodata.orderby.DefaultJPAOrderVisitor;
import it.osys.jaxrsodata.orderby.JPAOrderVisitor;

/**
 * Base Class. 1- Set entity manager 2- Call getAll (and countAll) passing
 * QueryOption
 *
 * <p><strong>Thread Safety:</strong> This class is <em>not thread-safe</em>.
 * Each thread must use its own {@code OData} instance. Sharing a single
 * instance across threads will cause race conditions because the internal
 * visitor state ({@code visitorFilter}, {@code visitorOrder}) is mutated
 * on every invocation of {@link #get} and {@link #count}.</p>
 *
 * @param <T> Entity class
 *
 * @author Domenico Briganti
 */
public class OData<T> {

	private static final int DEFAULT_TOP = 500;

	/** The log. */
	private static final Logger log = LoggerFactory.getLogger(OData.class);

	/** The em. */
	private EntityManager em;
	
	/** The entity class. */
	private Class<T> entityClass;
	
	/** The visitor filter. */
	private JPAFilterVisitor<T> visitorFilter = new DefaultJPAFilterVisitor<T>();
	
	/** The visitor order. */
	private JPAOrderVisitor<T> visitorOrder = new DefaultJPAOrderVisitor<T>();

	/** The fields on which {@code $search} performs a substring match. */
	private List<String> searchFields = new ArrayList<>();

	/**
	 *  I need the class since I can't rely on to Reflection to get the Generic Type.
	 *
	 * @param clazz The Entity class, must not be {@code null}
	 * @throws IllegalArgumentException if {@code clazz} is {@code null}
	 */
	public OData(Class<T> clazz) {
		if (clazz == null)
			throw new IllegalArgumentException("Entity class must not be null");
		entityClass = clazz;
	}

	/**
	 * Sets the visitor filter.
	 *
	 * @param visitorFilter the new visitor filter
	 */
	public void setVisitorFilter(JPAFilterVisitor<T> visitorFilter) {
		this.visitorFilter = visitorFilter;
	}

	/**
	 * Sets the visitor order by.
	 *
	 * @param visitorOrderBy the new visitor order by
	 */
	public void setVisitorOrderBy(JPAOrderVisitor<T> visitorOrderBy) {
		this.visitorOrder = visitorOrderBy;
	}

	/**
	 * Sets the fields used by the {@code $search} query option.
	 *
	 * <p>When {@link QueryOptions#search} is set, a case-insensitive substring
	 * match ({@code LIKE '%term%'}) is performed against each of these fields and
	 * the results are combined with {@code OR}. Nested paths are supported using
	 * the same {@code field/subfield} syntax accepted by {@code $filter} (e.g.
	 * {@code "author/firstname"}). If no fields are configured, {@code $search}
	 * is ignored.</p>
	 *
	 * @param searchFields the searchable field names; {@code null} clears them
	 */
	public void setSearchFields(List<String> searchFields) {
		this.searchFields = searchFields != null ? searchFields : new ArrayList<>();
	}

	/**
	 * Sets the entity manager.
	 *
	 * @param em
	 *            the new entity manager
	 */

	public void setEntityManager(EntityManager em) {
		this.em = em;
	}

	/**
	 * Query the db for entity getting the result according to query options.
	 *
	 * @param queryOptions
	 *            the query options
	 * @return the recordset
	 */
	public List<T> get(QueryOptions queryOptions) {
		if (em == null)
			throw new IllegalStateException("EntityManager must be set before calling get()");
		if (queryOptions == null)
			throw new IllegalArgumentException("queryOptions must not be null");

		CriteriaBuilder cb = em.getCriteriaBuilder();
		CriteriaQuery<T> query = cb.createQuery(entityClass);
		Root<T> root = query.from(entityClass);

		createFilterPredicate(cb, query, root, queryOptions).ifPresent(query::where);

		List<Order> orders = createOrderBy(cb, root, queryOptions);
		if (!orders.isEmpty())
			query.orderBy(orders);

		TypedQuery<T> namedQuery = em.createQuery(query);
		int skip = Math.max(0, queryOptions.skip);
		int top = queryOptions.top > 0 ? queryOptions.top : DEFAULT_TOP;
		namedQuery.setFirstResult(skip);
		namedQuery.setMaxResults(top);

		return namedQuery.getResultList();
	}

	/**
	 * Count all result.
	 *
	 * @param queryOptions
	 *            the query options
	 * @return the number of record impacted by the filter 
	 */
	public long count(QueryOptions queryOptions) {
		if (em == null)
			throw new IllegalStateException("EntityManager must be set before calling count()");
		if (queryOptions == null)
			throw new IllegalArgumentException("queryOptions must not be null");

		CriteriaBuilder cb = em.getCriteriaBuilder();
		CriteriaQuery<Long> query = cb.createQuery(Long.class);
		Root<T> root = query.from(entityClass);

		query.select(cb.count(root));
		createFilterPredicate(cb, query, root, queryOptions).ifPresent(query::where);

		TypedQuery<Long> namedQuery = em.createQuery(query);

		return namedQuery.getSingleResult();
	}

	/**
	 * Creates the {@code $filter} and {@code $search} predicate against a query
	 * built by the caller.
	 *
	 * <p>Use it to combine the OData options with your own criteria, for example
	 * a geographic restriction:</p>
	 *
	 * <pre>{@code
	 * CriteriaBuilder cb = em.getCriteriaBuilder();
	 * CriteriaQuery<Shop> query = cb.createQuery(Shop.class);
	 * Root<Shop> root = query.from(Shop.class);
	 *
	 * List<Predicate> where = new ArrayList<>();
	 * odata.createFilterPredicate(cb, query, root, queryOptions).ifPresent(where::add);
	 * where.add(myDistancePredicate(cb, root));
	 * query.where(cb.and(where));
	 * query.orderBy(odata.createOrderBy(cb, root, queryOptions));
	 * }</pre>
	 *
	 * <p>The predicate refers to {@code root}, so use it only in {@code query}.
	 * When the filter navigates a collection (e.g.
	 * {@code subentities/name eq 'x'}), the predicate is an {@code exists}
	 * subquery and {@code root} gets no join, so the query still returns each
	 * entity once.</p>
	 *
	 * <p>The {@link #setEntityManager(EntityManager) entity manager} must be set,
	 * because the filter visitor uses it to resolve entity types.</p>
	 *
	 * @param cb           the criteria builder
	 * @param query        the query (or subquery) that owns {@code root}
	 * @param root         the root of the entity class of this {@code OData}
	 * @param queryOptions the parsed query options
	 * @return the predicate, empty when there is neither {@code $filter} nor
	 *         {@code $search}
	 * @throws IllegalArgumentException if an argument is {@code null}
	 * @throws it.osys.jaxrsodata.exceptions.FormatException if the filter is not valid
	 */
	public Optional<Predicate> createFilterPredicate(CriteriaBuilder cb, AbstractQuery<?> query, Root<T> root,
			QueryOptions queryOptions) {
		if (cb == null || query == null || root == null || queryOptions == null)
			throw new IllegalArgumentException("cb, query, root and queryOptions must not be null");

		// Build the predicates in a subquery first: if they join a collection, keep the
		// joins there, otherwise the query would return an entity once per matching element
		Subquery<Integer> sub = query.subquery(Integer.class);
		Root<T> subRoot = sub.from(entityClass);
		List<Predicate> predicates = createPredicates(cb, sub, subRoot, queryOptions);

		if (predicates.isEmpty())
			return Optional.empty();

		if (joinsCollection(subRoot)) {
			predicates.add(cb.equal(subRoot, root));
			sub.select(cb.literal(1)).where(cb.and(predicates));
			return Optional.of(cb.exists(sub));
		}

		return Optional.of(cb.and(createPredicates(cb, query, root, queryOptions)));
	}

	/**
	 * Creates the {@code $orderby} sort orders against a query built by the
	 * caller. See {@link #createFilterPredicate} for an example.
	 *
	 * @param cb           the criteria builder
	 * @param root         the root of the entity class of this {@code OData}
	 * @param queryOptions the parsed query options
	 * @return the sort orders, empty when there is no {@code $orderby}
	 * @throws IllegalArgumentException if an argument is {@code null}
	 */
	public List<Order> createOrderBy(CriteriaBuilder cb, Root<T> root, QueryOptions queryOptions) {
		if (cb == null || root == null || queryOptions == null)
			throw new IllegalArgumentException("cb, root and queryOptions must not be null");

		if (queryOptions.orderby == null || queryOptions.orderby.isEmpty())
			return new ArrayList<>();

		visitorOrder.setCb(cb);
		visitorOrder.setRoot(root);
		return createOrderPredicate(visitorOrder, queryOptions.orderby);
	}

	/**
	 * Creates the {@code $filter} and {@code $search} predicates against {@code root}.
	 *
	 * @param cb           the criteria builder
	 * @param query        the query (or subquery) that owns {@code root}
	 * @param root         the root the predicates refer to
	 * @param queryOptions the parsed query options
	 * @return the predicates, empty if there is nothing to filter
	 */
	private List<Predicate> createPredicates(CriteriaBuilder cb, AbstractQuery<?> query, Root<T> root,
			QueryOptions queryOptions) {

		visitorFilter.setCb(cb);
		visitorFilter.setEntityManager(em);
		visitorFilter.setRoot(root);
		visitorFilter.setQuery(query);

		List<Predicate> predicates = new ArrayList<>();
		if (queryOptions.filter != null && !queryOptions.filter.isEmpty())
			predicates.add(createWherePredicate(visitorFilter, queryOptions.filter));
		addSearchPredicate(predicates, cb, root, queryOptions);
		return predicates;
	}

	/**
	 * Tells whether the filter joined a collection (or map) attribute of the root.
	 *
	 * @param root the query root
	 * @return {@code true} if the query can return the same entity more than once
	 */
	private static boolean joinsCollection(Root<?> root) {
		return root.getJoins().stream().anyMatch(join -> join.getAttribute().isCollection());
	}

	/**
	 * Creates order predicate.
	 *
	 * @param visitor
	 *            the visitor
	 * @param order
	 *            the order
	 * @return the order
	 */
	public List<Order> createOrderPredicate(JPAOrderVisitor<T> visitor, String order) {

		List<Order> out = new ArrayList<>();
		
		final ODataOrderByLexer lexer = new ODataOrderByLexer(CharStreams.fromString(order));
		final CommonTokenStream tokens = new CommonTokenStream(lexer);
		final ODataOrderByParser parser = new ODataOrderByParser(tokens);

		final ODataOrderByParser.ExprContext context = parser.expr();
		
		visitor.visit(context, out);
		
		return out;
	}

	/**
	 * Creates where predicate.
	 *
	 * @param visitor
	 *            the visitor
	 * @param filter
	 *            the filter
	 * @return the predicate
	 */
	public Predicate createWherePredicate(JPAFilterVisitor<T> visitor, String filter) {

		final ODataFilterLexer lexer = new ODataFilterLexer(CharStreams.fromString(filter));
		final CommonTokenStream tokens = new CommonTokenStream(lexer);
		final ODataFilterParser parser = new ODataFilterParser(tokens);

		final ExprContext context = parser.expr();

		return (Predicate) visitor.visit(context);

	}

	/**
	 * Adds the {@code $search} predicate to {@code predicates} when a search term
	 * is present and at least one search field is configured.
	 *
	 * <p>If a {@code $search} term is supplied but no search fields were defined
	 * via {@link #setSearchFields(List)}, the option is silently ignored at the
	 * query level and a warning is logged, since the most likely cause is a
	 * missing {@code setSearchFields(...)} call.</p>
	 *
	 * @param predicates  the predicate list to add to
	 * @param cb          the criteria builder
	 * @param root        the query root
	 * @param queryOptions the parsed query options
	 */
	private void addSearchPredicate(List<Predicate> predicates, CriteriaBuilder cb, Root<T> root,
			QueryOptions queryOptions) {
		if (queryOptions.search == null || queryOptions.search.isEmpty())
			return;
		if (searchFields.isEmpty()) {
			log.warn("$search='{}' was provided but no search fields are configured; "
					+ "the $search option is ignored. Call setSearchFields(...) to enable it.",
					queryOptions.search);
			return;
		}
		predicates.add(createSearchPredicate(cb, root, queryOptions.search));
	}

	/**
	 * Creates the {@code $search} predicate: a case-insensitive substring match
	 * over the configured {@link #setSearchFields(List) search fields}, combined
	 * with {@code OR}.
	 *
	 * <p>LIKE wildcards ({@code %}, {@code _}) and the escape character in the
	 * search term are escaped, so the term is matched literally.</p>
	 *
	 * @param cb     the criteria builder
	 * @param root   the query root
	 * @param search the raw search term
	 * @return the OR predicate across all search fields
	 */
	private Predicate createSearchPredicate(CriteriaBuilder cb, Root<T> root, String search) {

		String escaped = search.toLowerCase()
				.replace("\\", "\\\\")
				.replace("%", "\\%")
				.replace("_", "\\_");
		String pattern = "%" + escaped + "%";

		List<Predicate> ors = new ArrayList<>();
		for (String field : searchFields) {
			Path<Object> path = getPathFromField(root, field);
			ors.add(cb.like(cb.lower(path.as(String.class)), pattern, '\\'));
		}

		return cb.or(ors);
	}

	/**
	 * Gets the path from field.
	 *
	 * @param <T> the generic type
	 * @param root the root
	 * @param field the field
	 * @return the path from field
	 */
	@SuppressWarnings({ "rawtypes", "unchecked" })
	public static <T> Path<Object> getPathFromField(Root<T> root, String field) {
		String[] fieldname = field.split("/");
		Path<Object> path = null;
		for (int idx = 0; idx < fieldname.length; idx++) {

			String attributeName = fieldname[idx];

			if (path != null) {
				path = path.get(attributeName);
			} else {
				path = root.get(attributeName);
			}

			if ((fieldname.length - 1) > idx) {

				if (path.getJavaType().isAssignableFrom(Set.class)) {

					Optional<Join<T, ?>> opJoin = root.getJoins().stream().filter(p -> p.getAttribute().getName().equals(attributeName))
							.findFirst();
					Join<T, ?> join = opJoin.orElseGet(() -> root.join(attributeName));
					path = join.get(fieldname[++idx]);

				} else if (path.getJavaType().isAssignableFrom(Map.class)) {

					Optional<Join<T, ?>> opJoin = root.getJoins().stream().filter(p -> p.getAttribute().getName().equals(attributeName))
							.findFirst();
					MapJoin join = (MapJoin) opJoin.orElseGet(() -> root.join(attributeName));
					String f = fieldname[++idx];
					// {index} and {element} are the Hibernate-specific aliases accepted by older releases
					if (f.equals("key") || f.equals("{index}"))
						path = join.key();
					else if (f.equals("value") || f.equals("{element}"))
						path = join.value();
					else
						throw new FormatException("Only key or value you can specify in a map filter, got: " + f);

				}
			}

		}

		return path;
	}

}
