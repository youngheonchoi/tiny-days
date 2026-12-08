-- Personal member-owned data: DELETE on withdrawal under the member lock/transaction.
CREATE TABLE mb_member_agreement (
    member_id UUID PRIMARY KEY REFERENCES mb_member(member_id) ON DELETE CASCADE,
    terms_version VARCHAR(40) NOT NULL,
    privacy_version VARCHAR(40) NOT NULL,
    age_confirmed BOOLEAN NOT NULL,
    accepted_dtm TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT ck_member_agreement_age CHECK (age_confirmed = TRUE)
);
