package com.tinydays.backend.farm;

import com.tinydays.backend.entity.farm.Farm;
import com.tinydays.backend.entity.member.Member;
import com.tinydays.backend.mapper.farm.FarmRepository;
import com.tinydays.backend.mapper.member.MemberRepository;
import com.tinydays.backend.service.farm.FarmGiftService;

import java.sql.*;
import java.time.*;
import java.util.Optional;
import java.util.UUID;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class FarmGiftJdbcTests {
    private final Member member = new Member("gift-jdbc@example.com", "owner");
    private final Farm farm = new Farm(member.getId(), "gift");
    private final PreparedStatement update = mock(PreparedStatement.class);
    private final PreparedStatement insert = mock(PreparedStatement.class);
    private final ResultSet rows = mock(ResultSet.class);
    private FarmGiftService gifts;

    @BeforeEach void prepare() throws Exception {
        var members = mock(MemberRepository.class);
        var farms = mock(FarmRepository.class);
        when(members.lockById(member.getId())).thenReturn(Optional.of(member));
        when(farms.findByMemberId(member.getId())).thenReturn(Optional.of(farm));
        var source = mock(DataSource.class);
        var connection = mock(Connection.class);
        var metadata = mock(DatabaseMetaData.class);
        when(connection.getMetaData()).thenReturn(metadata);
        when(metadata.getDriverName()).thenReturn("PostgreSQL JDBC Driver");
        when(metadata.getDatabaseProductName()).thenReturn("PostgreSQL");
        var select = mock(PreparedStatement.class);
        when(source.getConnection()).thenReturn(connection);
        when(connection.prepareStatement(startsWith("select"))).thenReturn(select);
        when(connection.prepareStatement(startsWith("update"))).thenReturn(update);
        when(connection.prepareStatement(startsWith("insert"))).thenReturn(insert);
        when(select.executeQuery()).thenReturn(rows);
        when(update.executeUpdate()).thenReturn(1);
        // H2 accepts Instant, hiding the production driver failure. Reject it at the JDBC boundary.
        for (var statement : new PreparedStatement[]{update, insert}) {
            when(statement.getConnection()).thenReturn(connection);
            doAnswer(call -> {
                if (call.getArgument(1) instanceof Instant) {
                    throw new SQLException("Cannot infer SQL type for Instant");
                }
                return null;
            }).when(statement).setObject(anyInt(), any());
        }
        gifts = new FarmGiftService(members, farms, new com.tinydays.backend.mapper.farm.FarmGiftMapper(new JdbcTemplate(source)));
    }

    @Test void firstVisitBindsJdbcTimestampForUpdateAndInsert() throws Exception {
        when(update.executeUpdate()).thenReturn(0);
        var before = Instant.now();
        var state = gifts.visit(member.getId());
        assertThat(state.giftId()).isNull();
        verify(update).setObject(eq(4), argThat(t -> t instanceof Timestamp stamp && !stamp.toInstant().isBefore(before)));
        verify(insert).setObject(eq(5), argThat(t -> t instanceof Timestamp stamp && !stamp.toInstant().isBefore(before)));
        verify(update).setNull(eq(8), anyInt());
        verify(insert).setNull(eq(9), anyInt());
    }

    private UUID pendingGift() throws Exception {
        var now = Instant.now();
        var id = UUID.randomUUID();
        when(rows.next()).thenReturn(true, false);
        when(rows.getObject("cycle_date", LocalDate.class)).thenReturn(now.atOffset(ZoneOffset.UTC).toLocalDate());
        when(rows.getTimestamp("last_visit_dtm")).thenReturn(Timestamp.from(now));
        when(rows.getObject("pending_gift_id", UUID.class)).thenReturn(id);
        when(rows.getObject("gift_position")).thenReturn(0.5);
        when(rows.getTimestamp("pending_expires_dtm")).thenReturn(Timestamp.from(now.plusSeconds(300)));
        return id;
    }

    @Test void pendingVisitBindsExpirationWithoutChangingItsInstant() throws Exception {
        var id = pendingGift();
        var state = gifts.visit(member.getId());
        assertThat(state.giftId()).isEqualTo(id);
        verify(update).setObject(eq(4), any(Timestamp.class));
        verify(update).setObject(8, Timestamp.from(state.expiresAt()));
    }

    @Test void collectionClearsExpirationAndPersistsVisitTimestamp() throws Exception {
        var state = gifts.collect(member.getId(), pendingGift());
        assertThat(state.collected()).isTrue();
        assertThat(state.points()).isEqualTo("50");
        assertThat(state.expiresAt()).isNull();
        verify(update).setObject(eq(4), any(Timestamp.class));
        verify(update).setNull(eq(8), anyInt());
    }
}
