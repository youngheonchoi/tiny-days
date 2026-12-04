# Project instructions

## Account withdrawal lifecycle

When adding or changing member/farm-owned data, persistence, authentication, shared assets, or external integrations, review account withdrawal in the same change. Update the withdrawal controller, service and mapper under backend/src/main/java/com/tinydays/backend/{controller,service,mapper}/auth/, schema migrations and withdrawal regression tests as needed. Classify each new table/reference as delete, anonymize, or retain before shipping.

- Deletion must be scoped to the authenticated member, require explicit confirmation, and commit atomically under the same member lock used by farm mutations. A failure must roll back the entire operation.
- Delete personal account/social/session records, farm/points/grade, owned animals, inventory/placements, collections and personal purchase/adoption/evolution history. Revoke every session and clear local authentication only after server success. Same Google identity must be able to register a new empty account; never reconnect old data.
- Preserve shared catalogs and other members' data. Shelter animals already entrusted to the shelter survive without farm ownership, custom names, personal reasons or personal evolution history; maintain their public/private moderation state. Null farm_id is valid only for sheltered animals. All ownership checks must handle these detached animals without errors.
- If a marketplace or transfers are added, implement listing cancellation, settlement and counterparty-history anonymization before enabling withdrawal for that feature. Do not delete assets already owned by another user.
- Extend tests for new related tables and FKs, transaction rollback, cross-member isolation, shelter preservation/anonymization, expired sessions, no-farm accounts, and clean re-registration. Maintain docs/account-withdrawal.md alongside the implementation.
