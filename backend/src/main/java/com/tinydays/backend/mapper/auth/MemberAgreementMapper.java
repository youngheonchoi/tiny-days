package com.tinydays.backend.mapper.auth;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import java.util.UUID;

@Repository
public class MemberAgreementMapper {
    private final JdbcTemplate jdbc;
    public MemberAgreementMapper(JdbcTemplate jdbc) { this.jdbc = jdbc; }
    public void insert(UUID member, String terms, String privacy) {
        jdbc.update("insert into mb_member_agreement(member_id, terms_version, privacy_version, age_confirmed, accepted_dtm) values (?, ?, ?, true, CURRENT_TIMESTAMP)", member, terms, privacy);
    }
}
