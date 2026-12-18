package com.nanacocoa.server.migration;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;

import static org.assertj.core.api.Assertions.assertThat;

class FlywayMigrationTest {
	@Test
	void appliesMigrationsAndPreservesExistingMemberProfileDefaults() throws Exception {
		String mysql = System.getenv("SUBMISSION_MIGRATION_TEST_DB_URL");
		String url = mysql == null
				? "jdbc:h2:mem:flyway-migration;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1"
				: mysql;
		String username = mysql == null ? "sa" : "root";
		Flyway firstThreeMigrations = Flyway.configure()
				.dataSource(url, username, "")
				.locations("classpath:db/migration")
				.target("3")
				.load();

		assertThat(firstThreeMigrations.migrate().migrationsExecuted).isEqualTo(3);

		try (Connection connection = DriverManager.getConnection(url, username, "");
			 Statement statement = connection.createStatement()) {
			statement.executeUpdate("""
					insert into members (email, name, password, is_admin, created_at)
					values ('legacy@example.com', '기존 회원', 'encoded', false, current_timestamp)
					""");
		}

		try (Connection connection = DriverManager.getConnection(url, username, ""); Statement statement = connection.createStatement()) {
			statement.executeUpdate("insert into products (name, price, summary, detail_title, description, created_at) values ('legacy product', 41000, 'summary', 'detail', 'description', current_timestamp)");
			statement.executeUpdate("insert into orders (order_id, member_id, total_amount, status, version, created_at, updated_at) select 'legacy-order', id, 41000, 'CREATED', 0, current_timestamp, current_timestamp from members where email = 'legacy@example.com'");
		}

		Flyway beforeInventoryHistory = Flyway.configure()
				.dataSource(url, username, "")
				.locations("classpath:db/migration")
				.target("20")
				.load();
		assertThat(beforeInventoryHistory.migrate().migrationsExecuted).isEqualTo(17);

		try (Connection connection = DriverManager.getConnection(url, username, "");
			 Statement statement = connection.createStatement()) {
			statement.executeUpdate("""
					insert into products (name, price, summary, detail_title, description, created_at,
					    stock_quantity, reserved_quantity, sale_status, availability_epoch)
					values ('stock before audit', 41000, 'summary', 'detail', 'description', current_timestamp, 7, 2, 'ON_SALE', 2)
					""");
			statement.executeUpdate("""
					insert into product_restock_events (product_id, availability_epoch, confirmed_at)
					select id, availability_epoch, current_timestamp from products where name = 'stock before audit'
					""");
		}

		Flyway allMigrations = Flyway.configure()
				.dataSource(url, username, "")
				.locations("classpath:db/migration")
				.load();
		assertThat(allMigrations.migrate().migrationsExecuted).isEqualTo(5);
		try (Connection connection = DriverManager.getConnection(url, username, "");
			 Statement statement = connection.createStatement();
			 ResultSet rows = statement.executeQuery("select email_hash, failures, expires_at_ms from login_failures")) {
			assertThat(rows.next()).isFalse();
		}

		try (Connection connection = DriverManager.getConnection(url, username, "");
			 Statement statement = connection.createStatement();
			 ResultSet resultSet = statement.executeQuery("""
					select p.stock_quantity, p.reserved_quantity, p.sale_status, e.availability_epoch
					from products p join product_restock_events e on e.product_id = p.id
					where p.name = 'stock before audit'
					""")) {
			assertThat(resultSet.next()).isTrue();
			assertThat(resultSet.getLong("stock_quantity")).isEqualTo(7);
			assertThat(resultSet.getLong("reserved_quantity")).isEqualTo(2);
			assertThat(resultSet.getString("sale_status")).isEqualTo("ON_SALE");
			assertThat(resultSet.getLong("availability_epoch")).isEqualTo(2);
		}
		try (Connection connection = DriverManager.getConnection(url, username, "");
			 Statement statement = connection.createStatement();
			 ResultSet resultSet = statement.executeQuery("select count(*) from product_inventory_adjustments")) {
			assertThat(resultSet.next()).isTrue();
			assertThat(resultSet.getLong(1)).isZero();
		}

		try (Connection connection = DriverManager.getConnection(url, username, "");
			 Statement statement = connection.createStatement();
			 ResultSet resultSet = statement.executeQuery("select count(*) from payments")) {
			assertThat(resultSet.next()).isTrue();
			assertThat(resultSet.getLong(1)).isZero();
		}

		try (Connection connection = DriverManager.getConnection(url, username, "");
			 Statement statement = connection.createStatement();
			 ResultSet resultSet = statement.executeQuery("select stock_state, reservation_expires_at, legacy_shipping_review, submission_key, total_amount, shipping_fee from orders where order_id = 'legacy-order'")) {
			assertThat(resultSet.next()).isTrue();
			assertThat(resultSet.getString("stock_state")).isEqualTo("LEGACY");
			assertThat(resultSet.getObject("reservation_expires_at")).isNull();
			assertThat(resultSet.getBoolean("legacy_shipping_review")).isTrue();
			assertThat(resultSet.getString("submission_key")).isNull();
			assertThat(resultSet.getLong("total_amount")).isEqualTo(41_000L);
			assertThat(resultSet.getLong("shipping_fee")).isZero();
		}

		try (Connection connection = DriverManager.getConnection(url, username, ""); Statement statement = connection.createStatement();
			 ResultSet resultSet = statement.executeQuery("select stock_quantity, reserved_quantity, sale_status from products where name = 'legacy product'")) {
			assertThat(resultSet.next()).isTrue();
			assertThat(resultSet.getLong("stock_quantity")).isZero();
			assertThat(resultSet.getLong("reserved_quantity")).isZero();
			assertThat(resultSet.getString("sale_status")).isEqualTo("STOPPED");
		}

		try (Connection connection = DriverManager.getConnection(url, username, "");
			 Statement statement = connection.createStatement();
			 ResultSet resultSet = statement.executeQuery("select address, phone_number, email_receive_consent, profile_verification_failures, profile_verification_until_ms from members where email = 'legacy@example.com'")) {
			assertThat(resultSet.next()).isTrue();
			assertThat(resultSet.getString("address")).isEmpty();
			assertThat(resultSet.getString("phone_number")).isEmpty();
			assertThat(resultSet.getString("email_receive_consent")).isEqualTo("N");
			assertThat(resultSet.getObject("profile_verification_failures")).isEqualTo(0);
			assertThat(resultSet.getObject("profile_verification_until_ms")).isNull();
		}

		try (Connection connection = DriverManager.getConnection(url, username, ""); Statement statement = connection.createStatement();
			 ResultSet resultSet = statement.executeQuery("select count(*) from member_policy_consents")) {
			assertThat(resultSet.next()).isTrue();
			assertThat(resultSet.getLong(1)).isZero();
		}
	}
}
