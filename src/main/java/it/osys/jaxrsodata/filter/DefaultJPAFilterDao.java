package it.osys.jaxrsodata.filter;

import java.lang.reflect.Constructor;
import java.lang.reflect.Executable;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Collection;
import java.util.HashSet;
import java.util.Set;
import java.util.stream.Collectors;

import jakarta.persistence.EntityManager;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaBuilder.In;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.metamodel.EntityType;

import it.osys.jaxrsodata.OData;
import it.osys.jaxrsodata.antlr4.ODataFilterParser.ExprContext;
import it.osys.jaxrsodata.exceptions.FormatExceptionException;

/**
 * The Class DefaultJPAFilterDao.
 *
 * @param <T> the generic type
 * 
 * @author Domenico Briganti
 */
public class DefaultJPAFilterDao<T> {

	/** The context. */
	private ExprContext context;

	/** The root. */
	private Root<T> root;

	/** The cb. */
	private CriteriaBuilder cb;

	/** The value. */
	private Object value;

	/** The field. */
	private Object field;

	/** The em. */
	private EntityManager em;

	/**
	 * Set JPA root.
	 *
	 * @param root The Root entity
	 */
	public void setRoot(Root<T> root) {
		this.root = root;
	}

	/**
	 * Set CriteriaBuilder.
	 *
	 * @param cb the Criteria Builder
	 */
	public void setCb(CriteriaBuilder cb) {
		this.cb = cb;
	}

	/**
	 * Sets the em.
	 *
	 * @param em the new em
	 */
	public void setEm(EntityManager em) {
		this.em = em;
	}

	/**
	 * Setup this class by passing the context.
	 *
	 * @param context The ANTLR Context
	 */
	public void setup(ExprContext context) {

		if (context == null)
			throw new IllegalArgumentException("Filter expression context must not be null");
		if (root == null)
			throw new IllegalStateException("Root must be set before setup()");
		if (cb == null)
			throw new IllegalStateException("CriteriaBuilder must be set before setup()");
		if (em == null)
			throw new IllegalStateException("EntityManager must be set before setup()");

		this.context = context;

		if (this.context.CONTAINS() != null && this.context.BR_OPEN() != null) {
			this.field = this.context.FIELD(0).getText();
			this.value = unquote(this.context.STRINGLITERAL(0).getText());
			return;
		}

		if ((this.context.TOLOWER() != null || this.context.TOUPPER() != null) && this.context.BR_OPEN() != null) {
			this.field = this.context.FIELD(0).getText();
			this.value = unquote(this.context.STRINGLITERAL(0).getText());
			return;
		}

		if (this.context.LENGTH() != null && this.context.BR_OPEN() != null) {
			this.field = this.context.FIELD(0).getText();
			this.value = Integer.parseInt(this.context.NUMBER(0).getText());
			return;
		}

		if (this.context.IN() != null) {
			this.field = this.context.getChild(0).getText();

			Set<String> rawValues = new HashSet<>();
			if (this.context.STRINGLITERAL() != null && !this.context.STRINGLITERAL().isEmpty()) {
				rawValues.addAll(this.context.STRINGLITERAL().stream().map(t -> unquote(t.getText())).collect(Collectors.toSet()));
			}
			if (this.context.NUMBER() != null && !this.context.NUMBER().isEmpty()) {
				rawValues.addAll(this.context.NUMBER().stream().map(t -> t.getText()).collect(Collectors.toSet()));
			}
			if (rawValues.isEmpty())
				throw new FormatExceptionException("IN operator requires at least one value: " + context.getText());

			Path<Object> path = OData.getPathFromField(this.root, this.field.toString());
			this.value = rawValues.stream().map(v -> convValueToFieldType(path, v)).collect(Collectors.toSet());
			return;
		}

		if (this.context.getChild(0) == null)
			throw new FormatExceptionException("Unsupported filter expression: " + context.getText());
		this.field = this.context.getChild(0).getText();

		Path<Object> path = OData.getPathFromField(this.root, this.field.toString());

		if (this.context.NULL() != null) {
			this.value = null;
			return;
		}

		if (this.context.STRINGLITERAL() != null && !this.context.STRINGLITERAL().isEmpty()) {
			this.value = convValueToFieldType(path, unquote(this.context.STRINGLITERAL(0).getText()));
			return;
		}

		if (this.context.NUMBER() != null && !this.context.NUMBER().isEmpty()) {
			this.value = convValueToFieldType(path, this.context.NUMBER(0).getText());
			return;
		}

		if (this.context.TIME() != null) {
			this.value = convValueToFieldType(path, unquote(this.context.TIME().getText()));
			return;
		}

		if (this.context.DATETIME() != null) {
			this.value = convValueToFieldType(path, unquote(this.context.DATETIME().getText()));
			return;
		}

		if (this.context.BOOLEAN() != null) {
			this.value = convValueToFieldType(path, this.context.BOOLEAN().getText());
			return;
		}

		throw new FormatExceptionException("Unsupported filter expression: " + context.getText());
	}

