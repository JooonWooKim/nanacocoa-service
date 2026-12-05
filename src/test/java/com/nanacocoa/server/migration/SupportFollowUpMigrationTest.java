package com.nanacocoa.server.migration;

import java.sql.DriverManager;
import java.sql.SQLException;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SupportFollowUpMigrationTest {
    @Test void v19PreservesExistingRepliesAndSeparatesNotificationUniquenessByType() throws SQLException {
        String mysql = System.getenv("SUPPORT_FOLLOW_UP_MIGRATION_DB_URL");
        if (mysql != null && !mysql.startsWith("jdbc:mysql://127.0.0.1:")) {
            throw new IllegalArgumentException("Loopback DB required");
        }
        String url = mysql == null
                ? "jdbc:h2:mem:support-follow-up;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1" : mysql;
        String user = mysql == null ? "sa" : "root";
        Flyway.configure().dataSource(url, user, "").locations("classpath:db/migration").target("18").load().migrate();
        String notification = """
            insert into order_notifications
                (member_id,inquiry_id,event_type,confirmed_at,status,attempt_count,cycle_attempts,read_at)
            values (1,1,'%s',current_timestamp,'PUBLISHED',1,1,current_timestamp)
            """;
        try (var connection = DriverManager.getConnection(url, user, ""); var sql = connection.createStatement()) {
            sql.executeUpdate("""
                insert into members (id,email,name,password,is_admin,created_at)
                values (1,'fixture@example.test','fixture','encoded',false,current_timestamp)
                """);
            sql.executeUpdate("""
                insert into support_inquiries (id,member_id,request_key,title,body,status,created_at,reply_body,replied_by,replied_at)
                values (1,1,'historical','fixture','fixture','ANSWERED',current_timestamp,'original answer',1,current_timestamp),
                       (2,1,'unanswered','fixture','fixture','PENDING',current_timestamp,null,null,null)
                """);
            sql.executeUpdate(notification.formatted("SUPPORT_ANSWERED"));
        }
        var flyway = Flyway.configure().dataSource(url, user, "").locations("classpath:db/migration").target("19").load();
        assertThat(flyway.migrate().migrationsExecuted).isEqualTo(1);
        flyway.validate();
        try (var connection = DriverManager.getConnection(url, user, ""); var sql = connection.createStatement()) {
            try (var inquiries = sql.executeQuery("select reply_body, follow_up_question_at from support_inquiries where id=1")) {
                assertThat(inquiries.next()).isTrue();
                assertThat(inquiries.getString(1)).isEqualTo("original answer");
                assertThat(inquiries.getObject(2)).isNull();
            }
            try (var notifications = sql.executeQuery("select event_type, read_at, attempt_count from order_notifications")) {
                assertThat(notifications.next()).isTrue();
                assertThat(notifications.getString(1)).isEqualTo("SUPPORT_ANSWERED");
                assertThat(notifications.getObject(2)).isNotNull();
                assertThat(notifications.getInt(3)).isEqualTo(1);
                assertThat(notifications.next()).isFalse();
            }
            assertThatThrownBy(() -> sql.executeUpdate("""
                update support_inquiries set follow_up_question='invalid', follow_up_question_key='fixture',
                    follow_up_question_at=current_timestamp where id=2
                """)).isInstanceOf(SQLException.class);
            assertThatThrownBy(() -> sql.executeUpdate("""
                update support_inquiries set follow_up_reply='invalid', follow_up_reply_key='fixture',
                    follow_up_replied_by=1, follow_up_replied_at=current_timestamp where id=1
                """)).isInstanceOf(SQLException.class);
            assertThat(sql.executeUpdate(notification.formatted("SUPPORT_FOLLOW_UP"))).isEqualTo(1);
            for (String type : new String[]{"SUPPORT_ANSWERED", "SUPPORT_FOLLOW_UP"}) {
                assertThatThrownBy(() -> sql.executeUpdate(notification.formatted(type))).isInstanceOf(SQLException.class);
            }
        }
    }
}
