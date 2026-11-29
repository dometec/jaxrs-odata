package it.osys.jaxrsodata.exceptions;

/**
 * Exception thrown when an OData expression is malformed, not supported or
 * cannot be converted to a valid JPA Criteria predicate/order, for example a
 * filter value that cannot be converted to the type of its field.
 *
 * <p>It signals an invalid request: applications usually map it to
 * {@code 400 Bad Request}.</p>
 */
@SuppressWarnings("serial")
public class FormatException extends RuntimeException {

	public FormatException(String message) {
		super(message);
	}

	public FormatException(String message, Throwable cause) {
		super(message, cause);
	}
}

