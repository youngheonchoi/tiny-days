CREATE TABLE ad_admin (
    admin_id UUID NOT NULL,
    login_id VARCHAR(50) NOT NULL,
    password_hash VARCHAR(100) NOT NULL,
    display_name VARCHAR(80) NOT NULL,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    version BIGINT NOT NULL DEFAULT 0,
    mod_dtm TIMESTAMP WITH TIME ZONE NOT NULL,
    reg_dtm TIMESTAMP WITH TIME ZONE NOT NULL,
    last_login_dtm TIMESTAMP WITH TIME ZONE,
    CONSTRAINT pk_ad_admin PRIMARY KEY (admin_id),
    CONSTRAINT uq_ad_admin_login_id UNIQUE (login_id)
);

COMMENT ON TABLE ad_admin IS '관리자 계정';
COMMENT ON COLUMN ad_admin.admin_id IS '관리자 ID';
COMMENT ON COLUMN ad_admin.login_id IS '관리자 로그인 아이디';
COMMENT ON COLUMN ad_admin.password_hash IS 'BCrypt로 암호화한 관리자 비밀번호';
COMMENT ON COLUMN ad_admin.display_name IS '관리자 표시 이름';
COMMENT ON COLUMN ad_admin.active IS '관리자 사용 여부 (true: 사용, false: 중지)';
COMMENT ON COLUMN ad_admin.version IS '동시 수정 충돌 검사용 JPA 낙관적 잠금 버전';
COMMENT ON COLUMN ad_admin.mod_dtm IS '관리자 정보 수정 일시';
COMMENT ON COLUMN ad_admin.reg_dtm IS '관리자 등록 일시';
COMMENT ON COLUMN ad_admin.last_login_dtm IS '마지막 로그인 일시';

CREATE TABLE gm_animal (
    animal_id UUID NOT NULL,
    code VARCHAR(50) NOT NULL,
    name VARCHAR(80) NOT NULL,
    description VARCHAR(1000) NOT NULL DEFAULT '',
    active BOOLEAN NOT NULL DEFAULT TRUE,
    version BIGINT NOT NULL DEFAULT 0,
    reg_dtm TIMESTAMP WITH TIME ZONE NOT NULL,
    mod_dtm TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT pk_gm_animal PRIMARY KEY (animal_id),
    CONSTRAINT uq_gm_animal_code UNIQUE (code)
);

COMMENT ON TABLE gm_animal IS '동물 종류 기본 정보';
COMMENT ON COLUMN gm_animal.animal_id IS '동물 종류 ID';
COMMENT ON COLUMN gm_animal.code IS '동물 종류 코드 (영문 소문자로 시작하는 영문·숫자·밑줄·하이픈, 등록 후 변경 불가)';
COMMENT ON COLUMN gm_animal.name IS '동물 이름';
COMMENT ON COLUMN gm_animal.description IS '동물 설명';
COMMENT ON COLUMN gm_animal.active IS '동물 종류 사용 여부 (true: 사용, false: 미사용)';
COMMENT ON COLUMN gm_animal.version IS '동시 수정 충돌 검사용 JPA 낙관적 잠금 버전';
COMMENT ON COLUMN gm_animal.reg_dtm IS '동물 종류 등록 일시';
COMMENT ON COLUMN gm_animal.mod_dtm IS '동물 종류 수정 일시';

CREATE TABLE gm_animal_asset (
    animal_asset_id UUID NOT NULL,
    animal_id UUID NOT NULL,
    growth_stage INTEGER NOT NULL,
    action_code VARCHAR(16) NOT NULL,
    object_key VARCHAR(240) NOT NULL,
    image_width INTEGER NOT NULL,
    image_height INTEGER NOT NULL,
    frame_width INTEGER NOT NULL,
    frame_height INTEGER NOT NULL,
    frame_count INTEGER NOT NULL,
    fps INTEGER NOT NULL,
    byte_size BIGINT NOT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    reg_dtm TIMESTAMP WITH TIME ZONE NOT NULL,
    mod_dtm TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT pk_gm_animal_asset PRIMARY KEY (animal_asset_id),
    CONSTRAINT fk_gm_animal_asset_animal_id FOREIGN KEY (animal_id) REFERENCES gm_animal(animal_id),
    CONSTRAINT uq_gm_animal_asset_object_key UNIQUE (object_key),
    CONSTRAINT uq_gm_animal_asset_animal_id_growth_stage_action_code UNIQUE (animal_id, growth_stage, action_code),
    CONSTRAINT chk_gm_animal_asset_growth_stage CHECK (growth_stage BETWEEN 1 AND 3),
    CONSTRAINT chk_gm_animal_asset_action_code CHECK (action_code IN ('IDLE', 'WALK', 'EAT', 'SLEEP', 'REACT')),
    CONSTRAINT chk_gm_animal_asset_image_width CHECK (image_width BETWEEN 1 AND 4096),
    CONSTRAINT chk_gm_animal_asset_image_height CHECK (image_height BETWEEN 1 AND 4096),
    CONSTRAINT chk_gm_animal_asset_frame_width CHECK (frame_width BETWEEN 1 AND 2048),
    CONSTRAINT chk_gm_animal_asset_frame_height CHECK (frame_height BETWEEN 1 AND 2048),
    CONSTRAINT chk_gm_animal_asset_frame_count CHECK (
        frame_count BETWEEN 1 AND 256
        AND frame_count <= (image_width / frame_width) * (image_height / frame_height)
    ),
    CONSTRAINT chk_gm_animal_asset_fps CHECK (fps BETWEEN 1 AND 30),
    CONSTRAINT chk_gm_animal_asset_byte_size CHECK (byte_size BETWEEN 1 AND 8388608),
    CONSTRAINT chk_gm_animal_asset_image_width_frame_width CHECK (MOD(image_width, frame_width) = 0),
    CONSTRAINT chk_gm_animal_asset_image_height_frame_height CHECK (MOD(image_height, frame_height) = 0)
);

