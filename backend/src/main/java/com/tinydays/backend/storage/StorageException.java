package com.tinydays.backend.storage;

public class StorageException extends RuntimeException {
    public StorageException() {
        super("파일 저장소에 연결하지 못했습니다. 환경변수와 저장소 상태를 확인한 뒤 다시 시도해주세요.");
    }
}
