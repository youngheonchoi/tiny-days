package com.tinydays.backend.storage;

public interface AnimalAssetStorage {
    void upload(String key, byte[] image);

    byte[] read(String key);

    void delete(String key);
}
