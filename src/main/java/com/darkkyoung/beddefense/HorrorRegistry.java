package com.darkkyoung.beddefense;

import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;

public final class HorrorRegistry {
    public static EntityType<SleeplessMob> TALL_ONE;
    public static EntityType<SleeplessMob> MIMIC, CRAWLER, INTRUDER;

    static EntityType<SleeplessMob> type(HorrorKind kind) {
        return switch (kind) {
            case WATCHER -> TALL_ONE;
            case MIMIC -> MIMIC;
            case INTRUDER -> INTRUDER;
            case CRAWLER -> CRAWLER;
        };
    }

    private HorrorRegistry() {}
    public static double giantScale(HorrorKind kind){return switch(kind){case WATCHER -> 1.85;case INTRUDER -> 2.0;case CRAWLER -> 2.5;case MIMIC -> 2.25;};}
    static void init() {
        TALL_ONE = register(HorrorKind.WATCHER.id, 0.69f, 2.58f);
        MIMIC = register(HorrorKind.MIMIC.id, 0.60f, 1.92f);
        CRAWLER = register(HorrorKind.CRAWLER.id, .82f, 1.60f);
        INTRUDER = register(HorrorKind.INTRUDER.id, .68f, 2.24f);
        FabricDefaultAttributeRegistry.register(CRAWLER, Monster.createMonsterAttributes()
            .add(Attributes.SCALE,giantScale(HorrorKind.CRAWLER)).add(Attributes.MAX_HEALTH, 60).add(Attributes.MOVEMENT_SPEED, .36).add(Attributes.FOLLOW_RANGE, 48).add(Attributes.KNOCKBACK_RESISTANCE,.65));
        FabricDefaultAttributeRegistry.register(INTRUDER, Monster.createMonsterAttributes()
            .add(Attributes.SCALE,giantScale(HorrorKind.INTRUDER)).add(Attributes.MAX_HEALTH, 120).add(Attributes.MOVEMENT_SPEED, .31).add(Attributes.FOLLOW_RANGE, 48).add(Attributes.KNOCKBACK_RESISTANCE,.95));
        FabricDefaultAttributeRegistry.register(TALL_ONE, Monster.createMonsterAttributes()
            .add(Attributes.SCALE,giantScale(HorrorKind.WATCHER)).add(Attributes.MAX_HEALTH, 100).add(Attributes.MOVEMENT_SPEED, .30)
            .add(Attributes.FOLLOW_RANGE, 48).add(Attributes.KNOCKBACK_RESISTANCE, .90));
        FabricDefaultAttributeRegistry.register(MIMIC, Monster.createMonsterAttributes()
            .add(Attributes.SCALE,giantScale(HorrorKind.MIMIC)).add(Attributes.MAX_HEALTH, 80).add(Attributes.MOVEMENT_SPEED, .34)
            .add(Attributes.FOLLOW_RANGE, 48).add(Attributes.KNOCKBACK_RESISTANCE,.75));
    }
    private static EntityType<SleeplessMob> register(String path, float width, float height) {
        var key = ResourceKey.create(Registries.ENTITY_TYPE, Identifier.fromNamespaceAndPath("beddefense", path));
        var type = EntityType.Builder.of(SleeplessMob::new, MobCategory.MONSTER)
            .sized(width, height).eyeHeight(height - .25f).noSummon().noLootTable().build(key);
        return Registry.register(BuiltInRegistries.ENTITY_TYPE, key, type);
    }
}
