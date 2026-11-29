package it.osys.jaxrsodata.entity;

import java.io.Serializable;
import java.util.Objects;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

/**
 * Value object used as {@code @Embedded}, with only a validating public
 * constructor {@code (String)}.
 */
@Embeddable
@SuppressWarnings("serial")
public class SerialNumber implements Serializable {

	@Column(name = "serial_number", length = 50)
	private String value;

	protected SerialNumber() {
	}

	public SerialNumber(String value) {
		if (value == null || !value.matches("[A-Z0-9-]+"))
			throw new IllegalArgumentException("Malformed serial number: " + value);
		this.value = value;
	}

	public String getValue() {
		return value;
	}

	@Override
	public boolean equals(Object obj) {
		return obj instanceof SerialNumber other && Objects.equals(value, other.value);
	}

	@Override
	public int hashCode() {
		return Objects.hashCode(value);
	}

}
