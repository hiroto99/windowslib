package com.hiroto99.windowslib.resource;

import com.hiroto99.windowslib.util.list.Index2D;
import com.hiroto99.windowslib.util.list.List2D;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import org.jspecify.annotations.Nullable;

import java.awt.*;

public interface VirtualTexture {

    /**
     * ここではテクスチャのピクセルを {@link List2D} で定義します。
     * {@link List2D} の各要素内の {@link Color} はそのピクセルの色を定義します。
     *
     * @return 作るテクスチャのサイズの大きさの、画像の座標と対応する {@link Index2D} の要素に色が入った {@link List2D}
     */
    List2D<Color> getTexturePixels();

    /**
     * ここではテクスチャの {@link Identifier} を定義します。
     *
     * @return このテクスチャを生成した後、それを読み込むときに使う場所
     */
    Identifier getLocation();

    /**
     * ここではこのテクスチャを適用するアイテムを指定します。
     * {@code null} にした場合は仮装リソースパック側からはテクスチャは適用されません。
     *
     * @return このテクスチャを適用するアイテム
     */
    @Nullable default Item[] applyTexturetoItem() {
        return null;
    }
}