	private static String unquote(String s) {
		if (s == null)
			return null;
		if (s.length() >= 2 && s.startsWith("'") && s.endsWith("'"))
			return s.substring(1, s.length() - 1);
		return s;
	}

	/**
	 * When is requested to make some filtering on db query we need to check the
	 * value (String) against the field on db. In order to do this the value
	 * must be converted to the same type of the field.
	 *
	 * @param path the path
	 * @param value the value
	 * @return Typed value.
	 */
	@SuppressWarnings({ "unchecked", "rawtypes" })
	private Object convValueToFieldType(Path<Object> path, String value) {

		// If i just want to check if the db field is empty just skip value
		// casting.
		if (value.equals("null"))
			return null;

		Class<? extends Object> javaType = path.getJavaType();

		// Cast value accorting to db field type.
		if (javaType.isAssignableFrom(String.class))
			return value;

		if (javaType.isEnum())
			return Enum.valueOf((Class<Enum>) javaType, value);

		if (javaType.isAssignableFrom(Integer.class) || javaType.isAssignableFrom(int.class))
			return Integer.valueOf(value);

		if (javaType.isAssignableFrom(Long.class))
			return Long.valueOf(value);

		if (javaType.isAssignableFrom(Float.class))
			return Float.valueOf(value);

		if (javaType.isAssignableFrom(LocalDateTime.class))
			return LocalDateTime.parse(value.split("\\.")[0]);

		if (javaType.isAssignableFrom(LocalTime.class))
			return LocalTime.parse(value);

		if (javaType.isAssignableFrom(LocalDate.class))
			return LocalDate.parse(value);

		if (javaType.isAssignableFrom(Boolean.class) || javaType.isAssignableFrom(boolean.class))
			return Boolean.valueOf(value);

		if (javaType.isAssignableFrom(Set.class)) {
			// TODO, convert to Set's type?
			return value;
		}

		// A relation to another entity: compare against a reference built from
		// the identifier.
		if (isEntity(javaType))
			return em.getReference(javaType, value);

		// A value object (e.g. an @Embeddable used as @EmbeddedId or @Embedded):
		// build an instance from the literal, Hibernate compares its columns.
		return toValueObject(javaType, value);

	}

	/**
	 * Tells whether the given type is a managed entity of the persistence unit.
	 *
	 * @param javaType the type to check
	 * @return true if the type is an entity
	 */
	private boolean isEntity(Class<?> javaType) {
		for (EntityType<?> entity : em.getMetamodel().getEntities()) {
			if (entity.getJavaType().equals(javaType))
				return true;
		}
		return false;
	}

