/*
 * This file is part of LiquidBounce (https://github.com/CCBlueX/LiquidBounce)
 *
 * Copyright (c) 2015 - 2026 CCBlueX
 *
 * LiquidBounce is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * LiquidBounce is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with LiquidBounce. If not, see <https://www.gnu.org/licenses/>.
 */

package net.ccbluex.liquidbounce.injection.mixins.minecraft.render;

import com.mojang.blaze3d.GpuFormat;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(DefaultVertexFormat.class)
public interface MixinDefaultVertexFormat {

    @Accessor("POSITION_FORMAT")
    static GpuFormat getPOSITION_FORMAT() {
        throw new AssertionError();
    }

    @Accessor("COLOR_FORMAT")
    static GpuFormat getCOLOR_FORMAT() {
        throw new AssertionError();
    }

    @Accessor("UV0_FORMAT")
    static GpuFormat getUV0_FORMAT() {
        throw new AssertionError();
    }

    @Accessor("UV1_FORMAT")
    static GpuFormat getUV1_FORMAT() {
        throw new AssertionError();
    }

    @Accessor("UV2_FORMAT")
    static GpuFormat getUV2_FORMAT() {
        throw new AssertionError();
    }

    @Accessor("LINE_WIDTH_FORMAT")
    static GpuFormat getLINE_WIDTH_FORMAT() {
        throw new AssertionError();
    }

}
