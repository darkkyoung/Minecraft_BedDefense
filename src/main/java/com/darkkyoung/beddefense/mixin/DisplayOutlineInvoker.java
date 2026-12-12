package com.darkkyoung.beddefense.mixin;

import com.mojang.math.Transformation;
import net.minecraft.world.entity.Display;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Display.class)
public interface DisplayOutlineInvoker {
    @Invoker("setTransformation") void beddefense$setTransformation(Transformation transform);
    @Invoker("setWidth") void beddefense$setWidth(float width);
    @Invoker("setHeight") void beddefense$setHeight(float height);
    @Invoker("setShadowStrength") void beddefense$setShadowStrength(float strength);
    @Invoker("setGlowColorOverride") void beddefense$setGlowColorOverride(int color);
}
