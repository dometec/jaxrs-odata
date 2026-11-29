package it.osys.jaxrsodata.entity;

import java.io.Serializable;

import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/**
 * Entity whose key and some fields are value objects rather than entities.
 */
@Entity
@Table(name = "test_device")
@SuppressWarnings("serial")
public class TestDevice implements Serializable {

	@EmbeddedId
	private DeviceCode code;

	@Embedded
	private SerialNumber serial;

	@Embedded
	private FirmwareVersion firmware;

	@Column(name = "label")
	private String label;

	@ManyToOne
	@JoinColumn(name = "owner")
	private TestEntity owner;

	public DeviceCode getCode() {
		return code;
	}

	public SerialNumber getSerial() {
		return serial;
	}

	public FirmwareVersion getFirmware() {
		return firmware;
	}

	public String getLabel() {
		return label;
	}

	public TestEntity getOwner() {
		return owner;
	}

}