CREATE INDEX idx_gm_animal_asset_animal_id ON gm_animal_asset(animal_id);

COMMENT ON TABLE gm_animal_asset IS '동물 성장 단계·행동별 에셋';
COMMENT ON COLUMN gm_animal_asset.animal_asset_id IS '동물 에셋 ID';
COMMENT ON COLUMN gm_animal_asset.animal_id IS '동물 종류 ID (gm_animal.animal_id 참조)';
COMMENT ON COLUMN gm_animal_asset.growth_stage IS '성장 단계 (1: 아기, 2: 어린 동물, 3: 성체)';
COMMENT ON COLUMN gm_animal_asset.action_code IS '행동 코드 (IDLE: 대기, WALK: 걷기, EAT: 먹기, SLEEP: 잠자기, REACT: 클릭 반응)';
COMMENT ON COLUMN gm_animal_asset.object_key IS 'S3 호환 저장소의 PNG 파일 경로';
COMMENT ON COLUMN gm_animal_asset.image_width IS '전체 이미지 너비 (px, 1~4096)';
COMMENT ON COLUMN gm_animal_asset.image_height IS '전체 이미지 높이 (px, 1~4096)';
COMMENT ON COLUMN gm_animal_asset.frame_width IS '프레임 너비 (px, 1~2048, 이미지 너비의 약수)';
COMMENT ON COLUMN gm_animal_asset.frame_height IS '프레임 높이 (px, 1~2048, 이미지 높이의 약수)';
COMMENT ON COLUMN gm_animal_asset.frame_count IS '재생 프레임 수 (1~256, 이미지 격자 칸 수 이하, 왼쪽 위부터 가로 순서)';
COMMENT ON COLUMN gm_animal_asset.fps IS '초당 재생 프레임 수 (1~30 FPS)';
COMMENT ON COLUMN gm_animal_asset.byte_size IS '저장한 PNG 파일 크기 (byte, 1~8388608)';
COMMENT ON COLUMN gm_animal_asset.version IS '동시 수정 충돌 검사용 JPA 낙관적 잠금 버전';
COMMENT ON COLUMN gm_animal_asset.reg_dtm IS '동물 에셋 등록 일시';
COMMENT ON COLUMN gm_animal_asset.mod_dtm IS '동물 에셋 수정 일시';

CREATE TABLE gm_world_asset (
    world_asset_id UUID NOT NULL,
    asset_type VARCHAR(16) NOT NULL,
    code VARCHAR(50) NOT NULL,
    name VARCHAR(80) NOT NULL,
    description VARCHAR(1000) NOT NULL DEFAULT '',
    active BOOLEAN NOT NULL DEFAULT TRUE,
    object_key VARCHAR(240),
    image_width INTEGER,
    image_height INTEGER,
    frame_width INTEGER,
    frame_height INTEGER,
    frame_count INTEGER,
    fps INTEGER,
    byte_size BIGINT,
    version BIGINT NOT NULL DEFAULT 0,
    reg_dtm TIMESTAMP WITH TIME ZONE NOT NULL,
    mod_dtm TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT pk_gm_world_asset PRIMARY KEY (world_asset_id),
    CONSTRAINT uq_gm_world_asset_asset_type_code UNIQUE (asset_type, code),
    CONSTRAINT uq_gm_world_asset_object_key UNIQUE (object_key),
    CONSTRAINT chk_gm_world_asset_asset_type CHECK (asset_type IN ('STRUCTURE', 'MAP_TILE')),
    CONSTRAINT chk_gm_world_asset_object_key CHECK (
        (object_key IS NULL AND image_width IS NULL AND image_height IS NULL AND frame_width IS NULL
         AND frame_height IS NULL AND frame_count IS NULL AND fps IS NULL AND byte_size IS NULL)
        OR (object_key IS NOT NULL AND image_width IS NOT NULL AND image_height IS NOT NULL
         AND frame_width IS NOT NULL AND frame_height IS NOT NULL AND frame_count IS NOT NULL
         AND fps IS NOT NULL AND byte_size IS NOT NULL)
    ),
    CONSTRAINT chk_gm_world_asset_image_width CHECK (image_width BETWEEN 1 AND 4096),
    CONSTRAINT chk_gm_world_asset_image_height CHECK (image_height BETWEEN 1 AND 4096),
    CONSTRAINT chk_gm_world_asset_frame_width CHECK (frame_width BETWEEN 1 AND 2048),
    CONSTRAINT chk_gm_world_asset_frame_height CHECK (frame_height BETWEEN 1 AND 2048),
    CONSTRAINT chk_gm_world_asset_frame_count CHECK (frame_count BETWEEN 1 AND 256 AND frame_count <= (image_width / frame_width) * (image_height / frame_height)),
    CONSTRAINT chk_gm_world_asset_fps CHECK (fps BETWEEN 1 AND 30),
    CONSTRAINT chk_gm_world_asset_byte_size CHECK (byte_size BETWEEN 1 AND 8388608),
    CONSTRAINT chk_gm_world_asset_image_width_frame_width CHECK (MOD(image_width, frame_width) = 0),
    CONSTRAINT chk_gm_world_asset_image_height_frame_height CHECK (MOD(image_height, frame_height) = 0)
);

