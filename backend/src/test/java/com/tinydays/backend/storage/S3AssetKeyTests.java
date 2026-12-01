package com.tinydays.backend.storage;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import static org.assertj.core.api.Assertions.*;

class S3AssetKeyTests {
    private final S3AnimalAssetStorage storage = new S3AnimalAssetStorage("", "ap-southeast-1", "", "", "");

    @ParameterizedTest
    @ValueSource(strings = {"animals", "world/structure", "world/map_tile", "world/food", "world/toy"})
    void generatedAssetPathsPassValidation(String prefix) {
        String key = prefix + "/11111111-1111-4111-8111-111111111111/22222222-2222-4222-8222-222222222222.png";
        // Missing credentials stop before any network call, after key validation.
        assertThatThrownBy(() -> storage.upload(key, new byte[0])).isInstanceOf(StorageException.class);
        assertThatThrownBy(() -> storage.read(key)).isInstanceOf(StorageException.class);
        assertThatThrownBy(() -> storage.delete(key)).isInstanceOf(StorageException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"world/map_tile/../../secret.png", "world/unknown/file.png", "/animals/file.png", "world/map_tile/file.png"})
    void invalidPathsAreRejected(String key) {
        assertThatThrownBy(() -> storage.upload(key, new byte[0])).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> storage.read(key)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> storage.delete(key)).isInstanceOf(IllegalArgumentException.class);
    }
}
