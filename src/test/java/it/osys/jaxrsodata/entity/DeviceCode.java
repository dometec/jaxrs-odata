package it.osys.jaxrsodata.entity;

import java.io.Serializable;
import java.util.Objects;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

/**
 * Value object used as {@code @EmbeddedId}, built only through {@link #of(String)}.
 */
@Embeddable
@SuppressWarnings("serial")
public class DeviceCode implements Serializable {

	@Column(name = "code", length = 50, nullable = false)
	private String value;

	protected DeviceCode() {
	}

	private DeviceCode(String value) {
		this.value = value;
	}

	public static DeviceCode of(String value) {
		return new DeviceCode(value);
	}

	public String getValue() {
		return value;
	}

	@Override
	public boolean equals(Object obj) {
		return obj instanceof DeviceCode other && Objects.equals(value, other.value);
	}

	@Override
	public int hashCode() {
		return Objects.hashCode(value);
	}

	@Override
	public String toString() {
		return value;
	}

}