CREATE TABLE mb_member (
    member_id UUID NOT NULL,
    email VARCHAR(254) NOT NULL,
    nickname VARCHAR(40) NOT NULL,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    version BIGINT NOT NULL DEFAULT 0,
    reg_dtm TIMESTAMP WITH TIME ZONE NOT NULL,
    mod_dtm TIMESTAMP WITH TIME ZONE NOT NULL,
    last_login_dtm TIMESTAMP WITH TIME ZONE,
    CONSTRAINT pk_mb_member PRIMARY KEY (member_id),
    CONSTRAINT uq_mb_member_email UNIQUE (email)
);

COMMENT ON TABLE gm_world_asset IS '구조물 오브젝트 및 맵 바닥 타일 에셋';
COMMENT ON COLUMN gm_world_asset.world_asset_id IS '월드 에셋 ID';
COMMENT ON COLUMN gm_world_asset.asset_type IS '에셋 유형 (STRUCTURE: 구조물 오브젝트, MAP_TILE: 바닥 타일)';
COMMENT ON COLUMN gm_world_asset.code IS '유형별 고유 코드 (등록 후 변경 불가)';
COMMENT ON COLUMN gm_world_asset.name IS '에셋 이름';
COMMENT ON COLUMN gm_world_asset.description IS '에셋 설명';
COMMENT ON COLUMN gm_world_asset.active IS '사용 여부 (true: 사용, false: 미사용)';
COMMENT ON COLUMN gm_world_asset.object_key IS 'S3 호환 저장소의 PNG 파일 경로 (미등록 시 NULL)';
COMMENT ON COLUMN gm_world_asset.image_width IS '전체 이미지 너비 (px, 1~4096)';
COMMENT ON COLUMN gm_world_asset.image_height IS '전체 이미지 높이 (px, 1~4096)';
COMMENT ON COLUMN gm_world_asset.frame_width IS '프레임 또는 타일 너비 (px, 1~2048, 이미지 너비의 약수)';
COMMENT ON COLUMN gm_world_asset.frame_height IS '프레임 또는 타일 높이 (px, 1~2048, 이미지 높이의 약수)';
COMMENT ON COLUMN gm_world_asset.frame_count IS '재생 프레임 수 (1~256, 정지 이미지: 1, 왼쪽 위부터 가로 순서)';
COMMENT ON COLUMN gm_world_asset.fps IS '초당 재생 프레임 수 (1~30 FPS)';
COMMENT ON COLUMN gm_world_asset.byte_size IS '저장한 PNG 파일 크기 (byte, 1~8388608)';
COMMENT ON COLUMN gm_world_asset.version IS '동시 수정 충돌 검사용 JPA 낙관적 잠금 버전';
COMMENT ON COLUMN gm_world_asset.reg_dtm IS '에셋 등록 일시';
COMMENT ON COLUMN gm_world_asset.mod_dtm IS '에셋 수정 일시';

COMMENT ON TABLE mb_member IS '게임 사용자 기본 정보 (관리자 계정과 별도)';
COMMENT ON COLUMN mb_member.member_id IS '사용자 ID';
COMMENT ON COLUMN mb_member.email IS '사용자 이메일 (앞뒤 공백 제거 및 소문자 정규화)';
COMMENT ON COLUMN mb_member.nickname IS '사용자 닉네임 (1~40자)';
COMMENT ON COLUMN mb_member.active IS '이용 상태 (true: 정상, false: 이용 정지)';
COMMENT ON COLUMN mb_member.version IS '동시 수정 충돌 검사용 JPA 낙관적 잠금 버전';
COMMENT ON COLUMN mb_member.reg_dtm IS '사용자 가입 일시';
COMMENT ON COLUMN mb_member.mod_dtm IS '사용자 정보 수정 일시';
COMMENT ON COLUMN mb_member.last_login_dtm IS '마지막 로그인 일시 (로그인 기록이 없으면 NULL)';