	/**
	 * Builds a value object from the filter literal using, in this order, a
	 * public static {@code of(String)}, a public static {@code valueOf(String)}
	 * or a public constructor {@code (String)}.
	 *
	 * @param javaType the value object type
	 * @param value the filter literal
	 * @return the value object
	 * @throws FormatExceptionException if the type cannot be built from a
	 *         String or rejects the value
	 */
	private Object toValueObject(Class<?> javaType, String value) {

		Executable factory = findStringFactory(javaType);
		if (factory == null)
			throw new FormatExceptionException("Cannot filter field '" + field + "' by value: type " + javaType.getName()
					+ " is not an entity and has no public static of(String), valueOf(String) or public constructor (String)");

		try {
			if (factory instanceof Method method)
				return method.invoke(null, value);
			return ((Constructor<?>) factory).newInstance(value);
		} catch (InvocationTargetException e) {
			Throwable cause = e.getCause() != null ? e.getCause() : e;
			throw new FormatExceptionException("Invalid value '" + value + "' for field '" + field + "' of type " + javaType.getName()
					+ ": " + cause.getMessage(), cause);
		} catch (ReflectiveOperationException e) {
			throw new FormatExceptionException("Cannot build type " + javaType.getName() + " for field '" + field + "' from value '"
					+ value + "': " + e.getMessage(), e);
		}
	}

	/**
	 * Finds how to build the given type from a String.
	 *
	 * @param type the value object type
	 * @return the factory method or constructor, or null if there is none
	 */
	private static Executable findStringFactory(Class<?> type) {
		Method of = findStaticFactory(type, "of");
		if (of != null)
			return of;
		Method valueOf = findStaticFactory(type, "valueOf");
		if (valueOf != null)
			return valueOf;
		try {
			return type.getConstructor(String.class);
		} catch (NoSuchMethodException e) {
			return null;
		}
	}

	/**
	 * Finds a public static method {@code name(String)} returning the given type.
	 *
	 * @param type the value object type
	 * @param name the method name
	 * @return the method, or null if there is none
	 */
	private static Method findStaticFactory(Class<?> type, String name) {
		try {
			Method method = type.getMethod(name, String.class);
			if (Modifier.isStatic(method.getModifiers()) && type.isAssignableFrom(method.getReturnType()))
				return method;
		} catch (NoSuchMethodException e) {
			// not available
		}
		return null;
	}

