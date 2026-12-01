package com.dimpage;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
class HealthControllerTest {
 @Test void readinessReportsUnavailableWithoutLeakingDatabaseFailure(){var db=mock(JdbcTemplate.class);when(db.queryForObject("SELECT 1",Integer.class)).thenThrow(new IllegalStateException("private-database-url-and-secret"));var value=new HealthController(db).ready();assertEquals(503,value.getStatusCode().value());assertEquals("DOWN",value.getBody().get("status"));assertFalse(value.toString().contains("private-database"));}
}
