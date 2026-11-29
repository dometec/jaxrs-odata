package it.osys.jaxrsodata.entity;

import java.io.Serializable;
import java.util.Objects;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

/**
 * Value object used as {@code @Embedded}, built only through {@link #valueOf(String)}.
 */
@Embeddable
@SuppressWarnings("serial")
public class FirmwareVersion implements Serializable {

	@Column(name = "firmware", length = 20)
	private String value;

	protected FirmwareVersion() {
	}

	public static FirmwareVersion valueOf(String value) {
		FirmwareVersion version = new FirmwareVersion();
		version.value = value;
		return version;
	}

	public String getValue() {
		return value;
	}

	@Override
	public boolean equals(Object obj) {
		return obj instanceof FirmwareVersion other && Objects.equals(value, other.value);
	}

	@Override
	public int hashCode() {
		return Objects.hashCode(value);
	}

}