	/**
	 * This is the final part. It's generate predicates according on what is
	 * requested by the context.
	 * 
	 * @return Predicate
	 */
	@SuppressWarnings({ "unchecked", "rawtypes" })
	public Predicate getPredicate() {

		if (this.context != null) {

			Path path = OData.getPathFromField(this.root, this.field.toString());

			if (this.context.NULL() != null) {
				if (this.context.EQ() != null) {
					return cb.isNull(path);
				}
				return cb.isNotNull(path);
			}

			if (context.CONTAINS() != null) {
				return cb.like(path.as(String.class), "%" + this.value.toString() + "%");
			}

			if (context.LENGTH() != null && this.context.children.size() == 6) {
				return cb.equal(cb.size(path), (Integer) this.value);
			}

			if (this.context.EQ() != null) {
				if (context.TOLOWER() != null) {
					return cb.equal(cb.lower(path), this.value);
				} else if (context.TOUPPER() != null) {
					return cb.equal(cb.upper(path), this.value);
				} else
					return cb.equal(path, this.value);
			}

			if (this.context.NE() != null)
				return cb.notEqual(path, this.value);

			if (this.context.IN() != null) {
				if (this.value == null)
					throw new IllegalArgumentException("IN operator requires at least one value");

				In in = cb.in(path);

				if (this.value instanceof Collection) {
					for (Object v : (Collection<?>) this.value) {
						if (v == null)
							continue;
						in.value(v);
					}
					return in;
				}

				in.value(this.value);
				return in;
			}

			if (this.context.HAS() != null) {
				if (path.getJavaType() == LocalDateTime.class)
					return cb.isMember(LocalDateTime.parse(this.value.toString()), path);
				if (path.getJavaType() == LocalTime.class)
					return cb.isMember(LocalTime.parse(this.value.toString()), path);
				if (path.getJavaType() == LocalDate.class)
					return cb.isMember(LocalDate.parse(this.value.toString()), path);
				if (path.getJavaType() == Long.class)
					return cb.isMember(Long.parseLong(this.value.toString()), path);
				if (path.getJavaType() == Float.class)
					return cb.isMember(Float.parseFloat(this.value.toString()), path);
				return cb.isMember(Integer.parseInt(this.value.toString()), path);
			}

			if (this.context.GT() != null) {
				if (path.getJavaType() == LocalDateTime.class)
					return cb.greaterThan(path, LocalDateTime.parse(this.value.toString()));
				if (path.getJavaType() == LocalTime.class)
					return cb.greaterThan(path, LocalTime.parse(this.value.toString()));
				if (path.getJavaType() == LocalDate.class)
					return cb.greaterThan(path, LocalDate.parse(this.value.toString()));
				if (path.getJavaType() == Long.class)
					return cb.greaterThan(path, Long.parseLong(this.value.toString()));
				if (path.getJavaType() == Float.class)
					return cb.greaterThan(path, Float.parseFloat(this.value.toString()));
				return cb.greaterThan(path, Integer.parseInt(this.value.toString()));
			}

			if (this.context.GE() != null) {
				if (path.getJavaType() == LocalDateTime.class)
					return cb.greaterThanOrEqualTo(path, LocalDateTime.parse(this.value.toString()));
				if (path.getJavaType() == LocalTime.class)
					return cb.greaterThanOrEqualTo(path, LocalTime.parse(this.value.toString()));
				if (path.getJavaType() == LocalDate.class)
					return cb.greaterThanOrEqualTo(path, LocalDate.parse(this.value.toString()));
				if (path.getJavaType() == Long.class)
					return cb.greaterThanOrEqualTo(path, Long.parseLong(this.value.toString()));
				if (path.getJavaType() == Float.class)
					return cb.greaterThanOrEqualTo(path, Float.parseFloat(this.value.toString()));
				return cb.greaterThanOrEqualTo(path, Integer.parseInt(this.value.toString()));
			}

			if (this.context.LT() != null) {
				if (path.getJavaType() == LocalDateTime.class)
					return cb.lessThan(path, LocalDateTime.parse(this.value.toString()));
				if (path.getJavaType() == LocalTime.class)
					return cb.lessThan(path, LocalTime.parse(this.value.toString()));
				if (path.getJavaType() == LocalDate.class)
					return cb.lessThan(path, LocalDate.parse(this.value.toString()));
				if (path.getJavaType() == Long.class)
					return cb.lessThan(path, Long.parseLong(this.value.toString()));
				if (path.getJavaType() == Float.class)
					return cb.lessThan(path, Float.parseFloat(this.value.toString()));
				return cb.lessThan(path, Integer.parseInt(this.value.toString()));
			}

			if (this.context.LE() != null) {
				if (path.getJavaType() == LocalDateTime.class)
					return cb.lessThanOrEqualTo(path, LocalDateTime.parse(this.value.toString()));
				if (path.getJavaType() == LocalTime.class)
					return cb.lessThanOrEqualTo(path, LocalTime.parse(this.value.toString()));
				if (path.getJavaType() == LocalDate.class)
					return cb.lessThanOrEqualTo(path, LocalDate.parse(this.value.toString()));
				if (path.getJavaType() == Long.class)
					return cb.lessThanOrEqualTo(path, Long.parseLong(this.value.toString()));
				if (path.getJavaType() == Float.class)
					return cb.lessThanOrEqualTo(path, Float.parseFloat(this.value.toString()));
				return cb.lessThanOrEqualTo(path, Integer.parseInt(this.value.toString()));
			}
		}

		return null;

	}

}
