# DB 네이밍 규칙

## 테이블명

```
{분류}_{테이블명}_{상세}
```

- `{분류}`: 도메인을 나타내는 약어 코드 (아래 분류 코드 표 참고)
- `{테이블명}`: 대상 엔티티 이름
- `{상세}`: 하위 테이블이나 세부 구분이 필요할 때만 붙인다. 없으면 생략한다.
- 모두 소문자 snake_case로 쓴다.
- 예약어와 겹치는 이름은 단독으로 쓰지 않는다. 분류 접두사를 붙여 피한다.

### 분류 코드

| 분류 | 의미 |
|---|---|
| `mb` | 회원(member) |
| `gm` | 인게임(game) |
| `ad` | 관리자(admin) |

새 분류를 추가할 때는 이 표에 먼저 등록한다.

### 예시

| 테이블명 | 설명 |
|---|---|
| `mb_member` | 회원 |
| `mb_member_social` | 회원 소셜 연동 정보 |
| `ad_admin` | 관리자 계정 |
| `gm_farm` | 회원이 보유한 농장 |
| `gm_animal` | 동물 종류 기본 정보 |
| `gm_animal_asset` | 동물 공통 PNG+JSON 에셋 (기존 단계 컬럼은 호환용 보존) |
| `gm_item` | 구조물·바닥·장난감 공통 카탈로그 (V8에서 gm_world_asset 이름 변경) |
| `gm_farm_animal` | 농장에서 키우는 개별 동물 |
| `gm_item_purchase` | 아이템 구매와 요청 중복 방지 이력 |
| `gm_animal_evolution` | 기본 동물→하위 동물 성장 결과 이력 |
| `gm_crop` | 작물 종류 기본 정보 |
| `gm_fish` | 물고기 종류 기본 정보 |

## 제약조건 및 인덱스명

```
{접두사}_{테이블명}_{대상}
```

| 접두사 | 의미 | 예시 |
|---|---|---|
| `pk_` | PRIMARY KEY | `pk_gm_animal` |
| `fk_` | FOREIGN KEY | `fk_gm_animal_asset_animal_id` |
| `uq_` | UNIQUE | `uq_gm_animal_asset_animal_id_growth_stage_action_code` |
| `chk_` | CHECK | `chk_gm_animal_asset_growth_stage` |
| `idx_` | 일반 인덱스 | `idx_gm_animal_asset_animal_id` |

- `{테이블명}`은 분류 접두사를 포함한 전체 테이블명이다.
- `{대상}`은 제약이 걸린 컬럼명을 그대로 이어 붙인다. 예: `(animal_id, growth_stage, action_code)` → `animal_id_growth_stage_action_code`
- PK 제약조건명은 대상 컬럼명을 생략하고 `pk_{테이블명}`으로 쓴다.
- 여러 컬럼을 사용하는 제약조건과 인덱스는 선언된 컬럼 순서대로 이름을 붙인다.
- 제약조건과 인덱스의 이름은 Flyway SQL에서 명시한다.

## 외래키 규칙

- `ON DELETE CASCADE`는 사용하지 않는다. 앞으로도 쓰지 않는다.
- `ON UPDATE CASCADE`, `ON DELETE SET NULL` 같은 참조 동작 옵션도 지정하지 않고 기본 동작(`NO ACTION`)을 쓴다.
- 부모 행을 삭제하려면 자식 행을 애플리케이션에서 먼저 명시적으로 삭제해야 한다. 자식이 남아 있으면 DB가 삭제를 거부한다.
- JPA에서도 `CascadeType.REMOVE`, 삭제를 포함하는 `CascadeType.ALL`, `orphanRemoval = true`로 자식 삭제를 자동화하지 않는다. 서비스에서 삭제 순서를 명시한다.

## 컬럼명

