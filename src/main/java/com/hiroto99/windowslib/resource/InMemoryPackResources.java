package com.hiroto99.windowslib.resource;

import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.metadata.MetadataSectionType;
import net.minecraft.server.packs.resources.IoSupplier;
import org.jetbrains.annotations.Nullable;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.util.*;

public class InMemoryPackResources implements PackResources {
    private final PackLocationInfo locationInfo;
    private final Map<Identifier, byte[]> resources = new HashMap<>();
    private final Set<String> namespaces = new HashSet<>();

    public InMemoryPackResources(PackLocationInfo locationInfo) {
        this.locationInfo = locationInfo;
    }

    // メモリ上にリソース（PNGバイト列やJSON文字列のバイト列）を追加するメソッド
    public void putResource(Identifier id, byte[] data) {
        this.resources.put(id, data);
        this.namespaces.add(id.getNamespace());
    }

    @Nullable
    @Override
    public IoSupplier<InputStream> getRootResource(String... elements) {
        return null;
    }

    @Nullable
    @Override
    public IoSupplier<InputStream> getResource(PackType type, Identifier location) {
        if (type != PackType.CLIENT_RESOURCES) return null;
        byte[] data = resources.get(location);
        return data != null ? () -> new ByteArrayInputStream(data) : null;
    }

    @Override
    public void listResources(PackType type, String namespace, String path, ResourceOutput output) {
        if (type != PackType.CLIENT_RESOURCES) return;
        for (Map.Entry<Identifier, byte[]> entry : resources.entrySet()) {
            Identifier id = entry.getKey();
            if (id.getNamespace().equals(namespace) && id.getPath().startsWith(path)) {
                byte[] data = entry.getValue();
                output.accept(id, () -> new ByteArrayInputStream(data));
            }
        }
    }

    @Override
    public Set<String> getNamespaces(PackType type) {
        return type == PackType.CLIENT_RESOURCES ? namespaces : Collections.emptySet();
    }

    @Nullable
    @Override
    public <T> T getMetadataSection(MetadataSectionType<T> deserializer) {
        return null; // Pack.readMetaAndCreate 側でメタデータを生成するため null で問題ありません
    }

    @Override
    public PackLocationInfo location() {
        return this.locationInfo;
    }

    @Override
    public void close() {
        // メモリ上のデータのみのため解放処理は不要
    }
}
