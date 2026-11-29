package it.osys.jaxrsodata;

import java.util.List;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import it.osys.jaxrsodata.entity.TestDevice;
import it.osys.jaxrsodata.entity.TestEmbeddedEntity;
import it.osys.jaxrsodata.exceptions.FormatExceptionException;

/**
 * Filters on fields whose type is a value object ({@code @EmbeddedId} /
 * {@code @Embedded}) rather than an entity.
 *
 * <p>Devices in test-data.xml:</p>
 * <pre>
 * code      serial  firmware label              owner
 * DEV-A001  SN-100  1.0      alarm panel north  1
 * DEV-A002  SN-200  2.0      alarm panel south  1
 * DEV-B001  null    2.0      keypad             2
 * DEV-B002  SN-300  null     siren              null
 * </pre>
 */
public class ValueObjectFilterTest extends HSQLDBInitialize {

	private QueryOptions options(String filter) {
		QueryOptions queryOptions = new QueryOptions();
		queryOptions.filter = filter;
		queryOptions.orderby = "code asc";
		return queryOptions;
	}

	private List<String> devices(String filter) {
		OData<TestDevice> odata = new OData<>(TestDevice.class);
		odata.setEntityManager(em);
		List<String> codes = odata.get(options(filter)).stream().map(d -> d.getCode().getValue()).toList();
		Assertions.assertEquals(codes.size(), odata.count(options(filter)), "count must match the returned rows");
		return codes;
	}

	@Test
	public void eqOnEmbeddedIdWithOfFactory() {
		Assertions.assertEquals(List.of("DEV-A002"), devices("code eq 'DEV-A002'"));
	}

	@Test
	public void eqOnEmbeddedWithStringConstructor() {
		Assertions.assertEquals(List.of("DEV-A001"), devices("serial eq 'SN-100'"));
	}

	@Test
	public void eqOnEmbeddedWithValueOfFactory() {
		Assertions.assertEquals(List.of("DEV-A002", "DEV-B001"), devices("firmware eq '2.0'"));
	}

	@Test
	public void eqOnValueObjectWithNoMatch() {
		Assertions.assertEquals(List.of(), devices("code eq 'DEV-Z999'"));
	}

	@Test
	public void inOnEmbeddedId() {
		Assertions.assertEquals(List.of("DEV-A001", "DEV-B002"), devices("code in ('DEV-A001', 'DEV-B002')"));
	}

	@Test
	public void inOnEmbedded() {
		Assertions.assertEquals(List.of("DEV-A002", "DEV-B002"), devices("serial in ('SN-200', 'SN-300')"));
	}

	@Test
	public void neOnEmbeddedId() {
		Assertions.assertEquals(List.of("DEV-A002", "DEV-B001", "DEV-B002"), devices("code ne 'DEV-A001'"));
	}

	@Test
	public void neOnEmbedded() {
		// SQL semantics: the device without a serial number is not "different from" SN-100
		Assertions.assertEquals(List.of("DEV-A002", "DEV-B002"), devices("serial ne 'SN-100'"));
	}

	@Test
	public void eqNullOnEmbedded() {
		Assertions.assertEquals(List.of("DEV-B001"), devices("serial eq null"));
		Assertions.assertEquals(List.of("DEV-A001", "DEV-A002", "DEV-B002"), devices("serial ne null"));
	}

	@Test
	public void eqNullOnEmbeddedId() {
		Assertions.assertEquals(List.of(), devices("code eq null"));
	}

	@Test
	public void eqAndContains() {
		Assertions.assertEquals(List.of("DEV-A002"), devices("contains(label, 'alarm') and serial eq 'SN-200'"));
	}

	@Test
	public void eqOrContains() {
		Assertions.assertEquals(List.of("DEV-A001", "DEV-B001"), devices("code eq 'DEV-A001' or contains(label, 'keypad')"));
	}

	@Test
	public void containsOnEmbeddedIdWithEq() {
		// contains() on the value object itself casts it to String, as it did before
		Assertions.assertEquals(List.of("DEV-B001"), devices("contains(code, 'B00') and firmware eq '2.0'"));
	}

	@Test
	public void eqOnRelationToEntityUsesReference() {
		// TestEntity has no String factory: these only work through em.getReference()
		Assertions.assertEquals(List.of("DEV-A001", "DEV-A002"), devices("owner eq 1"));
		Assertions.assertEquals(List.of("DEV-A001", "DEV-A002", "DEV-B001"), devices("owner in (1, 2)"));
	}

	@Test
	public void eqOnTypeWithoutStringFactoryIsInvalidRequest() {
		FormatExceptionException e = Assertions.assertThrows(FormatExceptionException.class, () -> testEntities("address eq 'via Roma'"));
		Assertions.assertTrue(e.getMessage().contains("'address'"), e.getMessage());
		Assertions.assertTrue(e.getMessage().contains(TestEmbeddedEntity.class.getName()), e.getMessage());
		Assertions.assertFalse(e.getMessage().contains("Unknown entity type"), e.getMessage());
	}

	@Test
	public void inOnTypeWithoutStringFactoryIsInvalidRequest() {
		FormatExceptionException e = Assertions.assertThrows(FormatExceptionException.class,
				() -> testEntities("address in ('via Roma', 'via Milano')"));
		Assertions.assertTrue(e.getMessage().contains("'address'"), e.getMessage());
	}

	@Test
	public void valueRejectedByConstructorIsInvalidRequest() {
		FormatExceptionException e = Assertions.assertThrows(FormatExceptionException.class, () -> devices("serial eq 'not valid!'"));
		Assertions.assertTrue(e.getMessage().contains("'serial'"), e.getMessage());
		Assertions.assertTrue(e.getMessage().contains("SerialNumber"), e.getMessage());
		Assertions.assertInstanceOf(IllegalArgumentException.class, e.getCause());
	}

	private List<?> testEntities(String filter) {
		super.setEntityManager(em);
		QueryOptions queryOptions = new QueryOptions();
		queryOptions.filter = filter;
		return this.get(queryOptions);
	}

}