- 소문자 snake_case로 쓴다.
- 컬럼명에는 분류 접두사를 붙이지 않는다.
- PK 컬럼은 `{엔티티}_id`로 쓴다. 예: `member_id`, `admin_id`, `animal_id`, `animal_asset_id`, `farm_animal_id`
- FK 컬럼은 참조하는 부모의 PK 이름을 따른다. 예: `gm_animal_asset.animal_id` → `gm_animal.animal_id`
- 일시 컬럼은 `_dtm`으로 끝낸다. 예: `reg_dtm`, `mod_dtm`, `last_login_dtm`
- 등록 일시는 `reg_dtm`, 수정 일시는 `mod_dtm`으로 통일한다.
- 단위가 중요한 값은 이름에 의미를 드러낸다. 예: `frame_width`, `frame_height`, `frame_count`, `byte_size`

## 주석

- 모든 테이블과 컬럼에 `COMMENT ON`으로 한글 설명을 단다.
- 코드값이나 단위, 허용 범위가 정해진 컬럼은 주석에 함께 적는다.

```sql
COMMENT ON TABLE gm_animal IS '동물 종류 기본 정보';
COMMENT ON COLUMN gm_animal.animal_id IS '동물 종류 ID';
COMMENT ON COLUMN gm_animal_asset.growth_stage IS '이전 단계별 에셋 호환용 컬럼. 현재 성장 판정에는 사용하지 않음';
COMMENT ON COLUMN gm_animal_asset.frame_width IS '프레임 너비 (px)';
```

## 초기 스키마 적용

- 초기 마이그레이션은 `V1__create_admin_and_animal_assets.sql`이다.
- V1에서 `ad_admin`, `gm_animal`, `gm_animal_asset`, `gm_world_asset`, `mb_member`를 모두 생성한다. 각 PK는 `admin_id`, `animal_id`, `animal_asset_id`, `world_asset_id`, `member_id`이다.
- 실제 DB에 마이그레이션을 실행하기 전이므로 기존 V2 내용을 V1로 통합했다. 초기 구성은 V1로 통합했으며, 이후 추가 스키마는 새 버전으로 관리한다. 초기화·repair 명령을 실행하지 않는다.
- `ad_admin`의 관리자 관리 화면은 등록·조회·수정·사용 중지/해제를 제공한다. `version`은 동시 수정 검사용이며, 수정 일시는 `mod_dtm`에 저장한다.
- `gm_world_asset.asset_type`은 `STRUCTURE`(구조물 오브젝트), `MAP_TILE`(바닥 타일)로 구분한다. 유형과 코드 조합은 고유하며, 파일을 등록하기 전까지 이미지 메타데이터는 모두 NULL이다.
- `mb_member`는 게임 사용자이며 `ad_admin` 관리자 계정과 분리한다. 이용 정지 여부는 `active`, 닉네임은 `nickname`, 이메일은 `email`에 저장한다.
- 등록·수정·마지막 로그인 일시는 `reg_dtm`, `mod_dtm`, `last_login_dtm`으로 매핑한다.
- JPA 매핑과 초기 Flyway SQL은 이 규칙을 함께 따른다. 위 예시 중 아직 생성하지 않은 다른 테이블은 향후 구현 시 추가한다.
- 아직 적용하지 않은 초기 SQL은 이 기준으로 작성한다. 실제 DB에 적용한 뒤에는 기존 파일을 수정하지 않고 새 버전의 마이그레이션으로 변경한다.

## 로그인·농장 스키마 추가

- V1 적용 후 추가한 `V2__create_member_login_and_farm.sql`은 `mb_member_social`, `mb_member_session`, `gm_farm`을 생성한다.
- PK는 각각 `member_social_id`, `member_session_id`, `farm_id`이다.
- `member_id`는 `mb_member.member_id`를 참조하며 삭제 전 자식 데이터를 명시적으로 정리한다.
- 소셜 연동은 `(provider, subject)`가 고유하고 농장은 `member_id`당 하나다. 세션 토큰 원문은 저장하지 않고 `token_hash`에 SHA-256 해시를 저장한다.
- 세션 만료 일시는 `expires_dtm`, 등록 일시는 `reg_dtm`을 사용한다.

V21에서 기존 먹이 전용 `gm_food_item`, `gm_food_drop` 테이블과 먹이 카탈로그·재고·구매 이력을 제거한다. 기본 먹이는 게임 화면 메모리에서만 관리한다.
