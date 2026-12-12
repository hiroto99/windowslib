package com.hiroto99.windowslib.resource;

import com.hiroto99.windowslib.util.HelperUtil;
import com.hiroto99.windowslib.util.list.List2D;
import net.minecraft.client.data.models.model.ModelLocationUtils;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackSelectionConfig;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.world.item.Item;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.AddPackFindersEvent;
import org.reflections.Reflections;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.util.*;

@EventBusSubscriber(modid = "examplemod", value = Dist.CLIENT)
public class ClientPackHandler {

    // ユーザーが提示してくれた登録用メソッドで使われるセット
    private static final Set<String> packagesToScan = new HashSet<>();
    private static final List<Class<? extends VirtualTexture>> virtualTextureClasses = new ArrayList<>();

    /**
     * スキャン対象のパッケージパスを動的に追加する
     */
    public static void register(String modPackagePath) {
        packagesToScan.add(modPackagePath);
    }

    /**
     * 登録されたすべてのパッケージを一括スキャンしてModifySystemManagerに登録する
     */
    public static void registerAll() {
        for (String packagePath : packagesToScan) {
            try {
                // 登録されたパッケージパスごとにReflectionsを生成してスキャン
                Reflections reflections = new Reflections(packagePath);
                var virtualTextureClasses = reflections.getSubTypesOf(VirtualTexture.class);
                for (Class<? extends VirtualTexture> clazz : virtualTextureClasses) {
                    if (!Modifier.isAbstract(clazz.getModifiers()) && !clazz.isInterface()) {
                        ClientPackHandler.virtualTextureClasses.add(clazz);
                    }
                }
            } catch (Exception e) {
                System.err.println("Failed to scan package for VirtualTextures: " + packagePath);
                e.printStackTrace();
            }
        }
    }

    @SubscribeEvent
    public static void onAddPackFinders(AddPackFindersEvent event) {
        if (event.getPackType() != PackType.CLIENT_RESOURCES) return;
        registerAll();

        PackLocationInfo locationInfo = new PackLocationInfo(
                "WindowsLib_virtual",
                Component.literal("Windows Framework Dynamic Textures"),
                PackSource.BUILT_IN,
                Optional.empty()
        );

        // openPrimary / openFull は初回起動時と F3+T リロード時に毎回呼ばれる
        Pack.ResourcesSupplier supplier = new Pack.ResourcesSupplier() {
            @Override
            public PackResources openPrimary(PackLocationInfo info) {
                try {
                    return buildVirtualPack(info);
                } catch (NoSuchMethodException | InvocationTargetException | IllegalAccessException |
                         InstantiationException e) {
                    throw new RuntimeException(e);
                }
            }

            @Override
            public PackResources openFull(PackLocationInfo info, Pack.Metadata metadata) {
                try {
                    return buildVirtualPack(info);
                } catch (NoSuchMethodException | InvocationTargetException | IllegalAccessException |
                         InstantiationException e) {
                    throw new RuntimeException(e);
                }
            }
        };

        Pack pack = Pack.readMetaAndCreate(
                locationInfo,
                supplier,
                PackType.CLIENT_RESOURCES,
                new PackSelectionConfig(true, Pack.Position.TOP, false)
        );

        if (pack != null) {
            event.addRepositorySource(consumer -> consumer.accept(pack));
        }
    }

    // 起動時・F3+T ごとに呼ばれるリソース生成処理
    private static PackResources buildVirtualPack(PackLocationInfo info) throws NoSuchMethodException, InvocationTargetException, IllegalAccessException, InstantiationException {
        InMemoryPackResources virtualPack = new InMemoryPackResources(info);

        for (Class<? extends VirtualTexture> clazz : virtualTextureClasses) {
            var constructor = clazz.getConstructor().newInstance();
            @SuppressWarnings("unchecked")
            List2D<Color> pixel = (List2D<Color>) clazz.getMethod("getTexturePixels").invoke(constructor);
            Identifier rawLocation = (Identifier) clazz.getMethod("getLocation").invoke(constructor);
            Item texturetoItem = (Item) clazz.getMethod("applyTexturetoItem").invoke(constructor);

            Identifier location;
            {
                String path = rawLocation.getPath();
                if (!path.startsWith("textures/")) {
                    path = "textures/" + path;
                }
                if (!path.endsWith(".png")) {
                    path = path + ".png";
                }
                String rawPath = path.substring("textures/".length(), path.length() - ".png".length());
                location = Identifier.fromNamespaceAndPath(rawLocation.getNamespace(), path);
                rawLocation = Identifier.fromNamespaceAndPath(rawLocation.getNamespace(), rawPath);
            }

            // 1. 動的にテクスチャを生成して登録（例: textures/item/dynamic_gem.png）
            byte[] pngBytes = createDynamicTexturePng(pixel);
            virtualPack.putResource(
                    location,
                    pngBytes
            );

            // 2. 新規アイテムの場合はモデルJSONと Client Item JSON（26.1系必須）を登録
            if (texturetoItem != null) {
                continue;
            }
            String ModelPath = rawLocation.getNamespace() + ":" + rawLocation.getPath();
            Identifier modelPath = ModelLocationUtils.getModelLocation(texturetoItem);

            String itemModelJson = String.format("""
                {
                  "parent": "minecraft:item/generated",
                  "textures": {
                    "layer0": "%s"
                  }
                }
                """, ModelPath);
            virtualPack.putResource(
                    Identifier.fromNamespaceAndPath(modelPath.getNamespace(), "models/" + modelPath.getPath()),
                    itemModelJson.getBytes(StandardCharsets.UTF_8)
            );

            String clientItemJson = String.format("""
                {
                  "model": {
                    "type": "minecraft:model",
                    "model": "%s"
                  }
                }
                """, modelPath.getNamespace() + ":" + modelPath.getPath());
            virtualPack.putResource(
                    Identifier.fromNamespaceAndPath(modelPath.getNamespace(), "items/" + modelPath.getPath()),
                    clientItemJson.getBytes(StandardCharsets.UTF_8)
            );
        }
        return virtualPack;
    }

    private static byte[] createDynamicTexturePng(List2D<Color> pixels) {
        BufferedImage image = new BufferedImage(pixels.width(), pixels.height(), BufferedImage.TYPE_INT_ARGB);
        for (var entry : pixels) {
            if (entry.value() == null) {
                continue;
            }
            image.setRGB(entry.x(), entry.y(), entry.value().getRGB());
        }

        try (ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
            ImageIO.write(image, "png", baos);
            return baos.toByteArray();
        } catch (IOException e) {
            throw new RuntimeException("Failed to encode dynamic texture", e);
        }
    }
}
